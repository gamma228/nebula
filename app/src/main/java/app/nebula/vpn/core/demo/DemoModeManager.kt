package app.nebula.vpn.core.demo

import app.nebula.vpn.core.diagnostics.AppTrafficSummary
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

enum class DemoScenario {
    POPULATED,
    EMPTY,
    LOADING,
    ERROR
}

enum class DemoConnectionPreset {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    CONNECTED_DEGRADED,
    ERROR
}

data class DemoDoctorCheck(
    val title: String,
    val isPassed: Boolean,
    val details: String,
    val canFix: Boolean = false,
    val fixActionId: String? = null
)

/**
 * Isolated in-memory Demo Data provider available in both debug and release builds
 * via a hidden 7-tap toggle in Settings (About / Version) or `nebula://set?demo=true`.
 *
 * SAFETY INVARIANT:
 * - Uses exclusively RFC 5737 TEST-NET / `.example` hostnames and synthetic UUIDs.
 * - Never writes to Room DB, never modifies real DataStore profile IDs or routing rules,
 *   and never invokes VpnService or sing-box networking APIs.
 */
@Singleton
class DemoModeManager @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _isDemoMode = MutableStateFlow(false)
    val isDemoMode: StateFlow<Boolean> = _isDemoMode.asStateFlow()

    private val _scenario = MutableStateFlow(DemoScenario.POPULATED)
    val scenario: StateFlow<DemoScenario> = _scenario.asStateFlow()

    private val _connectionPreset = MutableStateFlow(DemoConnectionPreset.CONNECTED)
    val connectionPreset: StateFlow<DemoConnectionPreset> = _connectionPreset.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _downloadHistory = MutableStateFlow<List<Long>>(List(30) { 0L })
    val downloadHistory: StateFlow<List<Long>> = _downloadHistory.asStateFlow()

    private val _uploadHistory = MutableStateFlow<List<Long>>(List(30) { 0L })
    val uploadHistory: StateFlow<List<Long>> = _uploadHistory.asStateFlow()

    private val _durationSeconds = MutableStateFlow(0L)
    val durationSeconds: StateFlow<Long> = _durationSeconds.asStateFlow()

    private val _profiles = MutableStateFlow<List<ProxyProfile>>(emptyList())
    val profiles: StateFlow<List<ProxyProfile>> = _profiles.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<SubscriptionEntity>>(emptyList())
    val subscriptions: StateFlow<List<SubscriptionEntity>> = _subscriptions.asStateFlow()

    private val _selectedProfileId = MutableStateFlow<String?>(null)
    val selectedProfileId: StateFlow<String?> = _selectedProfileId.asStateFlow()

    private val _rules = MutableStateFlow<List<RoutingRule>>(emptyList())
    val rules: StateFlow<List<RoutingRule>> = _rules.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _appTrafficSummaries = MutableStateFlow<List<AppTrafficSummary>>(emptyList())
    val appTrafficSummaries: StateFlow<List<AppTrafficSummary>> = _appTrafficSummaries.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private var tickerJob: Job? = null
    private var connectTransitionJob: Job? = null
    private var tickStep = 0

    fun enableDemo(
        scenario: DemoScenario = DemoScenario.POPULATED,
        connection: DemoConnectionPreset = DemoConnectionPreset.CONNECTED
    ) {
        _isDemoMode.value = true
        applyScenario(scenario, connection)
    }

    fun disableDemo() {
        stopTicker()
        connectTransitionJob?.cancel()
        connectTransitionJob = null
        _isDemoMode.value = false
        _profiles.value = emptyList()
        _subscriptions.value = emptyList()
        _rules.value = emptyList()
        _logs.value = emptyList()
        _appTrafficSummaries.value = emptyList()
        _selectedProfileId.value = null
        _connectionState.value = ConnectionState.Disconnected
        _trafficStats.value = TrafficStats()
        _downloadHistory.value = List(30) { 0L }
        _uploadHistory.value = List(30) { 0L }
        _durationSeconds.value = 0L
        _statusBannerMessage.value = null
    }

    fun applyScenario(
        scenario: DemoScenario,
        connection: DemoConnectionPreset = when (scenario) {
            DemoScenario.EMPTY -> DemoConnectionPreset.DISCONNECTED
            DemoScenario.ERROR -> DemoConnectionPreset.ERROR
            DemoScenario.LOADING -> DemoConnectionPreset.CONNECTING
            DemoScenario.POPULATED -> _connectionPreset.value
        }
    ) {
        _scenario.value = scenario
        _connectionPreset.value = connection
        connectTransitionJob?.cancel()

        when (scenario) {
            DemoScenario.EMPTY -> {
                _profiles.value = emptyList()
                _subscriptions.value = emptyList()
                _rules.value = emptyList()
                _logs.value = emptyList()
                _appTrafficSummaries.value = emptyList()
                _selectedProfileId.value = null
                _statusBannerMessage.value = null
            }
            DemoScenario.LOADING -> {
                _profiles.value = buildFakeProfiles()
                _subscriptions.value = buildFakeSubscriptions()
                _rules.value = buildFakeRules()
                _selectedProfileId.value = "demo_de_fra_1"
                _logs.value = listOf(
                    "[14:22:01] [INFO] sing-box: initializing configuration snapshot",
                    "[14:22:01] [DEBUG] sub: fetching catalog metadata (demo mode)..."
                )
                _appTrafficSummaries.value = buildFakeAppTraffic()
                _statusBannerMessage.value = null
            }
            DemoScenario.ERROR -> {
                _profiles.value = buildFakeProfiles()
                _subscriptions.value = buildFakeSubscriptions()
                _rules.value = buildFakeRules()
                _selectedProfileId.value = "demo_de_fra_1"
                _logs.value = listOf(
                    "[14:20:10] [INFO] sing-box: loading profile de-fra-01.demo.example",
                    "[14:20:13] [WARN] dns: primary DoH query timeout after 3000ms",
                    "[14:20:14] [ERROR] tls: handshake aborted (connection reset by peer - demo simulation)",
                    "[14:20:14] [ERROR] connection: dial tcp 203.0.113.10:443: i/o timeout"
                )
                _appTrafficSummaries.value = buildFakeAppTraffic()
                _statusBannerMessage.value = "Demo Error: Simulated handshake timeout on node"
            }
            DemoScenario.POPULATED -> {
                _profiles.value = buildFakeProfiles()
                _subscriptions.value = buildFakeSubscriptions()
                _rules.value = buildFakeRules()
                if (_selectedProfileId.value == null || _profiles.value.none { it.id == _selectedProfileId.value }) {
                    _selectedProfileId.value = _profiles.value.firstOrNull()?.id
                }
                _logs.value = buildFakeLogs()
                _appTrafficSummaries.value = buildFakeAppTraffic()
                _statusBannerMessage.value = null
            }
        }

        applyConnectionPreset(connection)
    }

    fun applyConnectionPreset(preset: DemoConnectionPreset) {
        _connectionPreset.value = preset
        val activeName = _profiles.value.firstOrNull { it.id == _selectedProfileId.value }?.name ?: "Germany · Frankfurt #1"
        val now = System.currentTimeMillis()
        when (preset) {
            DemoConnectionPreset.DISCONNECTED -> {
                stopTicker()
                _connectionState.value = ConnectionState.Disconnected
                _trafficStats.value = TrafficStats()
                _downloadHistory.value = List(30) { 0L }
                _uploadHistory.value = List(30) { 0L }
                _durationSeconds.value = 0L
            }
            DemoConnectionPreset.CONNECTING -> {
                stopTicker()
                _connectionState.value = ConnectionState.Connecting
                _trafficStats.value = TrafficStats()
                _durationSeconds.value = 0L
            }
            DemoConnectionPreset.CONNECTED -> {
                _connectionState.value = ConnectionState.Connected(
                    profileName = activeName,
                    connectedAt = now - 842_000L,
                    isDegraded = false
                )
                seedWaveforms(degraded = false)
                startTicker(degraded = false)
            }
            DemoConnectionPreset.CONNECTED_DEGRADED -> {
                _connectionState.value = ConnectionState.Connected(
                    profileName = activeName,
                    connectedAt = now - 145_000L,
                    isDegraded = true,
                    warning = "UDP blocked by carrier (simulated)"
                )
                seedWaveforms(degraded = true)
                startTicker(degraded = true)
            }
            DemoConnectionPreset.ERROR -> {
                stopTicker()
                _connectionState.value = ConnectionState.Failed("Simulated TLS handshake timeout (Demo)")
                _trafficStats.value = TrafficStats()
                _durationSeconds.value = 0L
            }
        }
    }

    fun toggleConnectionInDemo() {
        val curr = _connectionState.value
        if (curr is ConnectionState.Connected || curr is ConnectionState.Connecting) {
            connectTransitionJob?.cancel()
            applyConnectionPreset(DemoConnectionPreset.DISCONNECTED)
        } else {
            if (_profiles.value.isEmpty()) {
                applyConnectionPreset(DemoConnectionPreset.ERROR)
                return
            }
            applyConnectionPreset(DemoConnectionPreset.CONNECTING)
            connectTransitionJob?.cancel()
            connectTransitionJob = scope.launch {
                delay(900L)
                if (_isDemoMode.value) {
                    applyConnectionPreset(DemoConnectionPreset.CONNECTED)
                }
            }
        }
    }

    fun selectProfileInDemo(profileId: String) {
        val found = _profiles.value.firstOrNull { it.id == profileId } ?: return
        _selectedProfileId.value = profileId
        if (_connectionState.value is ConnectionState.Connected) {
            _connectionState.value = ConnectionState.Connected(
                profileName = found.name,
                connectedAt = System.currentTimeMillis() - 12_000L,
                isDegraded = false
            )
        }
    }

    fun toggleFavoriteInDemo(profileId: String) {
        _profiles.value = _profiles.value.map { p ->
            if (p.id == profileId) p.copy(isFavorite = !p.isFavorite) else p
        }
    }

    fun simulatePingInDemo(profileIds: Set<String>? = null) {
        _profiles.value = _profiles.value.mapIndexed { idx, p ->
            if (profileIds == null || p.id in profileIds) {
                val basePing = when {
                    p.id.contains("fi") -> 22L
                    p.id.contains("de") -> 28L
                    p.id.contains("nl") -> 34L
                    p.id.contains("se") -> 39L
                    p.id.contains("ch") -> 41L
                    p.id.contains("uk") -> 48L
                    p.id.contains("pl") -> 31L
                    p.id.contains("fr") -> 53L
                    p.id.contains("tr") -> 64L
                    p.id.contains("us") -> 112L
                    p.id.contains("ca") -> 129L
                    p.id.contains("sg") -> 165L
                    p.id.contains("jp") -> 188L
                    p.id.contains("kr") -> 340L
                    else -> 45L + (idx * 5L)
                }
                p.copy(lastPingMs = basePing)
            } else p
        }
    }

    fun setUiVisible(visible: Boolean) {
        if (!visible) {
            stopTicker()
        } else if (_isDemoMode.value && _connectionState.value is ConnectionState.Connected) {
            val degraded = (_connectionState.value as? ConnectionState.Connected)?.isDegraded == true
            startTicker(degraded)
        }
    }

    private fun seedWaveforms(degraded: Boolean) {
        val dl = List(30) { idx ->
            if (degraded) ((idx % 3) * 18_000L)
            else 4_200_000L + (sin(idx * 0.42) * 2_400_000.0).toLong().coerceAtLeast(-3_000_000L)
        }
        val ul = List(30) { idx ->
            if (degraded) ((idx % 2) * 4_500L)
            else 820_000L + (sin(idx * 0.55 + 1.0) * 420_000.0).toLong().coerceAtLeast(-500_000L)
        }
        _downloadHistory.value = dl
        _uploadHistory.value = ul
        _trafficStats.value = TrafficStats(
            downloadSpeedBps = dl.last(),
            uploadSpeedBps = ul.last(),
            totalDownloadBytes = 1_840_520_000L,
            totalUploadBytes = 248_910_000L
        )
        _durationSeconds.value = if (degraded) 145L else 842L
    }

    private fun startTicker(degraded: Boolean) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _isDemoMode.value && _connectionState.value is ConnectionState.Connected) {
                tickStep++
                val nextDl = if (degraded) {
                    if (tickStep % 4 == 0) 24_500L else 0L
                } else {
                    (5_600_000L + (sin(tickStep * 0.45) * 3_200_000.0).toLong()).coerceAtLeast(1_100_000L)
                }
                val nextUl = if (degraded) {
                    if (tickStep % 4 == 0) 6_200L else 0L
                } else {
                    (980_000L + (sin(tickStep * 0.65 + 1.2) * 510_000.0).toLong()).coerceAtLeast(180_000L)
                }
                _downloadHistory.value = _downloadHistory.value.drop(1) + nextDl
                _uploadHistory.value = _uploadHistory.value.drop(1) + nextUl
                val prev = _trafficStats.value
                _trafficStats.value = TrafficStats(
                    downloadSpeedBps = nextDl,
                    uploadSpeedBps = nextUl,
                    totalDownloadBytes = prev.totalDownloadBytes + nextDl,
                    totalUploadBytes = prev.totalUploadBytes + nextUl
                )
                _durationSeconds.value = _durationSeconds.value + 1L
                delay(1000L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun buildFakeSubscriptions(): List<SubscriptionEntity> {
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val gb = 1_073_741_824L
        return listOf(
            SubscriptionEntity(
                id = "sub_demo_1",
                url = "https://sub.demo.example/cloud-pro",
                title = "Nebula Cloud Pro (Demo)",
                uploadBytes = (12.1 * gb).toLong(),
                downloadBytes = (56.3 * gb).toLong(),
                totalBytes = 100L * gb,
                expireEpochSeconds = (now + 24L * dayMs) / 1000L,
                updatedAt = now - 3_600_000L
            ),
            SubscriptionEntity(
                id = "sub_demo_2",
                url = "https://sub.demo.example/orion-edge",
                title = "Orion Global Edge (Demo)",
                uploadBytes = (2.8 * gb).toLong(),
                downloadBytes = (11.4 * gb).toLong(),
                totalBytes = 250L * gb,
                expireEpochSeconds = (now + 89L * dayMs) / 1000L,
                updatedAt = now - 7_200_000L
            ),
            SubscriptionEntity(
                id = "sub_demo_3",
                url = "https://sub.demo.example/trial-expired",
                title = "Sandbox Trial · Expired (Demo)",
                uploadBytes = 10L * gb,
                downloadBytes = 40L * gb,
                totalBytes = 50L * gb,
                expireEpochSeconds = (now - 2L * dayMs) / 1000L,
                updatedAt = now - 10L * dayMs
            )
        )
    }

    private fun buildFakeProfiles(): List<ProxyProfile> {
        val g = TransportConfig(type = TransportType.GRPC, serviceName = "nebula-grpc")
        val ws = TransportConfig(type = TransportType.WS, path = "/ws-edge", host = "edge.demo.example")
        val httpUp = TransportConfig(type = TransportType.HTTP_UPGRADE, path = "/xhttp", host = "edge.demo.example")
        val realityTls = TlsConfig(enabled = true, serverName = "www.microsoft.com", realityPublicKey = "DEMO_PUBLIC_KEY_NOT_REAL_00000001", flow = "xtls-rprx-vision")
        val stdTls = TlsConfig(enabled = true, serverName = "edge.demo.example")

        return listOf(
            ProxyProfile(
                id = "demo_de_fra_1",
                name = "DE Frankfurt Core #1",
                protocol = ProtocolType.VLESS,
                server = "de-fra-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000001",
                tls = realityTls,
                subscriptionId = "sub_demo_1",
                isFavorite = true,
                lastPingMs = 28L
            ),
            ProxyProfile(
                id = "demo_nl_ams_2",
                name = "NL Amsterdam Edge #2",
                protocol = ProtocolType.VLESS,
                server = "nl-ams-02.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000002",
                tls = stdTls,
                transport = ws,
                subscriptionId = "sub_demo_1",
                isFavorite = true,
                lastPingMs = 34L
            ),
            ProxyProfile(
                id = "demo_fi_hel_1",
                name = "FI Helsinki FastQUIC",
                protocol = ProtocolType.HYSTERIA2,
                server = "198.51.100.14",
                port = 8443,
                authSecret = "demo-password-unused",
                tls = TlsConfig(enabled = true, serverName = "fi-hel.demo.example"),
                subscriptionId = "sub_demo_1",
                isFavorite = true,
                lastPingMs = 22L
            ),
            ProxyProfile(
                id = "demo_pl_waw_1",
                name = "PL Warsaw Express",
                protocol = ProtocolType.HYSTERIA2,
                server = "pl-waw-01.demo.example",
                port = 8443,
                authSecret = "demo-password-unused",
                tls = stdTls,
                subscriptionId = "sub_demo_1",
                lastPingMs = 31L
            ),
            ProxyProfile(
                id = "demo_uk_lon_1",
                name = "GB London Canary",
                protocol = ProtocolType.VLESS,
                server = "uk-lon-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000005",
                tls = realityTls,
                subscriptionId = "sub_demo_1",
                lastPingMs = 48L
            ),
            ProxyProfile(
                id = "demo_us_nyc_1",
                name = "US New York East",
                protocol = ProtocolType.TROJAN,
                server = "us-nyc-01.demo.example",
                port = 443,
                authSecret = "demo-password-unused",
                tls = stdTls,
                transport = g,
                subscriptionId = "sub_demo_1",
                lastPingMs = 112L
            ),
            ProxyProfile(
                id = "demo_ch_zrh_1",
                name = "CH Zurich Vault",
                protocol = ProtocolType.TUIC,
                server = "203.0.113.19",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000007:demo",
                tls = stdTls,
                subscriptionId = "sub_demo_2",
                lastPingMs = 41L
            ),
            ProxyProfile(
                id = "demo_se_sto_1",
                name = "SE Stockholm Nordic",
                protocol = ProtocolType.TUIC,
                server = "se-sto-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000008",
                tls = stdTls,
                subscriptionId = "sub_demo_2",
                lastPingMs = 39L
            ),
            ProxyProfile(
                id = "demo_fr_par_1",
                name = "FR Paris Core XHTTP",
                protocol = ProtocolType.VLESS,
                server = "fr-par-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000009",
                tls = realityTls,
                transport = httpUp,
                subscriptionId = "sub_demo_2",
                lastPingMs = 53L
            ),
            ProxyProfile(
                id = "demo_tr_ist_1",
                name = "TR Istanbul Bridge",
                protocol = ProtocolType.TROJAN,
                server = "tr-ist-01.demo.example",
                port = 443,
                authSecret = "demo-password-unused",
                tls = stdTls,
                subscriptionId = "sub_demo_2",
                lastPingMs = 64L
            ),
            ProxyProfile(
                id = "demo_ca_yyz_1",
                name = "CA Toronto Relay",
                protocol = ProtocolType.VLESS,
                server = "ca-yyz-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000011",
                tls = realityTls,
                subscriptionId = "sub_demo_2",
                lastPingMs = 129L
            ),
            ProxyProfile(
                id = "demo_sg_sin_1",
                name = "SG Singapore Fiber",
                protocol = ProtocolType.VMESS,
                server = "sg-sin-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000012",
                encryption = "auto",
                tls = stdTls,
                transport = ws,
                subscriptionId = "sub_demo_2",
                lastPingMs = 165L
            ),
            ProxyProfile(
                id = "demo_jp_tyo_1",
                name = "JP Tokyo Shinjuku",
                protocol = ProtocolType.SHADOWSOCKS,
                server = "192.0.2.42",
                port = 8388,
                authSecret = "demo-password-unused",
                encryption = "2022-blake3-aes-128-gcm",
                subscriptionId = "sub_demo_2",
                lastPingMs = 188L
            ),
            ProxyProfile(
                id = "demo_kr_icn_1",
                name = "KR Seoul High-Latency",
                protocol = ProtocolType.VMESS,
                server = "kr-icn-01.demo.example",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000014",
                encryption = "auto",
                tls = stdTls,
                subscriptionId = "sub_demo_2",
                lastPingMs = 340L
            ),
            ProxyProfile(
                id = "demo_de_insecure",
                name = "DE Staging (Insecure Test)",
                protocol = ProtocolType.VLESS,
                server = "203.0.113.88",
                port = 443,
                authSecret = "00000000-0000-4000-8000-000000000015",
                tls = TlsConfig(enabled = true, insecure = true, serverName = ""),
                subscriptionId = "sub_demo_3",
                lastPingMs = 72L
            ),
            ProxyProfile(
                id = "demo_us_unenc",
                name = "US Sandbox Plaintext",
                protocol = ProtocolType.VLESS,
                server = "192.0.2.99",
                port = 80,
                authSecret = "00000000-0000-4000-8000-000000000016",
                tls = TlsConfig(enabled = false),
                subscriptionId = null,
                lastPingMs = -1L
            )
        )
    }

    private fun buildFakeRules(): List<RoutingRule> = listOf(
        RoutingRule(id = "demo_rule_1", type = RuleType.DOMAIN_SUFFIX, value = "ru", action = RuleAction.DIRECT, priority = 0),
        RoutingRule(id = "demo_rule_2", type = RuleType.DOMAIN_SUFFIX, value = "xn--p1ai", action = RuleAction.DIRECT, priority = 1),
        RoutingRule(id = "demo_rule_3", type = RuleType.DOMAIN_KEYWORD, value = "doubleclick", action = RuleAction.BLOCK, priority = 2),
        RoutingRule(id = "demo_rule_4", type = RuleType.DOMAIN_SUFFIX, value = "ads.example", action = RuleAction.BLOCK, priority = 3),
        RoutingRule(id = "demo_rule_5", type = RuleType.IP_CIDR, value = "10.0.0.0/8", action = RuleAction.DIRECT, priority = 4),
        RoutingRule(id = "demo_rule_6", type = RuleType.IP_CIDR, value = "192.168.0.0/16", action = RuleAction.DIRECT, priority = 5),
        RoutingRule(id = "demo_rule_7", type = RuleType.DOMAIN_SUFFIX, value = "youtube.com", action = RuleAction.PROXY, priority = 6),
        RoutingRule(id = "demo_rule_8", type = RuleType.PACKAGE_NAME, value = "com.example.messaging", action = RuleAction.PROXY, priority = 7)
    )

    private fun buildFakeLogs(): List<String> = listOf(
        "[14:18:02] [INFO] sing-box 1.14.4 started (mixed stack, MTU 1500)",
        "[14:18:02] [INFO] interface monitor bound: wlan0 (IPv4-only strategy)",
        "[14:18:03] [INFO] inbound/tun[tun-in]: opened native tun0 descriptor",
        "[14:18:03] [INFO] outbound/vless[proxy]: TLS Reality handshake -> de-fra-01.demo.example:443 (28ms)",
        "[14:18:04] [DEBUG] dns: resolved cdn.example via DoH detour -> 198.51.100.77",
        "[14:18:05] [INFO] router: matched rule domain_suffix(ru) -> direct",
        "[14:18:07] [WARN] router: blocked UDP/443 QUIC flow -> fast HTTP/2 fallback",
        "[14:18:10] [INFO] health probe 204 OK (41ms)"
    )

    private fun buildFakeAppTraffic(): List<AppTrafficSummary> = listOf(
        AppTrafficSummary(
            uid = 10142,
            packageName = "org.mozilla.firefox",
            appLabel = "Firefox Browser",
            protocols = setOf("TCP", "HTTPS"),
            destinationCategory = "Web / CDN",
            outboundUsed = "proxy",
            ruleHit = "final -> proxy",
            result = "proxied",
            packetCount = 412,
            lastSeenMs = System.currentTimeMillis()
        ),
        AppTrafficSummary(
            uid = 10085,
            packageName = "com.google.android.gms",
            appLabel = "Google Play Services",
            protocols = setOf("TCP", "UDP"),
            destinationCategory = "Wearable / Push",
            outboundUsed = "proxy",
            ruleHit = "wearable-exempt",
            result = "proxied",
            packetCount = 86,
            lastSeenMs = System.currentTimeMillis()
        ),
        AppTrafficSummary(
            uid = 10201,
            packageName = "ru.demo.banking",
            appLabel = "Domestic Bank (Demo)",
            protocols = setOf("TCP"),
            destinationCategory = "Domestic",
            outboundUsed = "direct",
            ruleHit = "domain_suffix:ru",
            result = "direct",
            packetCount = 24,
            lastSeenMs = System.currentTimeMillis()
        )
    )
}
