package app.nebula.vpn.core.connection

import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.proxy.AddressValidator
import app.nebula.vpn.core.proxy.ProfileValidationResult
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.vpn.ProxyVpnService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultConnectionManager @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val proxyCore: ProxyCore,
    private val serviceController: VpnServiceController
) : ConnectionManager {

    private var dispatcher: CoroutineDispatcher = Dispatchers.IO
    private var scope: CoroutineScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + dispatcher)

    constructor(
        profileRepository: ProfileRepository,
        settingsRepository: SettingsRepository,
        proxyCore: ProxyCore,
        serviceController: VpnServiceController,
        dispatcher: CoroutineDispatcher,
        scope: CoroutineScope
    ) : this(profileRepository, settingsRepository, proxyCore, serviceController) {
        this.dispatcher = dispatcher
        this.scope = scope
    }

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(TrafficStats())
    override val stats: StateFlow<TrafficStats> = _stats.asStateFlow()

    @Volatile
    private var _userRequestedDisconnect = false
    override val isUserRequestedDisconnect: Boolean get() = _userRequestedDisconnect

    private val commandMutex = Mutex()
    private var activeJob: Job? = null
    private var activeProfileId: String? = null
    private var connectionStartTime: Long = 0L

    override suspend fun connect(profileId: String?) {
        commandMutex.withLock {
            _userRequestedDisconnect = false
            val current = _state.value
            val targetId = profileId ?: settingsRepository.selectedProfileId.first()

            if (current is ConnectionState.Connected && targetId != null && targetId == activeProfileId) {
                // Idempotent: already connected to this target
                return
            }
            if (current is ConnectionState.Connected && targetId != null) {
                // Switch server
                switchServerLocked(targetId)
                return
            }

            activeJob?.cancel()
            _state.value = ConnectionState.Connecting

            activeJob = scope.launch(dispatcher) {
                try {
                    val profile = if (targetId != null) {
                        profileRepository.getProfileById(targetId)
                    } else {
                        profileRepository.allProfiles.first().firstOrNull()
                    }

                    when (val validation = ProxyProfileValidator.validate(profile, allowDemo = false)) {
                        is ProfileValidationResult.Invalid -> {
                            android.util.Log.w("DefaultConnectionManager", "Connect rejected: ${validation.code} - ${validation.reason}")
                            _state.value = ConnectionState.Failed(validation.reason)
                            return@launch
                        }
                        ProfileValidationResult.Valid -> Unit
                    }

                    val validProfile = profile!!
                    android.util.Log.i(
                        "DefaultConnectionManager",
                        "Starting VPN: engine=sing-box, protocol=${validProfile.protocol}, server=${AddressValidator.maskHost(validProfile.server)}:${validProfile.port}"
                    )
                    activeProfileId = validProfile.id
                    settingsRepository.setSelectedProfileId(validProfile.id)
                    serviceController.startVpnService(validProfile.id)
                } catch (e: Exception) {
                    if (!_userRequestedDisconnect) {
                        _state.value = ConnectionState.Failed(e.message ?: "Connect failed")
                    }
                }
            }
        }
    }

    override suspend fun disconnect() {
        commandMutex.withLock {
            _userRequestedDisconnect = true
            // Cancel any in-flight connect or switch immediately
            activeJob?.cancel()
            activeJob = null

            val wasActive = _state.value is ConnectionState.Connected || _state.value is ConnectionState.Connecting
            if (wasActive) {
                _state.value = ConnectionState.Disconnecting
            }

            // Ask VPN service to stop
            serviceController.stopVpnService(2000L)

            // Wait for service to report disconnected or timeout
            if (wasActive) {
                withTimeoutOrNull(2000L) {
                    _state.first { it is ConnectionState.Disconnected }
                }
            }

            activeProfileId = null
            connectionStartTime = 0L
            _state.value = ConnectionState.Disconnected
            _stats.value = TrafficStats()
        }
    }

    override suspend fun switchServer(profileId: String) {
        commandMutex.withLock {
            switchServerLocked(profileId)
        }
    }

    private suspend fun switchServerLocked(profileId: String) {
        if (profileId == activeProfileId && _state.value is ConnectionState.Connected) {
            return
        }
        val targetProfile = profileRepository.getProfileById(profileId)
        when (val validation = ProxyProfileValidator.validate(targetProfile, allowDemo = false)) {
            is ProfileValidationResult.Invalid -> {
                android.util.Log.w("DefaultConnectionManager", "Switch rejected: ${validation.code} - ${validation.reason}")
                _state.value = ConnectionState.Failed(validation.reason)
                return
            }
            ProfileValidationResult.Valid -> Unit
        }

        val validTarget = targetProfile!!
        android.util.Log.i(
            "DefaultConnectionManager",
            "Switching VPN: engine=sing-box, protocol=${validTarget.protocol}, server=${AddressValidator.maskHost(validTarget.server)}:${validTarget.port}"
        )
        activeProfileId = validTarget.id
        settingsRepository.setSelectedProfileId(validTarget.id)
        _state.value = ConnectionState.Connecting

        try {
            serviceController.switchVpnService(validTarget.id)
        } catch (e: Exception) {
            if (!_userRequestedDisconnect) {
                _state.value = ConnectionState.Failed(e.message ?: "Switch failed")
            }
        }
    }

    override suspend fun reconnect() {
        val lastId = activeProfileId
        disconnect()
        connect(lastId)
    }

    override suspend fun reloadIfConnected() {
        commandMutex.withLock {
            if (_state.value is ConnectionState.Connected) {
                runCatching { serviceController.reloadVpnService() }
            }
        }
    }

    override fun onServiceConnected(profileName: String, isDegraded: Boolean, warning: String?) {
        if (!_userRequestedDisconnect) {
            if (connectionStartTime == 0L) {
                connectionStartTime = System.currentTimeMillis()
            }
            _state.value = ConnectionState.Connected(
                profileName = profileName,
                connectedAt = connectionStartTime,
                isDegraded = isDegraded,
                warning = warning
            )
        }
    }

    override fun onServiceError(message: String) {
        if (!_userRequestedDisconnect) {
            _state.value = ConnectionState.Failed(message)
        }
    }

    override fun onServiceDisconnected() {
        _state.value = ConnectionState.Disconnected
        _stats.value = TrafficStats()
        connectionStartTime = 0L
    }

    override fun updateStats(stats: TrafficStats) {
        _stats.value = stats
    }

    override fun onVpnRevoked() {
        _userRequestedDisconnect = true
        _state.value = ConnectionState.Disconnected
        scope.launch(dispatcher) {
            serviceController.stopVpnService(1000L)
        }
    }
}
