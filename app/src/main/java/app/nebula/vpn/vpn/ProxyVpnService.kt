package app.nebula.vpn.vpn

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import app.nebula.vpn.NebulaApp
import app.nebula.vpn.R
import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.PowerProfile
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TrafficStats
import java.security.SecureRandom
import app.nebula.vpn.core.parser.SplitTunnelApplier
import app.nebula.vpn.core.proxy.ActiveTunnelRegistry
import app.nebula.vpn.core.proxy.AddressValidator
import app.nebula.vpn.core.proxy.ProfileValidationResult
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import app.nebula.vpn.core.proxy.TunProvider
import io.nekohasekai.libbox.Libbox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicLong
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.RoutingRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import io.nekohasekai.libbox.TunOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@AndroidEntryPoint
class ProxyVpnService : VpnService(), TunProvider {

    companion object {
        const val ACTION_START = "app.nebula.vpn.action.START"
        const val ACTION_SWITCH = "app.nebula.vpn.action.SWITCH"
        const val ACTION_RELOAD = "app.nebula.vpn.action.RELOAD"
        const val ACTION_STOP = "app.nebula.vpn.action.STOP"
        const val EXTRA_PROFILE_ID = "profile_id"
        private const val NOTIFICATION_ID = 1001

        @Volatile var isRunning: Boolean = false
            internal set
        @Volatile var activeProfileName: String? = null
            internal set
        @Volatile var activeInstance: ProxyVpnService? = null
            internal set
    }

    @Inject lateinit var proxyCore: ProxyCore
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var routingRepository: RoutingRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var vpnRepository: VpnRepository
    @Inject lateinit var appTrafficTracker: app.nebula.vpn.core.diagnostics.AppTrafficTracker
    @Inject lateinit var activeTunnelRegistry: ActiveTunnelRegistry

    private sealed interface ServiceCommand {
        val generation: Long
        data class Start(val profileId: String?, override val generation: Long) : ServiceCommand
        data class Switch(val profileId: String?, override val generation: Long) : ServiceCommand
        data class Reload(override val generation: Long) : ServiceCommand
        data class Stop(override val generation: Long) : ServiceCommand
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val commandDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commandChannel = Channel<ServiceCommand>(Channel.UNLIMITED)
    private val latestGeneration = AtomicLong(0L)
    @Volatile private var activeGeneration: Long = 0L

    private var tunInterface: ParcelFileDescriptor? = null
    private var cachedRoutingMode: app.nebula.vpn.core.model.AppRoutingMode = app.nebula.vpn.core.model.AppRoutingMode.GLOBAL
    private var cachedTargetPackages: Set<String> = emptySet()
    @Volatile private var cachedAllowBypass: Boolean = true
    @Volatile private var cachedBindUnderlyingNetworks: Boolean = true
    @Volatile private var cachedIsMetered: Boolean = false
    @Volatile private var cachedProtectWearable: Boolean = true

    private var currentProfileId: String? = null
    private var currentProfileName: String? = null
    private var connectionStartTime: Long = 0L

    private var stateCollectorJob: Job? = null
    private var statsCollectorJob: Job? = null
    private var trafficTickerJob: Job? = null
    private var lastUidRxBytes: Long = -1L
    private var lastUidTxBytes: Long = -1L
    private var lastTrafficSampleTimeMs: Long = 0L
    private var accumulatedRxBytes: Long = 0L
    private var accumulatedTxBytes: Long = 0L
    private var probeJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null
    @Volatile private var isScreenInteractive: Boolean = true
    @Volatile private var cachedPowerProfile: PowerProfile = PowerProfile.BALANCED
    @Volatile private var cachedShowSpeed: Boolean = true

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        try {
            val procs = if (app.nebula.vpn.core.OptimizationFlags.limitGoConcurrency) {
                app.nebula.vpn.core.OptimizationFlags.goMaxProcsValue.toString()
            } else {
                Runtime.getRuntime().availableProcessors().toString()
            }
            android.system.Os.setenv("GOMAXPROCS", procs, true)
            android.system.Os.setenv("GODEBUG", "madvdontneed=1", true)
        } catch (_: Exception) {}
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = powerManager?.isInteractive ?: true

        serviceScope.launch(commandDispatcher) {
            for (cmd in commandChannel) {
                try {
                    when (cmd) {
                        is ServiceCommand.Start -> handleStartCommand(cmd.profileId, cmd.generation)
                        is ServiceCommand.Switch -> handleSwitchCommand(cmd.profileId, cmd.generation)
                        is ServiceCommand.Reload -> handleReloadCommand(cmd.generation)
                        is ServiceCommand.Stop -> handleStopCommand(cmd.generation)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("ProxyVpnService", "Unhandled command loop error for $cmd: ${e.message}", e)
                }
            }
        }

        serviceScope.launch {
            settingsRepository.powerProfile.collect { id ->
                cachedPowerProfile = PowerProfile.fromId(id)
            }
        }
        serviceScope.launch {
            settingsRepository.showSpeedInNotification.collect { show ->
                cachedShowSpeed = show
            }
        }
        serviceScope.launch {
            kotlinx.coroutines.flow.combine(
                routingRepository.allRules,
                settingsRepository.routingMode,
                settingsRepository.targetPackages
            ) { rules, mode, pkgs -> Triple(rules.hashCode(), mode, pkgs.hashCode()) }
                .collect {
                    if (isRunning && tunInterface != null && vpnRepository.connectionState.value is ConnectionState.Connected) {
                        kotlinx.coroutines.delay(350L)
                        val gen = latestGeneration.incrementAndGet()
                        commandChannel.trySend(ServiceCommand.Reload(gen))
                    }
                }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        isScreenInteractive = true
                        onScreenStateChanged(true)
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        isScreenInteractive = false
                        onScreenStateChanged(false)
                    }
                }
            }
        }
        screenReceiver = receiver
        try {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
        } catch (e: Exception) {
            android.util.Log.w("ProxyVpnService", "Failed to register screen receiver: ${e.message}")
        }
    }

    private fun onScreenStateChanged(screenOn: Boolean) {
        proxyCore.setScreenInteractive(screenOn)
        if (!screenOn) {
            // Screen is OFF: cancel ticker immediately and freeze notification speed updates to let CPU sleep
            trafficTickerJob?.cancel()
            trafficTickerJob = null
            val name = currentProfileName
            if (name != null && vpnRepository.connectionState.value is ConnectionState.Connected) {
                updateForegroundNotification(
                    title = getString(R.string.notif_title_connected, name),
                    content = getString(R.string.notif_content_protected),
                    tone = NotifTone.CONNECTED
                )
            }
        } else {
            // Screen is ON: restart ticker immediately so fresh speeds appear without lag
            if (vpnRepository.connectionState.value is ConnectionState.Connected) {
                startTrafficTicker()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val profileId = intent?.getStringExtra(EXTRA_PROFILE_ID)
        val gen = latestGeneration.incrementAndGet()
        android.util.Log.i("ProxyVpnService", "onStartCommand: action=$action, profileId=$profileId, gen=$gen, currentState=${vpnRepository.connectionState.value}")

        val isAlwaysOnStart = action == VpnService.SERVICE_INTERFACE || action == null
        if (action == ACTION_START || action == ACTION_SWITCH || isAlwaysOnStart) {
            val activeName = currentProfileName
            val title = if (activeName != null) {
                getString(R.string.notif_title_connected, activeName)
            } else {
                getString(R.string.notif_title_connecting)
            }
            val content = if (activeName != null) {
                getString(R.string.notif_content_protected)
            } else {
                getString(R.string.notif_content_initializing)
            }
            val tone = if (activeName != null) NotifTone.CONNECTED else NotifTone.CONNECTING
            startForegroundNotification(title, content, tone)
        }

        when {
            action == ACTION_START || isAlwaysOnStart -> {
                commandChannel.trySend(ServiceCommand.Start(profileId, gen))
            }
            action == ACTION_SWITCH -> {
                commandChannel.trySend(ServiceCommand.Switch(profileId, gen))
            }
            action == ACTION_RELOAD -> {
                commandChannel.trySend(ServiceCommand.Reload(gen))
            }
            action == ACTION_STOP -> {
                activeGeneration = gen
                probeJob?.cancel()
                probeJob = null
                stateCollectorJob?.cancel()
                stateCollectorJob = null
                trafficTickerJob?.cancel()
                trafficTickerJob = null
                commandChannel.trySend(ServiceCommand.Stop(gen))
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun handleStartCommand(profileId: String?, gen: Long) {
        if (gen != latestGeneration.get()) {
            android.util.Log.d("ProxyVpnService", "Skipping superseded START gen=$gen (latest=${latestGeneration.get()})")
            return
        }

        if (isRunning || tunInterface != null) {
            val targetId = profileId ?: settingsRepository.selectedProfileId.first()
            if (targetId != null && targetId == currentProfileId &&
                vpnRepository.connectionState.value is ConnectionState.Connected
            ) {
                android.util.Log.i("ProxyVpnService", "Already connected to active profile, ignoring duplicate START gen=$gen")
                activeGeneration = gen
                return
            }
            if (tunInterface != null && vpnRepository.connectionState.value is ConnectionState.Connected) {
                handleSwitchCommand(profileId, gen)
                return
            }
            stopVpnTunnelInternal(emitDisconnected = false, stopServiceAtEnd = false)
            if (gen != latestGeneration.get()) return
        }

        try {
            activeGeneration = gen
            vpnRepository.updateState(ConnectionState.Connecting)
            startForegroundNotification(
                title = getString(R.string.notif_title_connecting),
                content = getString(R.string.notif_content_initializing),
                tone = NotifTone.CONNECTING
            )

            val activeProfile = if (profileId != null) {
                profileRepository.getProfileById(profileId)
            } else {
                val savedId = settingsRepository.selectedProfileId.first()
                savedId?.let { profileRepository.getProfileById(it) } ?: profileRepository.allProfiles.first().firstOrNull()
            }

            when (val validation = ProxyProfileValidator.validate(activeProfile, allowDemo = false)) {
                is ProfileValidationResult.Invalid -> {
                    android.util.Log.w("ProxyVpnService", "Refusing to start tunnel: ${validation.code} - ${validation.reason}")
                    vpnRepository.updateState(ConnectionState.Failed(validation.reason))
                    stopVpnTunnelInternal(
                        emitDisconnected = false,
                        stopServiceAtEnd = (gen == latestGeneration.get())
                    )
                    return
                }
                ProfileValidationResult.Valid -> Unit
            }

            val validatedProfile = activeProfile!!
            if (gen != latestGeneration.get()) return

            currentProfileId = validatedProfile.id
            currentProfileName = validatedProfile.name
            connectionStartTime = System.currentTimeMillis()

            val built = buildTunnelConfig(validatedProfile)
            dumpSanitizedConfig(built.configJson)
            android.util.Log.i(
                "ProxyVpnService",
                "Starting sing-box gen=$gen protocol=${validatedProfile.protocol} mode=${built.autoSelectMode} host=${AddressValidator.maskHost(validatedProfile.server)}:${validatedProfile.port} mixedPort=${built.localMixedPort} clashPort=${built.clashApiPort} configLen=${built.configJson.length}"
            )

            proxyCore.start(built.configJson, this@ProxyVpnService)
            if (gen != latestGeneration.get()) {
                android.util.Log.i("ProxyVpnService", "Start gen=$gen superseded immediately after proxyCore.start; rolling back")
                stopVpnTunnelInternal(emitDisconnected = false, stopServiceAtEnd = false)
                return
            }

            proxyCore.setScreenInteractive(isScreenInteractive)
            proxyCore.setAppTrafficTracker(appTrafficTracker)
            activeTunnelRegistry.setActive(
                profileId = validatedProfile.id,
                mixedPort = built.localMixedPort,
                clashPort = built.clashApiPort,
                clashSecret = built.clashApiSecret,
                autoSelectMode = built.autoSelectMode
            )

            val startT = if (connectionStartTime > 0L) connectionStartTime else System.currentTimeMillis()
            vpnRepository.updateState(
                ConnectionState.Connected(
                    profileName = validatedProfile.name,
                    connectedAt = startT
                )
            )
            NebulaVpnWidgetProvider.requestUpdate(this@ProxyVpnService)
            startForegroundNotification(
                title = getString(R.string.notif_title_connected, validatedProfile.name),
                content = getString(R.string.notif_content_protected),
                tone = NotifTone.CONNECTED
            )
            launchConnectivityProbe(validatedProfile.name, startT, gen, built.localMixedPort)

            attachCoreStateCollector(gen)
            if (isScreenInteractive) {
                startTrafficTicker()
            }
        } catch (e: CancellationException) {
            android.util.Log.i("ProxyVpnService", "handleStartCommand gen=$gen cancelled")
            stopVpnTunnelInternal(emitDisconnected = false, stopServiceAtEnd = false)
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ProxyVpnService", "handleStartCommand gen=$gen error: ${e.message}", e)
            if (gen == latestGeneration.get()) {
                vpnRepository.updateState(ConnectionState.Error(e.message ?: "Failed to start VPN"))
                stopVpnTunnelInternal(emitDisconnected = false, stopServiceAtEnd = true)
            } else {
                stopVpnTunnelInternal(emitDisconnected = false, stopServiceAtEnd = false)
            }
        }
    }

    private suspend fun handleSwitchCommand(profileId: String?, gen: Long) {
        if (gen != latestGeneration.get()) return
        if (tunInterface == null || vpnRepository.connectionState.value !is ConnectionState.Connected) {
            handleStartCommand(profileId, gen)
            return
        }

        try {
            val targetProfile = if (profileId != null) {
                profileRepository.getProfileById(profileId)
            } else {
                val savedId = settingsRepository.selectedProfileId.first()
                savedId?.let { profileRepository.getProfileById(it) }
            }

            when (val validation = ProxyProfileValidator.validate(targetProfile, allowDemo = false)) {
                is ProfileValidationResult.Invalid -> {
                    android.util.Log.w("ProxyVpnService", "Refusing hot-switch: ${validation.code} - ${validation.reason}")
                    vpnRepository.updateState(ConnectionState.Failed(validation.reason))
                    return
                }
                ProfileValidationResult.Valid -> Unit
            }

            val validatedTarget = targetProfile!!
            if (validatedTarget.id == currentProfileId && vpnRepository.connectionState.value is ConnectionState.Connected) {
                activeGeneration = gen
                android.util.Log.d("ProxyVpnService", "Profile already active on gen=$gen: ${validatedTarget.name}")
                return
            }

            activeGeneration = gen
            currentProfileId = validatedTarget.id
            currentProfileName = validatedTarget.name
            activeProfileName = validatedTarget.name
            settingsRepository.setSelectedProfileId(validatedTarget.id)

            val built = buildTunnelConfig(validatedTarget)
            dumpSanitizedConfig(built.configJson)
            android.util.Log.i(
                "ProxyVpnService",
                "Hot-switching sing-box gen=$gen protocol=${validatedTarget.protocol} mode=${built.autoSelectMode} host=${AddressValidator.maskHost(validatedTarget.server)}:${validatedTarget.port}"
            )
            proxyCore.reloadConfig(built.configJson)
            if (gen != latestGeneration.get()) return

            activeTunnelRegistry.setActive(
                profileId = validatedTarget.id,
                mixedPort = built.localMixedPort,
                clashPort = built.clashApiPort,
                clashSecret = built.clashApiSecret,
                autoSelectMode = built.autoSelectMode
            )
            val startT = if (connectionStartTime > 0L) connectionStartTime else System.currentTimeMillis()
            vpnRepository.updateState(
                ConnectionState.Connected(
                    profileName = validatedTarget.name,
                    connectedAt = startT
                )
            )
            NebulaVpnWidgetProvider.requestUpdate(this@ProxyVpnService)
            startForegroundNotification(
                title = getString(R.string.notif_title_connected, validatedTarget.name),
                content = getString(R.string.notif_content_protected),
                tone = NotifTone.CONNECTED
            )
            launchConnectivityProbe(validatedTarget.name, startT, gen, built.localMixedPort)
            attachCoreStateCollector(gen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ProxyVpnService", "handleSwitchCommand gen=$gen error: ${e.message}", e)
            if (gen == latestGeneration.get()) {
                vpnRepository.updateState(ConnectionState.Error(e.message ?: "Failed to switch server"))
            }
        }
    }

    private data class BuiltTunnelConfig(
        val configJson: String,
        val localMixedPort: Int,
        val clashApiPort: Int?,
        val clashApiSecret: String?,
        val autoSelectMode: AutoSelectMode
    )

    private fun generateSessionSecret(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private suspend fun buildTunnelConfig(activeProfile: ProxyProfile): BuiltTunnelConfig {
        val customRules = routingRepository.allRules.first()
        val routingMode = settingsRepository.routingMode.first()
        val targetPackages = settingsRepository.targetPackages.first()
        val remoteDns = settingsRepository.remoteDnsUrl.first()
        val fakeDns = settingsRepository.fakeDnsEnabled.first()
        val killSwitch = settingsRepository.killSwitchEnabled.first()
        val localMixedPort = settingsRepository.localPortMixedInbound.first() ?: 2080
        val ipv6 = settingsRepository.ipv6Enabled.first()
        val blockQuic = settingsRepository.blockQuic.first()
        val allowBypass = settingsRepository.allowBypass.first()
        val bindUnderlying = settingsRepository.bindUnderlyingNetworks.first()
        val isMetered = settingsRepository.isMetered.first()
        val protectWearable = settingsRepository.protectWearable.first()
        val lanSharing = settingsRepository.lanSharingEnabled.first()
        val lanPort = settingsRepository.lanSharingPort.first()
        val lanPassword = settingsRepository.lanSharingPassword.first()
        val ipv6Mode = settingsRepository.ipv6Mode.first()
        val tlsFragment = settingsRepository.tlsFragmentEnabled.first()
        val clashApiEnabled = settingsRepository.clashApiEnabled.first()
        val autoSelectModeStr = settingsRepository.autoSelectMode.first()
        val autoSelectMode = runCatching { AutoSelectMode.valueOf(autoSelectModeStr) }.getOrDefault(AutoSelectMode.SINGLE)

        cachedRoutingMode = routingMode
        cachedTargetPackages = targetPackages
        cachedAllowBypass = allowBypass
        cachedBindUnderlyingNetworks = bindUnderlying
        cachedIsMetered = isMetered
        cachedProtectWearable = protectWearable

        val powerProfileId = settingsRepository.powerProfile.first()
        val profileEnum = PowerProfile.fromId(powerProfileId)

        val candidateProfiles = if (autoSelectMode != AutoSelectMode.SINGLE) {
            val all = profileRepository.allProfiles.first()
            val sameSub = activeProfile.subscriptionId?.let { subId ->
                all.filter { it.subscriptionId == subId }
            }
            if (!sameSub.isNullOrEmpty() && sameSub.size >= 2) sameSub else all
        } else {
            emptyList()
        }

        val clashPort = if (clashApiEnabled) 19090 else null
        val clashSecret = if (clashApiEnabled) generateSessionSecret() else null

        val configJson = SingBoxConfigBuilder.build(
            SingBoxConfigBuilder.BuildConfig(
                activeProfile = activeProfile,
                allProfiles = candidateProfiles,
                autoSelectMode = autoSelectMode,
                customRules = customRules,
                routingMode = routingMode,
                targetPackages = targetPackages,
                remoteDnsUrl = remoteDns,
                fakeDnsEnabled = fakeDns,
                killSwitchEnabled = killSwitch,
                localPortMixedInbound = localMixedPort,
                ipv6Enabled = ipv6,
                ipv6Mode = ipv6Mode,
                blockQuic = blockQuic,
                exemptWearableQuic = protectWearable,
                tlsFragmentEnabled = tlsFragment,
                lanSharingEnabled = lanSharing,
                lanSharingPort = lanPort,
                lanSharingPassword = lanPassword,
                logLevel = profileEnum.coreLogLevel,
                tunStack = profileEnum.tunStack,
                endpointIndependentNat = profileEnum.endpointIndependentNat,
                clashApiPort = clashPort,
                clashApiSecret = clashSecret
            )
        )
        return BuiltTunnelConfig(
            configJson = configJson,
            localMixedPort = localMixedPort,
            clashApiPort = clashPort,
            clashApiSecret = clashSecret,
            autoSelectMode = autoSelectMode
        )
    }

    private suspend fun handleReloadCommand(gen: Long) {
        if (gen != latestGeneration.get()) return
        if (!isRunning || tunInterface == null || vpnRepository.connectionState.value !is ConnectionState.Connected) {
            return
        }
        val activeId = currentProfileId ?: settingsRepository.selectedProfileId.first() ?: return
        val activeProfile = profileRepository.getProfileById(activeId) ?: return
        if (ProxyProfileValidator.validate(activeProfile, allowDemo = false) !is ProfileValidationResult.Valid) {
            return
        }
        try {
            activeGeneration = gen
            val built = buildTunnelConfig(activeProfile)
            dumpSanitizedConfig(built.configJson)
            proxyCore.reloadConfig(built.configJson)
            if (gen != latestGeneration.get()) return
            activeTunnelRegistry.setActive(
                profileId = activeProfile.id,
                mixedPort = built.localMixedPort,
                clashPort = built.clashApiPort,
                clashSecret = built.clashApiSecret,
                autoSelectMode = built.autoSelectMode
            )
            attachCoreStateCollector(gen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ProxyVpnService", "Live config reload failed: ${e.message}")
        }
    }

    private suspend fun handleStopCommand(gen: Long) {
        val isLatest = (gen == latestGeneration.get())
        stopVpnTunnelInternal(
            emitDisconnected = isLatest,
            stopServiceAtEnd = isLatest
        )
    }

    private fun attachCoreStateCollector(gen: Long) {
        stateCollectorJob?.cancel()
        stateCollectorJob = serviceScope.launch {
            var observedConnected = false
            proxyCore.state.collect { state ->
                if (gen != activeGeneration || gen != latestGeneration.get()) {
                    return@collect
                }
                when (state) {
                    is ConnectionState.Connected -> {
                        observedConnected = true
                    }
                    is ConnectionState.Error -> {
                        vpnRepository.updateState(state)
                        val stopGen = latestGeneration.incrementAndGet()
                        commandChannel.trySend(ServiceCommand.Stop(stopGen))
                    }
                    is ConnectionState.Disconnected -> {
                        if (observedConnected) {
                            vpnRepository.updateState(state)
                            val stopGen = latestGeneration.incrementAndGet()
                            commandChannel.trySend(ServiceCommand.Stop(stopGen))
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun stopVpnTunnelInternal(
        emitDisconnected: Boolean = true,
        stopServiceAtEnd: Boolean = true
    ) {
        android.util.Log.i("ProxyVpnService", "Stopping VPN tunnel internally (emitDisconnected=$emitDisconnected, stopServiceAtEnd=$stopServiceAtEnd)...")
        probeJob?.cancel()
        probeJob = null
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        statsCollectorJob?.cancel()
        statsCollectorJob = null
        trafficTickerJob?.cancel()
        trafficTickerJob = null
        activeTunnelRegistry.clear()

        if (emitDisconnected && vpnRepository.connectionState.value !is ConnectionState.Disconnected) {
            vpnRepository.updateState(ConnectionState.Disconnecting)
        }

        // 1. Stop proxyCore FIRST so Go's sing-box closes its dup'd TUN fd and releases sockets cleanly
        try {
            kotlinx.coroutines.withTimeoutOrNull(2500L) {
                proxyCore.stop()
            }
        } catch (e: Exception) {
            android.util.Log.e("ProxyVpnService", "proxyCore.stop error: ${e.message}", e)
        }

        // 2. Close Java-side ParcelFileDescriptor without double-closing libbox's detached dup fd
        try {
            tunInterface?.close()
            android.util.Log.i("ProxyVpnService", "tunInterface closed successfully")
        } catch (e: Exception) {
            android.util.Log.e("ProxyVpnService", "Error closing tunInterface: ${e.message}", e)
        }
        tunInterface = null

        // 3. Tear down foreground service and notification cleanly
        stopForeground(STOP_FOREGROUND_REMOVE)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
        nm?.cancel(NOTIFICATION_ID)

        currentProfileId = null
        currentProfileName = null
        isRunning = false
        activeProfileName = null
        connectionStartTime = 0L

        if (emitDisconnected) {
            vpnRepository.updateState(ConnectionState.Disconnected)
            NebulaVpnWidgetProvider.requestUpdate(this@ProxyVpnService)
        }
        if (stopServiceAtEnd) {
            stopSelf()
        }
        android.util.Log.i("ProxyVpnService", "VPN tunnel stopped cleanly")
    }

    /**
     * TunProvider implementation called by libbox's PlatformInterface.
     * The VpnService.Builder is created here using libbox's TunOptions plus user split-tunneling.
     */
    override fun openTun(options: TunOptions): Int {
        val builder = Builder()
        builder.setSession("Nebula")

        val mtu = options.mtu
        if (mtu > 0) {
            builder.setMtu(mtu)
        }

        // Add IPv4 addresses
        var hasIpv4Address = false
        val inet4Addresses = options.inet4Address
        if (inet4Addresses != null) {
            while (inet4Addresses.hasNext()) {
                val prefix = inet4Addresses.next()
                builder.addAddress(prefix.address(), prefix.prefix())
                hasIpv4Address = true
            }
        }
        if (!hasIpv4Address) {
            builder.addAddress("172.19.0.1", 30)
        }

        // Add IPv6 addresses if configured
        var hasIpv6Address = false
        val inet6Addresses = options.inet6Address
        if (inet6Addresses != null) {
            while (inet6Addresses.hasNext()) {
                val prefix = inet6Addresses.next()
                builder.addAddress(prefix.address(), prefix.prefix())
                hasIpv6Address = true
            }
        }

        // Add Routes if autoRoute is enabled
        if (options.autoRoute) {
            val inet4Routes = options.inet4RouteAddress
            var hasIpv4Route = false
            if (inet4Routes != null) {
                while (inet4Routes.hasNext()) {
                    val prefix = inet4Routes.next()
                    builder.addRoute(prefix.address(), prefix.prefix())
                    hasIpv4Route = true
                }
            }
            if (!hasIpv4Route) {
                builder.addRoute("0.0.0.0", 0)
            }

            // Only add IPv6 routes if an IPv6 address was configured (default OFF for v2rayNG parity)
            if (hasIpv6Address) {
                val inet6Routes = options.inet6RouteAddress
                var hasIpv6Route = false
                if (inet6Routes != null) {
                    while (inet6Routes.hasNext()) {
                        val prefix = inet6Routes.next()
                        builder.addRoute(prefix.address(), prefix.prefix())
                        hasIpv6Route = true
                    }
                }
                if (!hasIpv6Route) {
                    builder.addRoute("::", 0)
                }
            }
        }

        // Add DNS Servers - public reliable DNS servers with DoH detour through proxy (INCY parity: never add Russian DNS to avoid poisoning)
        builder.addDnsServer("1.1.1.1")
        builder.addDnsServer("8.8.8.8")
        try {
            val dnsServers = options.dnsServerAddress
            if (dnsServers != null) {
                while (dnsServers.hasNext()) {
                    val dns = dnsServers.next()
                    if (dns.isNotBlank() && dns != "1.1.1.1" && dns != "8.8.8.8" && dns != "77.88.8.8") {
                        builder.addDnsServer(dns)
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("ProxyVpnService", "Error reading dnsServerAddress: ${e.message}")
        }

        // Apply allowBypass if enabled (allows companion services and socket binding to physical networks)
        if (cachedAllowBypass) {
            builder.allowBypass()
        }

        // Apply metered network flag if supported
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(cachedIsMetered)
        }

        // Apply Split Tunneling synchronously before establish()
        SplitTunnelApplier.apply(
            builder = builder,
            packageManager = packageManager,
            ownPackageName = packageName,
            mode = cachedRoutingMode,
            targetPackages = cachedTargetPackages,
            protectWearableServices = cachedProtectWearable
        )

        val pfd = builder.establish()
        if (pfd == null) {
            android.util.Log.e("ProxyVpnService", "VpnService.Builder.establish() returned null! (Is VPN prepared?)")
            throw IllegalStateException("VpnService.Builder.establish() returned null")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            if (cachedBindUnderlyingNetworks) {
                setUnderlyingNetworks(null)
            } else {
                setUnderlyingNetworks(emptyArray())
            }
        }
        val previousPfd = tunInterface
        tunInterface = pfd
        if (previousPfd != null && previousPfd !== pfd) {
            runCatching { previousPfd.close() }
        }
        val nativeFd = pfd.fd
        android.util.Log.i("ProxyVpnService", "TUN established successfully, fd=$nativeFd")
        isRunning = true
        activeProfileName = currentProfileName
        return nativeFd
    }

    override fun protect(fd: Int): Boolean {
        val res = super.protect(fd)
        if (!res) {
            android.util.Log.e("ProxyVpnService", "VpnService.protect($fd) returned false")
        }
        return res
    }

    override fun onRevoke() {
        val gen = latestGeneration.incrementAndGet()
        activeGeneration = gen
        vpnRepository.onVpnRevoked()
        commandChannel.trySend(ServiceCommand.Stop(gen))
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        super.onDestroy()
        activeTunnelRegistry.clear()
        val gen = latestGeneration.incrementAndGet()
        activeGeneration = gen
        screenReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {}
            screenReceiver = null
        }
        commandChannel.close()
        serviceScope.cancel()
        cleanupScope.launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(1500L) {
                    proxyCore.stop()
                }
            } catch (_: Exception) {
            } finally {
                try {
                    tunInterface?.close()
                } catch (_: Exception) {}
                tunInterface = null
            }
        }
        isRunning = false
        activeProfileName = null
    }

    private enum class NotifTone { CONNECTING, CONNECTED, DEGRADED }

    private fun startForegroundNotification(
        title: String,
        content: String,
        tone: NotifTone = NotifTone.CONNECTED
    ) {
        lastNotifTitle = title
        lastNotifContent = content
        lastNotifTone = tone
        val notification = buildForegroundNotification(title, content, tone)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun launchConnectivityProbe(profileName: String, startT: Long, gen: Long, proxyPort: Int) {
        probeJob?.cancel()
        probeJob = serviceScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(1800)
            if (gen != activeGeneration || gen != latestGeneration.get() ||
                vpnRepository.connectionState.value !is ConnectionState.Connected
            ) return@launch

            var ok = probeProxyConnectivity(proxyPort)
            if (!ok) {
                kotlinx.coroutines.delay(1500)
                if (gen != activeGeneration || gen != latestGeneration.get() ||
                    vpnRepository.connectionState.value !is ConnectionState.Connected
                ) return@launch
                ok = probeProxyConnectivity(proxyPort)
            }
            if (gen != activeGeneration || gen != latestGeneration.get() ||
                vpnRepository.connectionState.value !is ConnectionState.Connected
            ) return@launch

            if (!ok) {
                android.util.Log.w("ProxyVpnService", "Active probe failed: node $profileName dropped test packets")
                vpnRepository.updateState(
                    ConnectionState.Connected(
                        profileName = profileName,
                        connectedAt = startT,
                        isDegraded = true,
                        warning = "No internet access through proxy"
                    )
                )
                startForegroundNotification(
                    title = getString(R.string.notif_title_degraded, profileName),
                    content = getString(R.string.notif_content_degraded),
                    tone = NotifTone.DEGRADED
                )
            } else {
                android.util.Log.i("ProxyVpnService", "Active probe succeeded: node $profileName verified healthy")
                vpnRepository.updateState(
                    ConnectionState.Connected(
                        profileName = profileName,
                        connectedAt = startT,
                        isDegraded = false,
                        warning = null
                    )
                )
                startForegroundNotification(
                    title = getString(R.string.notif_title_connected, profileName),
                    content = getString(R.string.notif_content_protected),
                    tone = NotifTone.CONNECTED
                )
            }
        }
    }

    private fun probeProxyConnectivity(proxyPort: Int = 2080): Boolean {
        val proxy = java.net.Proxy(java.net.Proxy.Type.HTTP, java.net.InetSocketAddress("127.0.0.1", proxyPort))
        val testUrls = listOf(
            "http://cp.cloudflare.com/generate_204",
            "http://connectivitycheck.gstatic.com/generate_204",
            "http://1.1.1.1/generate_204",
            "http://www.google.com/generate_204"
        )
        for (urlStr in testUrls) {
            try {
                val url = java.net.URL(urlStr)
                val conn = url.openConnection(proxy) as java.net.HttpURLConnection
                conn.connectTimeout = 3500
                conn.readTimeout = 3500
                conn.instanceFollowRedirects = false
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile; Nebula-VPN)")
                try {
                    val code = conn.responseCode
                    if (code in 200..399) return true
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                android.util.Log.d("ProxyVpnService", "Probe url $urlStr failed via proxy: ${e.message}")
            }
        }
        return false
    }

    private var lastNotifTitle: String? = null
    private var lastNotifContent: String? = null
    private var lastNotifTone: NotifTone? = null
    private var cachedPendingIntent: PendingIntent? = null
    private var cachedDisconnectIntent: PendingIntent? = null
    private var cachedDoctorIntent: PendingIntent? = null

    private fun startTrafficTicker() {
        trafficTickerJob?.cancel()
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val interactive = powerManager?.isInteractive ?: isScreenInteractive
        if (!interactive) return // Screen locked: zero background tickers

        lastUidRxBytes = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid())
        lastUidTxBytes = android.net.TrafficStats.getUidTxBytes(android.os.Process.myUid())
        lastTrafficSampleTimeMs = System.currentTimeMillis()
        accumulatedRxBytes = 0L
        accumulatedTxBytes = 0L

        trafficTickerJob = serviceScope.launch(Dispatchers.IO) {
            var lastNotifUpdateTime = 0L

            while (isActive) {
                val profileEnum = cachedPowerProfile
                val showSpeed = cachedShowSpeed
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                val isCurrentInteractive = pm?.isInteractive ?: isScreenInteractive

                if (!isCurrentInteractive) {
                    // Screen locked: exit ticker loop cleanly to conserve 100% CPU
                    break
                }

                kotlinx.coroutines.delay(profileEnum.interactiveIntervalMs)
                if (!isActive) break

                val now = System.currentTimeMillis()
                val deltaSec = ((now - lastTrafficSampleTimeMs).coerceAtLeast(500L)) / 1000.0
                lastTrafficSampleTimeMs = now

                val currentUidRx = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid())
                val currentUidTx = android.net.TrafficStats.getUidTxBytes(android.os.Process.myUid())

                var deltaRx = 0L
                var deltaTx = 0L

                if (lastUidRxBytes >= 0 && currentUidRx >= lastUidRxBytes) {
                    deltaRx = currentUidRx - lastUidRxBytes
                }
                if (lastUidTxBytes >= 0 && currentUidTx >= lastUidTxBytes) {
                    deltaTx = currentUidTx - lastUidTxBytes
                }

                lastUidRxBytes = currentUidRx
                lastUidTxBytes = currentUidTx

                accumulatedRxBytes += deltaRx
                accumulatedTxBytes += deltaTx

                val rxSpeedBps = if (deltaSec > 0) (deltaRx / deltaSec).toLong() else 0L
                val txSpeedBps = if (deltaSec > 0) (deltaTx / deltaSec).toLong() else 0L

                val coreStats = proxyCore.stats.value
                val finalRxSpeed = maxOf(rxSpeedBps, coreStats.downloadSpeedBps)
                val finalTxSpeed = maxOf(txSpeedBps, coreStats.uploadSpeedBps)
                val finalTotalRx = maxOf(accumulatedRxBytes, coreStats.totalDownloadBytes)
                val finalTotalTx = maxOf(accumulatedTxBytes, coreStats.totalUploadBytes)

                val stats = TrafficStats(
                    uploadSpeedBps = if (isCurrentInteractive) finalTxSpeed else 0L,
                    downloadSpeedBps = if (isCurrentInteractive) finalRxSpeed else 0L,
                    totalUploadBytes = finalTotalTx,
                    totalDownloadBytes = finalTotalRx,
                    memoryUsageBytes = coreStats.memoryUsageBytes,
                    activeConnections = coreStats.activeConnections
                )

                vpnRepository.updateStats(stats)

                // Update notification ONLY when screen is interactive AND user enabled speed in notification.
                // When screen is off, zero notification IPC occurs. Throttled to >= 2500ms to eliminate Binder storms.
                if (isCurrentInteractive && showSpeed && currentProfileName != null && vpnRepository.connectionState.value is ConnectionState.Connected) {
                    val minInterval = maxOf(2500L, profileEnum.interactiveIntervalMs)
                    if (now - lastNotifUpdateTime >= minInterval) {
                        lastNotifUpdateTime = now
                        val name = currentProfileName ?: ""
                        val notifTitle = getString(R.string.notif_title_connected, name)
                        val notifContent = "↓ ${formatSpeed(finalRxSpeed)}   ↑ ${formatSpeed(finalTxSpeed)}"
                        val tone = if ((vpnRepository.connectionState.value as? ConnectionState.Connected)?.isDegraded == true) {
                            NotifTone.DEGRADED
                        } else {
                            NotifTone.CONNECTED
                        }
                        updateForegroundNotification(notifTitle, notifContent, tone)
                    }
                }
            }
        }
    }

    private fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0) return "0 KB/s"
        val kb = bytesPerSec / 1024.0
        if (kb < 1000) {
            return String.format(java.util.Locale.US, "%.1f KB/s", kb)
        }
        val mb = kb / 1024.0
        return String.format(java.util.Locale.US, "%.1f MB/s", mb)
    }

    private fun buildForegroundNotification(
        title: String,
        content: String,
        tone: NotifTone
    ): Notification {
        val pendingIntent = cachedPendingIntent ?: PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        ).also { cachedPendingIntent = it }

        val disconnectIntent = cachedDisconnectIntent ?: PendingIntent.getService(
            this,
            1,
            Intent(this, ProxyVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        ).also { cachedDisconnectIntent = it }

        val smallIconRes = when (tone) {
            NotifTone.CONNECTING -> R.drawable.ic_stat_nebula_connecting
            NotifTone.DEGRADED -> R.drawable.ic_stat_nebula_warning
            NotifTone.CONNECTED -> R.drawable.ic_stat_nebula
        }
        val accentTint = if (tone == NotifTone.DEGRADED) 0xFFF59E0B.toInt() else 0xFF38BDF8.toInt()

        val builder = NotificationCompat.Builder(this, NebulaApp.VPN_NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(smallIconRes)
            .setColor(accentTint)
            .setContentIntent(pendingIntent)
            .addAction(0, getString(R.string.notif_action_disconnect), disconnectIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setUsesChronometer(tone != NotifTone.CONNECTING)
            .setShowWhen(true)

        if (tone == NotifTone.DEGRADED) {
            val doctorIntent = cachedDoctorIntent ?: PendingIntent.getActivity(
                this,
                2,
                Intent(this, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_SCREEN, "doctor")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            ).also { cachedDoctorIntent = it }
            builder.addAction(0, getString(R.string.notif_action_diagnose), doctorIntent)
        }

        return builder.build()
    }

    private fun updateForegroundNotification(
        title: String,
        content: String,
        tone: NotifTone = NotifTone.CONNECTED
    ) {
        if (title == lastNotifTitle && content == lastNotifContent && tone == lastNotifTone) {
            return // Skip IPC if content and icon tone have not changed
        }
        lastNotifTitle = title
        lastNotifContent = content
        lastNotifTone = tone

        try {
            val notification = buildForegroundNotification(title, content, tone)
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            android.util.Log.w("ProxyVpnService", "Failed to update notification: ${e.message}")
        }
    }

    private fun dumpSanitizedConfig(configJson: String) {
        if (!app.nebula.vpn.core.OptimizationFlags.dumpConfigOnStart) return
        try {
            val sanitized = configJson
                .replace(Regex("\"uuid\"\\s*:\\s*\"[^\"]+\""), "\"uuid\": \"[REDACTED]\"")
                .replace(Regex("\"password\"\\s*:\\s*\"[^\"]+\""), "\"password\": \"[REDACTED]\"")
                .replace(Regex("\"private_key\"\\s*:\\s*\"[^\"]+\""), "\"private_key\": \"[REDACTED]\"")
                .replace(Regex("\"public_key\"\\s*:\\s*\"[^\"]+\""), "\"public_key\": \"[REDACTED]\"")
                .replace(Regex("\"pre_shared_key\"\\s*:\\s*\"[^\"]+\""), "\"pre_shared_key\": \"[REDACTED]\"")
                .replace(Regex("\"secret\"\\s*:\\s*\"[^\"]+\""), "\"secret\": \"[REDACTED]\"")
            val targetFile = java.io.File(filesDir, "last_generated_config.json")
            targetFile.writeText(sanitized)
            android.util.Log.d("ProxyVpnService", "Dumped sanitized sing-box config (${sanitized.length} chars) to ${targetFile.name}")
        } catch (e: Exception) {
            android.util.Log.w("ProxyVpnService", "Failed to dump sanitized config: ${e.message}")
        }
    }
}
