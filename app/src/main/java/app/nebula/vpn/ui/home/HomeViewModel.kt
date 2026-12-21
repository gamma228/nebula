package app.nebula.vpn.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nebula.vpn.core.demo.DemoConnectionPreset
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.proxy.LatencyTester
import app.nebula.vpn.core.proxy.PingTester
import app.nebula.vpn.core.proxy.ProbeMethod
import app.nebula.vpn.core.proxy.ServerTestState
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.SubscriptionRepository
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.data.repository.VpnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val vpnRepository: VpnRepository,
    private val profileRepository: ProfileRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val settingsRepository: SettingsRepository,
    private val themeRepository: ThemeRepository,
    private val pingTester: PingTester,
    private val latencyTester: LatencyTester,
    private val demoModeManager: DemoModeManager
) : ViewModel() {

    val isDemoMode: StateFlow<Boolean> = demoModeManager.isDemoMode
    val demoScenario: StateFlow<DemoScenario> = demoModeManager.scenario
    val demoConnectionPreset: StateFlow<DemoConnectionPreset> = demoModeManager.connectionPreset

    val connectionState: StateFlow<ConnectionState> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.connectionState,
        vpnRepository.connectionState
    ) { isDemo, demoState, realState ->
        if (isDemo) demoState else realState
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ConnectionState.Disconnected)

    val trafficStats: StateFlow<TrafficStats> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.trafficStats,
        vpnRepository.trafficStats
    ) { isDemo, demoStats, realStats ->
        if (isDemo) demoStats else realStats
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrafficStats())

    val activeTheme: StateFlow<ThemeConfig> = themeRepository.activeTheme.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ThemeRepository.DEFAULT_THEME
    )

    val routingMode: StateFlow<AppRoutingMode> = settingsRepository.routingMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppRoutingMode.GLOBAL
    )

    val subscriptionCount: StateFlow<Int> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.subscriptions,
        subscriptionRepository.allSubscriptions
    ) { isDemo, demoSubs, realSubs ->
        if (isDemo) demoSubs.size else realSubs.size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _isTestingActivePing = MutableStateFlow(false)
    val isTestingActivePing: StateFlow<Boolean> = _isTestingActivePing.asStateFlow()

    private val _realSelectedProfile = MutableStateFlow<ProxyProfile?>(null)

    val allProfiles: StateFlow<List<ProxyProfile>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.profiles,
        profileRepository.allProfiles
    ) { isDemo, demoList, realList ->
        if (isDemo) demoList else realList
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedProfile: StateFlow<ProxyProfile?> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.profiles,
        demoModeManager.selectedProfileId,
        _realSelectedProfile
    ) { isDemo, demoList, demoId, realSelected ->
        if (isDemo) {
            demoList.firstOrNull { it.id == demoId } ?: demoList.firstOrNull()
        } else {
            realSelected
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeSubscription: StateFlow<SubscriptionEntity?> = combine(
        selectedProfile,
        demoModeManager.isDemoMode,
        demoModeManager.subscriptions,
        subscriptionRepository.allSubscriptions
    ) { profile, isDemo, demoSubs, realSubs ->
        val subs = if (isDemo) demoSubs else realSubs
        if (profile?.subscriptionId != null) {
            subs.find { it.id == profile.subscriptionId } ?: subs.firstOrNull()
        } else {
            subs.firstOrNull()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _isRefreshingSubscription = MutableStateFlow(false)
    val isRefreshingSubscription: StateFlow<Boolean> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.scenario,
        _isRefreshingSubscription
    ) { isDemo, scen, refreshing ->
        if (isDemo && scen == DemoScenario.LOADING) true else refreshing
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _realConnectionDurationSeconds = MutableStateFlow(0L)
    val connectionDurationSeconds: StateFlow<Long> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.durationSeconds,
        _realConnectionDurationSeconds
    ) { isDemo, demoSec, realSec ->
        if (isDemo) demoSec else realSec
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _realDownloadHistory = MutableStateFlow<List<Long>>(List(30) { 0L })
    val downloadHistory: StateFlow<List<Long>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.downloadHistory,
        _realDownloadHistory
    ) { isDemo, demoHist, realHist ->
        if (isDemo) demoHist else realHist
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), List(30) { 0L })

    private val _realUploadHistory = MutableStateFlow<List<Long>>(List(30) { 0L })
    val uploadHistory: StateFlow<List<Long>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.uploadHistory,
        _realUploadHistory
    ) { isDemo, demoHist, realHist ->
        if (isDemo) demoHist else realHist
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), List(30) { 0L })

    private var uiStatsJob: Job? = null
    private var durationTimerJob: Job? = null

    init {
        // Keep _realSelectedProfile synchronized with both selectedProfileId and live DB updates (e.g. ping results)
        viewModelScope.launch {
            combine(
                settingsRepository.selectedProfileId,
                profileRepository.allProfiles
            ) { id, all ->
                if (id != null) {
                    all.firstOrNull { it.id == id } ?: all.firstOrNull()
                } else {
                    all.firstOrNull()
                }
            }.collect { resolved ->
                _realSelectedProfile.value = resolved
            }
        }
    }

    /**
     * Called when the HomeScreen composable becomes active/visible.
     * Starts waveform chart collection and 1s duration timer only while the user is actually looking at the screen.
     */
    fun onHomeScreenVisible() {
        demoModeManager.setUiVisible(true)
        if (uiStatsJob == null) {
            uiStatsJob = viewModelScope.launch {
                vpnRepository.trafficStats.collect { stats ->
                    if (!demoModeManager.isDemoMode.value) {
                        if (vpnRepository.connectionState.value is ConnectionState.Connected) {
                            _realDownloadHistory.value = (_realDownloadHistory.value.drop(1) + stats.downloadSpeedBps)
                            _realUploadHistory.value = (_realUploadHistory.value.drop(1) + stats.uploadSpeedBps)
                        } else {
                            _realDownloadHistory.value = List(30) { 0L }
                            _realUploadHistory.value = List(30) { 0L }
                        }
                    }
                }
            }
        }
        if (durationTimerJob == null) {
            durationTimerJob = viewModelScope.launch {
                combine(vpnRepository.connectionState, demoModeManager.isDemoMode) { state, demo ->
                    if (demo) null else (state as? ConnectionState.Connected)?.connectedAt
                }.collectLatest { start ->
                    if (start == null || start <= 0L) {
                        _realConnectionDurationSeconds.value = 0L
                        return@collectLatest
                    }
                    while (isActive) {
                        _realConnectionDurationSeconds.value = (System.currentTimeMillis() - start).coerceAtLeast(0L) / 1000L
                        delay(1000L)
                    }
                }
            }
        }
    }

    /**
     * Called when the HomeScreen is disposed (navigated away or app backgrounded).
     * Immediately terminates UI polling loops to conserve battery and CPU.
     */
    fun onHomeScreenHidden() {
        demoModeManager.setUiVisible(false)
        uiStatsJob?.cancel()
        uiStatsJob = null
        durationTimerJob?.cancel()
        durationTimerJob = null
    }

    fun setDemoScenario(scenario: DemoScenario) {
        demoModeManager.applyScenario(scenario)
    }

    fun setDemoConnectionPreset(preset: DemoConnectionPreset) {
        demoModeManager.applyConnectionPreset(preset)
    }

    fun exitDemoMode() {
        demoModeManager.disableDemo()
    }

    fun selectProfile(id: String) {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.selectProfileInDemo(id)
            return
        }
        viewModelScope.launch {
            settingsRepository.setSelectedProfileId(id)
            val profile = profileRepository.getProfileById(id)
            _realSelectedProfile.value = profile
            if (vpnRepository.connectionState.value is ConnectionState.Connected) {
                vpnRepository.switchProfile(id)
            }
        }
    }

    fun refreshActiveSubscription() {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.simulatePingInDemo()
            return
        }
        val sub = activeSubscription.value ?: return
        viewModelScope.launch {
            _isRefreshingSubscription.value = true
            subscriptionRepository.refreshSubscription(sub.id)
            _isRefreshingSubscription.value = false
        }
    }

    fun pingActiveServer() {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.simulatePingInDemo()
            return
        }
        val profile = _realSelectedProfile.value ?: return
        if (_isTestingActivePing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isTestingActivePing.value = true
            try {
                val mode = settingsRepository.pingMode.first()
                val method = when (mode.uppercase()) {
                    "HTTP" -> ProbeMethod.HTTP_GET
                    "TLS" -> ProbeMethod.TLS_HANDSHAKE
                    else -> ProbeMethod.TCP_HANDSHAKE
                }
                val result = latencyTester.testSingle(
                    profile = profile,
                    method = method,
                    timeoutMs = 5000L,
                    forceRefresh = true
                )
                val latency = if (result is ServerTestState.Ok) result.latencyMs else -1L
                profileRepository.updatePing(profile.id, latency)
                val updated = profileRepository.getProfileById(profile.id)
                if (updated != null) {
                    _realSelectedProfile.value = updated
                }
            } finally {
                _isTestingActivePing.value = false
            }
        }
    }

    fun toggleConnection() {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.toggleConnectionInDemo()
            return
        }
        val state = vpnRepository.connectionState.value
        if (state is ConnectionState.Disconnecting) {
            return
        }
        android.util.Log.i("HomeViewModel", "toggleConnection called, current state = $state")
        if (state is ConnectionState.Connected || state is ConnectionState.Connecting) {
            vpnRepository.stopVpn()
        } else {
            val profile = _realSelectedProfile.value
            if (profile != null) {
                vpnRepository.startVpn(profile.id)
            } else {
                viewModelScope.launch {
                    val first = profileRepository.allProfiles.first().firstOrNull()
                    if (first != null) {
                        _realSelectedProfile.value = first
                        settingsRepository.setSelectedProfileId(first.id)
                        vpnRepository.startVpn(first.id)
                    }
                }
            }
        }
    }
}
