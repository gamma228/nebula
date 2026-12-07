package app.nebula.vpn.ui.tools

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nebula.vpn.core.clash.ActiveConnection
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.PowerProfile
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.proxy.LatencyTester
import app.nebula.vpn.core.proxy.ProbeMethod
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.core.proxy.ServerTestState
import app.nebula.vpn.data.repository.ConnectionsRepository
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.VpnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BatteryReport(
    val elapsedCpuTimeMs: Long,
    val formattedCpuTime: String,
    val liveThreadCount: Int,
    val powerProfile: PowerProfile,
    val showSpeedInNotification: Boolean,
    val appUptimeMs: Long,
    val formattedUptime: String,
    val isInteractive: Boolean,
    val diagnostics: List<String>
)

@HiltViewModel
class ToolsViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val appTrafficTracker: app.nebula.vpn.core.diagnostics.AppTrafficTracker,
    private val proxyCore: ProxyCore,
    private val latencyTester: LatencyTester,
    private val connectionsRepository: ConnectionsRepository,
    private val vpnRepository: VpnRepository,
    private val demoModeManager: DemoModeManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _activeConnections = MutableStateFlow<List<ActiveConnection>>(emptyList())
    val activeConnections: StateFlow<List<ActiveConnection>> = _activeConnections.asStateFlow()

    val isVpnConnected: StateFlow<Boolean> = combine(
        vpnRepository.connectionState,
        demoModeManager.isDemoMode
    ) { state, isDemo ->
        !isDemo && state is ConnectionState.Connected
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun refreshConnections() {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = connectionsRepository.fetchConnections()
            _activeConnections.value = snap?.connections ?: emptyList()
        }
    }

    fun closeConnection(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            connectionsRepository.closeConnection(id)
            refreshConnections()
        }
    }

    fun closeAllConnections() {
        viewModelScope.launch(Dispatchers.IO) {
            connectionsRepository.closeAllConnections()
            _activeConnections.value = emptyList()
        }
    }

    companion object {
        const val MAX_BOUNDED_LOGS = 500
    }

    private val _isBatchPinging = MutableStateFlow(false)
    val isBatchPinging: StateFlow<Boolean> = _isBatchPinging.asStateFlow()

    private var clearedLogCountOffset: Int = 0

    val isTrafficRecording: StateFlow<Boolean> = appTrafficTracker.isRecording
    val trafficRemainingSeconds: StateFlow<Int> = appTrafficTracker.remainingSeconds
    val appTrafficSummaries: StateFlow<List<app.nebula.vpn.core.diagnostics.AppTrafficSummary>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.appTrafficSummaries,
        appTrafficTracker.summaries
    ) { isDemo, demoSummaries, realSummaries ->
        if (isDemo) demoSummaries else realSummaries
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun startTrafficCapture(durationSeconds: Int = 60) {
        if (demoModeManager.isDemoMode.value) return
        appTrafficTracker.startCapture(durationSeconds)
    }

    fun stopTrafficCapture() {
        appTrafficTracker.stopCapture()
    }

    fun exportTrafficCaptureReport(): String {
        val list = appTrafficSummaries.value
        if (list.isEmpty()) return "No app traffic captured yet. Tap 'Record 60s' and perform actions on phone or watch."
        val sb = StringBuilder()
        sb.appendLine("=== Nebula Traffic by App Diagnostic Report ===")
        sb.appendLine("Captured Entries: ${list.size}")
        sb.appendLine("Timestamp: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
        sb.appendLine("--------------------------------------------------")
        for (item in list) {
            sb.appendLine("App: ${item.appLabel} (${item.packageName}, UID: ${item.uid})")
            sb.appendLine("  Protocols: ${item.protocols.joinToString()}")
            sb.appendLine("  Category: ${item.destinationCategory}")
            sb.appendLine("  Outbound: ${item.outboundUsed} | Rule: ${item.ruleHit}")
            sb.appendLine("  Result: ${item.result} | Packets: ${item.packetCount}")
            sb.appendLine("--------------------------------------------------")
        }
        return sb.toString()
    }

    val profiles: StateFlow<List<ProxyProfile>> = profileRepository.allProfiles.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _realLogs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.logs,
        _realLogs
    ) { isDemo, demoLogs, realLogs ->
        if (isDemo) demoLogs else realLogs
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @Volatile
    private var currentPowerProfile = PowerProfile.BALANCED

    @Volatile
    private var currentShowSpeed = true

    private val _batteryReport = MutableStateFlow(createInitialReport())
    val batteryReport: StateFlow<BatteryReport> = _batteryReport.asStateFlow()

    private var reportTickerJob: Job? = null

    init {
        // Collect preferences in background without blocking UI thread
        viewModelScope.launch {
            settingsRepository.powerProfile.collect { id ->
                currentPowerProfile = PowerProfile.fromId(id)
                refreshBatteryReport()
            }
        }
        viewModelScope.launch {
            settingsRepository.showSpeedInNotification.collect { show ->
                currentShowSpeed = show
                refreshBatteryReport()
            }
        }
    }

    private fun createInitialReport(): BatteryReport {
        val cpuMs = Process.getElapsedCpuTime()
        return BatteryReport(
            elapsedCpuTimeMs = cpuMs,
            formattedCpuTime = formatDuration(cpuMs),
            liveThreadCount = Thread.activeCount(),
            powerProfile = PowerProfile.BALANCED,
            showSpeedInNotification = true,
            appUptimeMs = 1000L,
            formattedUptime = "1s",
            isInteractive = true,
            diagnostics = listOf("Ready")
        )
    }

    fun startReportTicker() {
        if (reportTickerJob != null) return
        reportTickerJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                _batteryReport.value = buildReport()
                if (!demoModeManager.isDemoMode.value) {
                    val rawLogs = try {
                        proxyCore.getRecentLogs(MAX_BOUNDED_LOGS)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val trimmed = if (clearedLogCountOffset > 0 && rawLogs.size > clearedLogCountOffset) {
                        rawLogs.drop(clearedLogCountOffset)
                    } else if (clearedLogCountOffset > 0) {
                        emptyList()
                    } else {
                        rawLogs
                    }
                    _realLogs.value = trimmed.takeLast(MAX_BOUNDED_LOGS)
                    if (vpnRepository.connectionState.value is ConnectionState.Connected) {
                        val snap = connectionsRepository.fetchConnections()
                        _activeConnections.value = snap?.connections ?: emptyList()
                    } else if (_activeConnections.value.isNotEmpty()) {
                        _activeConnections.value = emptyList()
                    }
                }
                delay(2000L) // Refresh every 2s only while tools screen is actually open
            }
        }
    }

    fun stopReportTicker() {
        reportTickerJob?.cancel()
        reportTickerJob = null
    }

    fun refreshBatteryReport() {
        viewModelScope.launch(Dispatchers.Default) {
            _batteryReport.value = buildReport()
        }
    }

    fun setPowerProfile(profile: PowerProfile) {
        viewModelScope.launch {
            settingsRepository.setPowerProfile(profile.id)
            currentPowerProfile = profile
            refreshBatteryReport()
        }
    }

    fun setShowSpeedInNotification(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setShowSpeedInNotification(enabled)
            currentShowSpeed = enabled
            refreshBatteryReport()
        }
    }

    private fun buildReport(): BatteryReport {
        val cpuMs = Process.getElapsedCpuTime()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val interactive = powerManager?.isInteractive ?: true
        val threads = Thread.activeCount()

        val startElapsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Process.getStartElapsedRealtime()
        } else {
            SystemClock.elapsedRealtime()
        }
        val uptimeMs = (SystemClock.elapsedRealtime() - startElapsed).coerceAtLeast(1000L)

        val profile = currentPowerProfile
        val showSpeed = currentShowSpeed

        val diag = listOf(
            "Screen state: ${if (interactive) "Interactive (ON)" else "Sleep (OFF)"}",
            "Core log level: ${profile.coreLogLevel}",
            "Speed sampling: ${profile.interactiveIntervalMs / 1000}s on / ${if (profile.backgroundIntervalMs > 0) "${profile.backgroundIntervalMs / 1000}s off" else "frozen off"}",
            "Notification updates: ${if (showSpeed) "Throttled (zero in sleep)" else "Disabled (static only)"}",
            "TCP Fast Open: Mobile-safe (standard TCP)",
            "Zero wakelocks • JNI events throttled"
        )

        return BatteryReport(
            elapsedCpuTimeMs = cpuMs,
            formattedCpuTime = formatDuration(cpuMs),
            liveThreadCount = threads,
            powerProfile = profile,
            showSpeedInNotification = showSpeed,
            appUptimeMs = uptimeMs,
            formattedUptime = formatDuration(uptimeMs),
            isInteractive = interactive,
            diagnostics = diag
        )
    }

    private fun formatDuration(millis: Long): String {
        val totalSec = millis / 1000
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%dh %dm", hours, minutes)
        } else if (minutes > 0) {
            String.format(java.util.Locale.US, "%dm %ds", minutes, seconds)
        } else {
            String.format(java.util.Locale.US, "%ds", seconds)
        }
    }

    fun clearLogs() {
        clearedLogCountOffset = try {
            proxyCore.getRecentLogs(MAX_BOUNDED_LOGS).size
        } catch (_: Exception) {
            0
        }
        _realLogs.value = emptyList()
    }

    fun batchPingAll() {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.simulatePingInDemo()
            return
        }
        if (_isBatchPinging.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBatchPinging.value = true
            try {
                val list = profiles.value
                if (list.isEmpty()) return@launch
                val method = when (settingsRepository.pingMode.first().uppercase()) {
                    "HTTP" -> ProbeMethod.HTTP_GET
                    "TLS" -> ProbeMethod.TLS_HANDSHAKE
                    else -> ProbeMethod.TCP_HANDSHAKE
                }
                latencyTester.testBatch(list, method, forceRefresh = true)
                val finalPings = latencyTester.progress.value.currentServerStates.mapValues { (_, state) ->
                    if (state is ServerTestState.Ok) state.latencyMs else -1L
                }
                if (finalPings.isNotEmpty()) {
                    profileRepository.updatePingsBatch(finalPings)
                }
            } finally {
                _isBatchPinging.value = false
            }
        }
    }
}
