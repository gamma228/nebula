package app.nebula.vpn.desktop.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.clash.ActiveConnection
import app.nebula.vpn.core.clash.ClashApiClient
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.parser.ClashYamlParser
import app.nebula.vpn.core.parser.LinkParser
import app.nebula.vpn.core.parser.SingBoxJsonParser
import app.nebula.vpn.core.parser.SubscriptionDecoder
import app.nebula.vpn.core.parser.SubscriptionFetcher
import app.nebula.vpn.core.proxy.DefaultLatencyProbe
import app.nebula.vpn.core.proxy.DefaultLatencyTester
import app.nebula.vpn.core.proxy.ProbeMethod
import app.nebula.vpn.core.proxy.ProfileValidationResult
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import app.nebula.vpn.core.proxy.ServerTestState
import app.nebula.vpn.core.storage.BackupManager
import app.nebula.vpn.core.storage.DesktopStorageRepository
import app.nebula.vpn.core.storage.DesktopSubscription
import app.nebula.vpn.core.storage.NebulaBackupPayload
import app.nebula.vpn.core.windows.WindowsCoreController
import app.nebula.vpn.core.windows.WindowsSystemIntegration
import app.nebula.vpn.desktop.i18n.AppLanguage
import app.nebula.vpn.desktop.theme.DesktopThemePreset
import app.nebula.vpn.desktop.theme.NebulaThemePack
import app.nebula.vpn.desktop.ui.components.SpeedSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import java.io.File
import java.security.SecureRandom
import java.util.UUID

enum class NavScreen {
    HOME,
    SERVERS,
    ROUTING,
    TOOLS,
    SETTINGS
}

data class AppPreset(
    val titleKey: String,
    val exeNames: List<String>,
    val action: RuleAction,
    val iconDescription: String
)

data class ExitIpSnapshot(
    val ip: String,
    val country: String = "",
    val countryCode: String = "",
    val city: String = "",
    val isp: String = "",
    val http204Ms: Long? = null,
    val viaTunnel: Boolean = false,
    val error: String? = null
)

class DesktopAppState(
    val workingDir: File = WindowsCoreController.resolveDefaultWorkingDir()
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val storage = DesktopStorageRepository(workingDir)
    val controller = WindowsCoreController(workingDir = workingDir)
    val integration = WindowsSystemIntegration()

    private var clashApiSecret: String = generateSecret()

    var currentScreen by mutableStateOf(NavScreen.HOME)
    var settingsTabIndex by mutableStateOf(0)
    var currentLanguage by mutableStateOf(AppLanguage.RU)
    var currentThemeMode by mutableStateOf(ThemeMode.DARK)
    var currentThemePreset by mutableStateOf(DesktopThemePreset.EMERALD_CYBER)
    var surfaceStyle by mutableStateOf(SurfaceStyle.GLASS)
    var isAlwaysOnTop by mutableStateOf(false)
    var isMiniMode by mutableStateOf(false)
    var globalHotkeysEnabled by mutableStateOf(true)
    var autoConnectOnLaunch by mutableStateOf(false)
    var autoUpdateSubscriptionHours by mutableStateOf(24)
    var lanSharingEnabled by mutableStateOf(false)
    var lanSharingPort by mutableStateOf(2081)
    var lanSharingPassword by mutableStateOf("")
    var connectedSinceEpochMs by mutableStateOf<Long?>(null)
    var exitIpInfo by mutableStateOf<ExitIpSnapshot?>(null)
    var isCheckingExitIp by mutableStateOf(false)
    private var autoConnectTriggered = false
    var customAccentHex by mutableStateOf("#00D084")
    var backgroundImagePath by mutableStateOf<String?>(null)
    var backgroundDimAlpha by mutableStateOf(0.45f)
    var wallpaperBitmap by mutableStateOf<ImageBitmap?>(null)

    var connectionMode by mutableStateOf("SYSTEM_PROXY") // "SYSTEM_PROXY" or "TUN"
    var autoSelectMode by mutableStateOf(AutoSelectMode.SINGLE)
    var probeMethod by mutableStateOf(ProbeMethod.TCP_HANDSHAKE)
    var killSwitchEnabled by mutableStateOf(false)
    var tunMtu by mutableStateOf(1400)
    var mixedInboundPort by mutableStateOf(2080)
    var clashApiPort by mutableStateOf(9090)
    var remoteDnsUrl by mutableStateOf("https://1.1.1.1/dns-query")
    var autostartEnabled by mutableStateOf(false)
    var autostartMinimized by mutableStateOf(false)
    var closeToTray by mutableStateOf(true)

    // Anti-DPI & Network Controls
    var blockQuic by mutableStateOf(true)
    var fragmentEnabled by mutableStateOf(true)
    var sniSpoofPreset by mutableStateOf("rutube.ru")
    var fakeDnsEnabled by mutableStateOf(true)
    var disableIpv6 by mutableStateOf(true)

    var lastError by mutableStateOf<String?>(null)
    var isRefreshingSubscriptions by mutableStateOf(false)
    val refreshingSubscriptionIds = mutableStateListOf<String>()
    var pingingSubscriptionId by mutableStateOf<String?>(null)
    var logsRevision by mutableStateOf(0)

    private val _profiles = MutableStateFlow<List<ProxyProfile>>(emptyList())
    val profiles = _profiles.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<DesktopSubscription>>(emptyList())
    val subscriptions = _subscriptions.asStateFlow()

    private val _selectedProfile = MutableStateFlow<ProxyProfile?>(null)
    val selectedProfile = _selectedProfile.asStateFlow()

    private val _rules = MutableStateFlow<List<RoutingRule>>(emptyList())
    val rules = _rules.asStateFlow()

    val connectionState = controller.connectionState
    val trafficStats = controller.trafficStats

    val speedHistory = mutableStateListOf<SpeedSample>()
    val activeConnections = mutableStateListOf<ActiveConnection>()
    var isPollingConnections by mutableStateOf(false)
    var isPingTestingAll by mutableStateOf(false)

    val appPresets = listOf(
        AppPreset("preset_telegram", listOf("telegram.exe"), RuleAction.PROXY, "Telegram Messenger"),
        AppPreset("preset_discord", listOf("discord.exe", "update.exe"), RuleAction.PROXY, "Discord Voice & Chat"),
        AppPreset("preset_browser", listOf("chrome.exe", "msedge.exe", "firefox.exe", "brave.exe"), RuleAction.PROXY, "Web Browsers"),
        AppPreset("preset_steam", listOf("steam.exe", "steamwebhelper.exe"), RuleAction.PROXY, "Steam Gaming"),
        AppPreset("preset_spotify", listOf("spotify.exe"), RuleAction.PROXY, "Spotify Music"),
        AppPreset("preset_torrent_bypass", listOf("qbittorrent.exe", "utorrent.exe"), RuleAction.DIRECT, "Torrent Clients (Direct)")
    )

    init {
        loadData()
        startTrafficSampler()
        startConnectionsPoller()
        startConnectionTimestampTracker()
        startSubscriptionAutoSync()
    }

    private fun generateSecret(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun loadData() {
        scope.launch {
            val settings = storage.getSettings()
            currentLanguage = AppLanguage.entries.firstOrNull { it.code.equals(settings.languageCode, true) } ?: AppLanguage.RU
            currentThemeMode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.DARK)
            surfaceStyle = runCatching { SurfaceStyle.valueOf(settings.surfaceStyle) }.getOrDefault(SurfaceStyle.GLASS)
            currentThemePreset = DesktopThemePreset.fromId(settings.activeThemeId)
            customAccentHex = settings.customAccentHex
            backgroundImagePath = settings.backgroundImagePath
            backgroundDimAlpha = settings.backgroundDimAlpha
            wallpaperBitmap = loadWallpaper(settings.backgroundImagePath)
            isAlwaysOnTop = settings.alwaysOnTop
            globalHotkeysEnabled = settings.globalHotkeysEnabled
            autoConnectOnLaunch = settings.autoConnectOnLaunch
            autoUpdateSubscriptionHours = settings.autoUpdateSubscriptionHours
            lanSharingEnabled = settings.lanSharingEnabled
            lanSharingPort = settings.lanSharingPort.coerceIn(1024, 65535)
            lanSharingPassword = settings.lanSharingPassword
            connectionMode = settings.mode
            autoSelectMode = runCatching { AutoSelectMode.valueOf(settings.autoSelectMode) }.getOrDefault(AutoSelectMode.SINGLE)
            probeMethod = runCatching { ProbeMethod.valueOf(settings.probeMethod) }.getOrDefault(ProbeMethod.TCP_HANDSHAKE)
            autostartMinimized = settings.startMinimized
            closeToTray = settings.closeToTray
            killSwitchEnabled = settings.killSwitchEnabled
            blockQuic = settings.blockQuic
            fragmentEnabled = settings.fragmentEnabled
            sniSpoofPreset = settings.sniSpoofPreset
            remoteDnsUrl = settings.remoteDnsUrl
            fakeDnsEnabled = settings.fakeDnsEnabled
            disableIpv6 = settings.disableIpv6
            tunMtu = settings.tunMtu.coerceIn(1280, 9000)
            mixedInboundPort = settings.mixedInboundPort.coerceIn(1024, 65535)
            clashApiPort = settings.clashApiPort.coerceIn(1024, 65535)

            val loadedProfiles = storage.getAllProfiles()
            _profiles.value = loadedProfiles
            _subscriptions.value = storage.getAllSubscriptions()

            val selectedId = storage.getSelectedProfileId()
            _selectedProfile.value = loadedProfiles.firstOrNull { it.id == selectedId }
                ?: loadedProfiles.firstOrNull { !it.isStub }
                ?: loadedProfiles.firstOrNull()

            _rules.value = storage.getAllRules()
            autostartEnabled = integration.isAutoStartEnabled()

            if (autoConnectOnLaunch && !autoConnectTriggered && _selectedProfile.value != null && !connectionState.value.isConnected) {
                autoConnectTriggered = true
                connect()
            }
        }
    }

    private fun startConnectionTimestampTracker() {
        scope.launch {
            connectionState.collect { st ->
                if (st.isConnected) {
                    if (connectedSinceEpochMs == null) {
                        connectedSinceEpochMs = System.currentTimeMillis()
                    }
                } else {
                    connectedSinceEpochMs = null
                }
            }
        }
    }

    private fun startSubscriptionAutoSync() {
        scope.launch {
            while (isActive) {
                delay(15 * 60 * 1000L) // Check every 15 minutes
                val hours = autoUpdateSubscriptionHours
                if (hours > 0 && _subscriptions.value.isNotEmpty() && !isRefreshingSubscriptions) {
                    val thresholdMs = hours * 3600_000L
                    val now = System.currentTimeMillis()
                    val needsSync = _subscriptions.value.any { (now - it.lastUpdatedEpochMs) >= thresholdMs }
                    if (needsSync) {
                        refreshAllSubscriptions()
                    }
                }
            }
        }
    }

    fun detectLocalLanIp(): String {
        return try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is java.net.Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    fun selectFastestProfile() {
        val fastest = _profiles.value
            .filter { !it.isStub && (it.lastPingMs ?: -1L) > 0L }
            .minByOrNull { it.lastPingMs ?: Long.MAX_VALUE }
        if (fastest != null) {
            selectProfile(fastest)
        } else if (_profiles.value.isNotEmpty()) {
            testAllPings()
        }
    }

    fun checkExitIpAndLeaks() {
        if (isCheckingExitIp) return
        isCheckingExitIp = true
        scope.launch {
            try {
                val viaTunnel = connectionState.value.isConnected
                val proxy = if (viaTunnel) {
                    java.net.Proxy(
                        java.net.Proxy.Type.HTTP,
                        java.net.InetSocketAddress("127.0.0.1", mixedInboundPort)
                    )
                } else {
                    java.net.Proxy.NO_PROXY
                }

                // 1. Measure Cloudflare HTTP 204 latency
                var cfMs: Long? = null
                try {
                    val startNs = System.nanoTime()
                    val c = java.net.URL("http://cp.cloudflare.com/generate_204").openConnection(proxy) as java.net.HttpURLConnection
                    c.connectTimeout = 5000
                    c.readTimeout = 5000
                    if (c.responseCode == 204) {
                        cfMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    }
                    c.disconnect()
                } catch (_: Exception) {}

                // 2. Query Exit IP & Geo metadata
                var snapshot: ExitIpSnapshot? = null
                try {
                    val c = java.net.URL("http://ip-api.com/json/?fields=status,country,countryCode,city,isp,query")
                        .openConnection(proxy) as java.net.HttpURLConnection
                    c.connectTimeout = 6000
                    c.readTimeout = 6000
                    c.setRequestProperty("User-Agent", "Nebula/2.0.0")
                    if (c.responseCode == 200) {
                        val body = c.inputStream.bufferedReader().use { it.readText() }
                        fun extract(field: String): String {
                            val m = Regex("\"$field\"\\s*:\\s*\"([^\"]*)\"").find(body)
                            return m?.groupValues?.get(1) ?: ""
                        }
                        val ip = extract("query")
                        if (ip.isNotBlank()) {
                            snapshot = ExitIpSnapshot(
                                ip = ip,
                                country = extract("country"),
                                countryCode = extract("countryCode"),
                                city = extract("city"),
                                isp = extract("isp"),
                                http204Ms = cfMs,
                                viaTunnel = viaTunnel
                            )
                        }
                    }
                    c.disconnect()
                } catch (_: Exception) {}

                if (snapshot == null) {
                    try {
                        val c = java.net.URL("https://api.ipify.org").openConnection(proxy) as java.net.HttpURLConnection
                        c.connectTimeout = 5000
                        c.readTimeout = 5000
                        if (c.responseCode == 200) {
                            val ip = c.inputStream.bufferedReader().use { it.readText().trim() }
                            if (ip.isNotBlank()) {
                                snapshot = ExitIpSnapshot(ip = ip, http204Ms = cfMs, viaTunnel = viaTunnel)
                            }
                        }
                        c.disconnect()
                    } catch (_: Exception) {}
                }

                exitIpInfo = snapshot ?: ExitIpSnapshot(
                    ip = "—",
                    http204Ms = cfMs,
                    viaTunnel = viaTunnel,
                    error = "Failed to query exit IP"
                )
            } finally {
                isCheckingExitIp = false
            }
        }
    }

    private fun startTrafficSampler() {
        scope.launch {
            trafficStats.collect { stat ->
                speedHistory.add(
                    SpeedSample(
                        downBps = stat.downloadSpeedBps,
                        upBps = stat.uploadSpeedBps
                    )
                )
                if (speedHistory.size > 35) {
                    speedHistory.removeAt(0)
                }
            }
        }
    }

    private fun startConnectionsPoller() {
        scope.launch {
            while (isActive) {
                if (connectionState.value.isConnected && currentScreen == NavScreen.TOOLS) {
                    isPollingConnections = true
                    try {
                        val snapshot = ClashApiClient.fetchConnections(port = clashApiPort, secret = clashApiSecret)
                        if (snapshot != null) {
                            activeConnections.clear()
                            activeConnections.addAll(snapshot.connections)
                        }
                    } catch (_: Exception) {}
                } else {
                    isPollingConnections = false
                }
                delay(2000)
            }
        }
    }

    fun refreshConnections() {
        scope.launch {
            val snapshot = ClashApiClient.fetchConnections(port = clashApiPort, secret = clashApiSecret)
            if (snapshot != null) {
                activeConnections.clear()
                activeConnections.addAll(snapshot.connections)
            }
        }
    }

    fun closeConnection(id: String) {
        scope.launch {
            ClashApiClient.closeConnection(id, port = clashApiPort, secret = clashApiSecret)
            refreshConnections()
        }
    }

    fun closeAllConnections() {
        scope.launch {
            ClashApiClient.closeAllConnections(port = clashApiPort, secret = clashApiSecret)
            activeConnections.clear()
        }
    }

    fun selectProfile(profile: ProxyProfile) {
        _selectedProfile.value = profile
        lastError = null
        scope.launch {
            storage.setSelectedProfileId(profile.id)
            if (connectionState.value.isConnected) {
                connect()
            }
        }
    }

    fun updateProfile(updated: ProxyProfile) {
        scope.launch {
            storage.saveProfile(updated)
            val refreshed = storage.getAllProfiles()
            _profiles.value = refreshed
            if (_selectedProfile.value?.id == updated.id) {
                _selectedProfile.value = updated
                if (connectionState.value.isConnected) {
                    connect()
                }
            }
        }
    }

    fun toggleConnect() {
        if (connectionState.value.isConnected || connectionState.value is ConnectionState.Connecting) {
            disconnect()
        } else {
            connect()
        }
    }

    fun connect() {
        val profile = _selectedProfile.value
        when (val validation = ProxyProfileValidator.validate(profile, allowDemo = false)) {
            is ProfileValidationResult.Invalid -> {
                lastError = validation.reason
                return
            }
            ProfileValidationResult.Valid -> lastError = null
        }
        val validated = profile!!
        scope.launch {
            clashApiSecret = generateSecret()
            controller.clashApiSecret = clashApiSecret

            val isTun = connectionMode == "TUN"
            val configJson = SingBoxConfigBuilder.build(
                SingBoxConfigBuilder.BuildConfig(
                    activeProfile = validated,
                    allProfiles = _profiles.value,
                    autoSelectMode = autoSelectMode,
                    customRules = _rules.value.filter { it.isEnabled },
                    remoteDnsUrl = remoteDnsUrl.trim().ifBlank { "https://1.1.1.1/dns-query" },
                    fakeDnsEnabled = fakeDnsEnabled,
                    killSwitchEnabled = killSwitchEnabled && isTun,
                    mtu = tunMtu.coerceIn(1280, 9000),
                    localPortMixedInbound = mixedInboundPort.coerceIn(1024, 65535),
                    ipv6Enabled = !disableIpv6,
                    ipv6Mode = if (disableIpv6) "OFF" else "ON",
                    blockQuic = blockQuic,
                    tlsFragmentEnabled = fragmentEnabled,
                    lanSharingEnabled = lanSharingEnabled,
                    lanSharingPort = lanSharingPort.coerceIn(1024, 65535),
                    lanSharingPassword = if (lanSharingEnabled) {
                        lanSharingPassword.ifBlank { generateSecret().take(12).also { lanSharingPassword = it } }
                    } else "",
                    isTunEnabled = isTun,
                    clashApiPort = clashApiPort.coerceIn(1024, 65535),
                    clashApiSecret = clashApiSecret,
                    autoDetectInterface = isTun
                )
            )

            val res = controller.start(validated, configJson)
            if (res.isFailure) {
                lastError = res.exceptionOrNull()?.message ?: "Failed to start sing-box"
            }
        }
    }

    fun disconnect() {
        scope.launch {
            controller.stop()
            activeConnections.clear()
        }
    }

    fun setWallpaper(path: String?) {
        backgroundImagePath = path
        wallpaperBitmap = loadWallpaper(path)
        scope.launch {
            storage.updateSettings { it.copy(backgroundImagePath = path) }
        }
    }

    fun setWallpaperDim(alpha: Float) {
        backgroundDimAlpha = alpha.coerceIn(0.05f, 0.90f)
        scope.launch {
            storage.updateSettings { it.copy(backgroundDimAlpha = backgroundDimAlpha) }
        }
    }

    fun setThemePreset(preset: DesktopThemePreset) {
        currentThemePreset = preset
        scope.launch {
            storage.updateSettings { it.copy(activeThemeId = preset.id) }
        }
    }

    fun setCustomAccent(hex: String) {
        customAccentHex = hex
        currentThemePreset = DesktopThemePreset.CUSTOM
        scope.launch {
            storage.updateSettings {
                it.copy(activeThemeId = DesktopThemePreset.CUSTOM.id, customAccentHex = hex)
            }
        }
    }

    fun applyThemePack(pack: NebulaThemePack) {
        currentThemeMode = runCatching { ThemeMode.valueOf(pack.mode) }.getOrDefault(ThemeMode.DARK)
        surfaceStyle = runCatching { SurfaceStyle.valueOf(pack.surfaceStyle) }.getOrDefault(SurfaceStyle.GLASS)
        val matchedPreset = DesktopThemePreset.entries.firstOrNull { it.id.equals(pack.id, ignoreCase = true) }
        if (matchedPreset != null) {
            currentThemePreset = matchedPreset
            customAccentHex = pack.seedHex
        } else {
            currentThemePreset = DesktopThemePreset.CUSTOM
            customAccentHex = pack.seedHex
        }
        backgroundDimAlpha = pack.backgroundDimAlpha.coerceIn(0.05f, 0.90f)
        persistSettings(reloadTunnel = false)
    }

    fun addAppPreset(preset: AppPreset) {
        scope.launch {
            val existing = _rules.value
            var addedAny = false
            preset.exeNames.forEach { exe ->
                if (existing.none { it.type == RuleType.PROCESS_NAME && it.value.equals(exe, ignoreCase = true) }) {
                    storage.saveRule(
                        RoutingRule(
                            id = UUID.randomUUID().toString(),
                            type = RuleType.PROCESS_NAME,
                            value = exe,
                            action = preset.action
                        )
                    )
                    addedAny = true
                }
            }
            if (addedAny) {
                _rules.value = storage.getAllRules()
                if (connectionState.value.isConnected) connect()
            }
        }
    }

    fun addRuleSetRule(tag: String, action: RuleAction) {
        scope.launch {
            if (_rules.value.none { it.type == RuleType.RULE_SET && it.value.equals(tag, ignoreCase = true) }) {
                storage.saveRule(
                    RoutingRule(
                        id = UUID.randomUUID().toString(),
                        type = RuleType.RULE_SET,
                        value = tag,
                        action = action
                    )
                )
                _rules.value = storage.getAllRules()
                if (connectionState.value.isConnected) connect()
            }
        }
    }

    fun toggleRuleEnabled(ruleId: String) {
        scope.launch {
            val rule = _rules.value.firstOrNull { it.id == ruleId } ?: return@launch
            storage.saveRule(rule.copy(isEnabled = !rule.isEnabled))
            _rules.value = storage.getAllRules()
            if (connectionState.value.isConnected) connect()
        }
    }

    private fun extractFragmentTitle(url: String): String? {
        val hashIdx = url.indexOf('#')
        if (hashIdx < 0 || hashIdx >= url.length - 1) return null
        return runCatching {
            java.net.URLDecoder.decode(url.substring(hashIdx + 1), "UTF-8").trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /**
     * Extracts a clean HTTP(S) subscription URL from plain URLs or wrapper deep links
     * such as happ://add/https://..., v2rayng://install-sub?url=..., clash://install-config?url=..., sub://base64.
     */
    internal fun normalizeSubscriptionUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val lower = trimmed.lowercase()
        if (lower.startsWith("happ://add/")) {
            val inner = trimmed.substring("happ://add/".length).trim()
            val decoded = runCatching { java.net.URLDecoder.decode(inner, "UTF-8") }.getOrDefault(inner)
            if (decoded.startsWith("http://", true) || decoded.startsWith("https://", true)) return decoded
        }
        if (lower.startsWith("sub://")) {
            val encoded = trimmed.substring("sub://".length).substringBefore('#').trim()
            val decoded = runCatching {
                String(java.util.Base64.getUrlDecoder().decode(encoded))
            }.recoverCatching {
                String(java.util.Base64.getDecoder().decode(encoded))
            }.getOrNull()?.trim()
            if (decoded != null && (decoded.startsWith("http://", true) || decoded.startsWith("https://", true))) {
                return decoded
            }
        }
        if (lower.contains("://") && lower.contains("url=")) {
            val query = trimmed.substringAfter('?', "")
            for (pair in query.split('&')) {
                val idx = pair.indexOf('=')
                if (idx > 0 && pair.substring(0, idx).equals("url", ignoreCase = true)) {
                    val value = runCatching {
                        java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                    }.getOrDefault(pair.substring(idx + 1)).trim()
                    if (value.startsWith("http://", true) || value.startsWith("https://", true)) {
                        return value
                    }
                }
            }
        }
        return null
    }

    private suspend fun fetchSubscriptionWithFallback(url: String): Result<SubscriptionFetcher.SubscriptionFetchResult> {
        val primary = SubscriptionFetcher.fetch(url)
        if (primary is Result.Success && primary.data.profiles.isNotEmpty() && !primary.data.hasStubNodesOnly) {
            return primary
        }
        return when (val ladder = SubscriptionFetcher.fetchWithLadder(url)) {
            is Result.Success -> Result.Success(ladder.data.fetchResult)
            is Result.Error -> primary
        }
    }

    fun importLinkOrSubscription(
        input: String,
        customGroupName: String? = null,
        onComplete: (Int, String?) -> Unit
    ) {
        scope.launch {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) {
                onComplete(0, "Input is empty")
                return@launch
            }
            val cleanCustomName = customGroupName?.trim()?.takeIf { it.isNotBlank() }
            val normalizedSubUrl = normalizeSubscriptionUrl(trimmed)

            if (normalizedSubUrl != null) {
                val urlWithoutFragment = normalizedSubUrl.substringBefore('#').trim()
                val fragmentTitle = extractFragmentTitle(normalizedSubUrl)
                when (val fetchResult = fetchSubscriptionWithFallback(urlWithoutFragment)) {
                    is Result.Success -> {
                        val subData = fetchResult.data
                        val newNodes = subData.profiles
                        if (newNodes.isNotEmpty()) {
                            val existingSub = _subscriptions.value.firstOrNull {
                                it.url.equals(urlWithoutFragment, ignoreCase = true) ||
                                    it.url.equals(normalizedSubUrl, ignoreCase = true)
                            }
                            val subId = existingSub?.id ?: UUID.randomUUID().toString()
                            val subName = cleanCustomName
                                ?: existingSub?.name?.takeIf { it.isNotBlank() && !it.equals("Subscription", true) }
                                ?: subData.title.takeIf { it.isNotBlank() }
                                ?: fragmentTitle
                                ?: "Subscription"

                            // Clean up exact legacy ungrouped duplicates (subscriptionId == null) for the same nodes
                            val importedSignatures = newNodes.map { "${it.server}:${it.port}:${it.protocol.name}:${it.name}" }.toSet()
                            val currentProfiles = storage.getAllProfiles()
                            val duplicateManualIds = currentProfiles
                                .filter { it.subscriptionId == null && importedSignatures.contains("${it.server}:${it.port}:${it.protocol.name}:${it.name}") }
                                .map { it.id }
                                .toSet()
                            if (duplicateManualIds.isNotEmpty()) {
                                storage.saveProfiles(currentProfiles.filterNot { duplicateManualIds.contains(it.id) })
                            }

                            storage.replaceProfilesForSubscription(subId, newNodes)
                            storage.saveSubscription(
                                DesktopSubscription(
                                    id = subId,
                                    name = subName,
                                    url = urlWithoutFragment,
                                    uploadBytes = subData.uploadBytes ?: 0L,
                                    downloadBytes = subData.downloadBytes ?: 0L,
                                    totalBytes = subData.totalBytes ?: 0L,
                                    expireEpochSeconds = subData.expireEpochSeconds ?: 0L,
                                    lastUpdatedEpochMs = System.currentTimeMillis(),
                                    nodeCount = newNodes.size
                                )
                            )
                            loadData()
                            onComplete(newNodes.size, null)
                        } else {
                            onComplete(0, "No valid proxy nodes found in subscription")
                        }
                    }
                    is Result.Error -> onComplete(0, fetchResult.exception.message)
                }
            } else {
                // Support multi-line links, Base64 subscriptions, Clash YAML, sing-box JSON, and WireGuard .conf
                val decoded = mutableListOf<ProxyProfile>()
                if (trimmed.startsWith("{")) {
                    (SingBoxJsonParser.parse(trimmed) as? Result.Success)?.data?.profiles?.let { decoded.addAll(it) }
                }
                if (decoded.isEmpty() && (trimmed.contains("proxies:") || trimmed.contains("- name:"))) {
                    (ClashYamlParser.parse(trimmed) as? Result.Success)?.data?.profiles?.let { decoded.addAll(it) }
                }
                if (decoded.isEmpty()) {
                    val subDecoded = (SubscriptionDecoder.decode(trimmed) as? Result.Success)?.data?.profiles.orEmpty()
                    if (subDecoded.isNotEmpty()) {
                        decoded.addAll(subDecoded)
                    } else {
                        when (val single = LinkParser.parse(trimmed)) {
                            is Result.Success -> decoded.add(single.data)
                            is Result.Error -> {
                                onComplete(0, single.exception.message)
                                return@launch
                            }
                        }
                    }
                }
                if (decoded.isNotEmpty()) {
                    if (cleanCustomName != null) {
                        val existingGroup = _subscriptions.value.firstOrNull {
                            it.name.equals(cleanCustomName, ignoreCase = true) && it.url.isBlank()
                        }
                        val groupId = existingGroup?.id ?: UUID.randomUUID().toString()
                        val tagged = decoded.map { it.copy(subscriptionId = groupId) }
                        tagged.forEach { storage.saveProfile(it) }
                        val allInGroup = storage.getAllProfiles().count { it.subscriptionId == groupId }
                        storage.saveSubscription(
                            DesktopSubscription(
                                id = groupId,
                                name = cleanCustomName,
                                url = "",
                                lastUpdatedEpochMs = System.currentTimeMillis(),
                                nodeCount = allInGroup
                            )
                        )
                    } else {
                        decoded.forEach { storage.saveProfile(it) }
                    }
                    loadData()
                    onComplete(decoded.size, null)
                } else {
                    onComplete(0, "No valid proxy profiles recognized")
                }
            }
        }
    }

    fun refreshSubscription(subId: String, onComplete: ((Int, String?) -> Unit)? = null) {
        if (refreshingSubscriptionIds.contains(subId)) return
        val sub = _subscriptions.value.firstOrNull { it.id == subId }
        if (sub == null || sub.url.isBlank()) {
            onComplete?.invoke(0, "Local group has no subscription URL")
            return
        }
        refreshingSubscriptionIds.add(subId)
        scope.launch {
            try {
                val previousSelected = _selectedProfile.value
                when (val fetched = fetchSubscriptionWithFallback(sub.url)) {
                    is Result.Success -> {
                        val d = fetched.data
                        if (d.profiles.isNotEmpty()) {
                            storage.replaceProfilesForSubscription(sub.id, d.profiles)
                            val updatedSub = sub.copy(
                                name = if (sub.name.equals("Subscription", true) && d.title.isNotBlank()) d.title else sub.name,
                                uploadBytes = d.uploadBytes ?: sub.uploadBytes,
                                downloadBytes = d.downloadBytes ?: sub.downloadBytes,
                                totalBytes = d.totalBytes ?: sub.totalBytes,
                                expireEpochSeconds = d.expireEpochSeconds ?: sub.expireEpochSeconds,
                                lastUpdatedEpochMs = System.currentTimeMillis(),
                                nodeCount = d.profiles.size
                            )
                            storage.saveSubscription(updatedSub)

                            // Preserve selected node if user was using a node from this subscription
                            if (previousSelected?.subscriptionId == sub.id) {
                                val allNow = storage.getAllProfiles()
                                val replacement = allNow.firstOrNull {
                                    it.subscriptionId == sub.id &&
                                        (it.name == previousSelected.name || (it.server == previousSelected.server && it.port == previousSelected.port))
                                } ?: allNow.firstOrNull { it.subscriptionId == sub.id && !it.isStub }
                                if (replacement != null) {
                                    storage.setSelectedProfileId(replacement.id)
                                }
                            }
                            loadData()
                            onComplete?.invoke(d.profiles.size, null)
                        } else {
                            onComplete?.invoke(0, "Subscription returned 0 nodes")
                        }
                    }
                    is Result.Error -> {
                        onComplete?.invoke(0, fetched.exception.message ?: "Failed to refresh subscription")
                    }
                }
            } catch (e: Exception) {
                onComplete?.invoke(0, e.message ?: "Refresh error")
            } finally {
                refreshingSubscriptionIds.remove(subId)
            }
        }
    }

    fun renameSubscription(subId: String, newName: String, newUrl: String? = null) {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) return
        scope.launch {
            val sub = _subscriptions.value.firstOrNull { it.id == subId } ?: return@launch
            storage.saveSubscription(
                sub.copy(
                    name = cleanName,
                    url = newUrl?.trim() ?: sub.url
                )
            )
            _subscriptions.value = storage.getAllSubscriptions()
        }
    }

    fun refreshAllSubscriptions(onComplete: ((Int, String?) -> Unit)? = null) {
        if (isRefreshingSubscriptions) return
        val subs = _subscriptions.value.filter { it.url.isNotBlank() }
        if (subs.isEmpty()) {
            onComplete?.invoke(0, null)
            return
        }
        isRefreshingSubscriptions = true
        scope.launch {
            var totalUpdated = 0
            var lastErr: String? = null
            try {
                for (sub in subs) {
                    refreshingSubscriptionIds.add(sub.id)
                    try {
                        when (val fetched = fetchSubscriptionWithFallback(sub.url)) {
                            is Result.Success -> {
                                val d = fetched.data
                                if (d.profiles.isNotEmpty()) {
                                    storage.replaceProfilesForSubscription(sub.id, d.profiles)
                                    storage.saveSubscription(
                                        sub.copy(
                                            name = if (sub.name.equals("Subscription", true) && d.title.isNotBlank()) d.title else sub.name,
                                            uploadBytes = d.uploadBytes ?: sub.uploadBytes,
                                            downloadBytes = d.downloadBytes ?: sub.downloadBytes,
                                            totalBytes = d.totalBytes ?: sub.totalBytes,
                                            expireEpochSeconds = d.expireEpochSeconds ?: sub.expireEpochSeconds,
                                            lastUpdatedEpochMs = System.currentTimeMillis(),
                                            nodeCount = d.profiles.size
                                        )
                                    )
                                    totalUpdated += d.profiles.size
                                }
                            }
                            is Result.Error -> lastErr = fetched.exception.message
                        }
                    } finally {
                        refreshingSubscriptionIds.remove(sub.id)
                    }
                }
                loadData()
                onComplete?.invoke(totalUpdated, lastErr)
            } catch (e: Exception) {
                onComplete?.invoke(totalUpdated, e.message)
            } finally {
                isRefreshingSubscriptions = false
            }
        }
    }

    fun pingSubscriptionProfiles(subId: String) {
        if (isPingTestingAll || pingingSubscriptionId != null) return
        pingingSubscriptionId = subId
        scope.launch {
            try {
                val target = _profiles.value.filter { it.subscriptionId == subId && !it.isStub }
                if (target.isEmpty()) return@launch
                val tester = DefaultLatencyTester(DefaultLatencyProbe())
                val collectJob = launch {
                    tester.progress.collect { batchProgress ->
                        val states = batchProgress.currentServerStates
                        val mapped = _profiles.value.map { profile ->
                            when (val s = states[profile.id]) {
                                is ServerTestState.Ok -> profile.copy(lastPingMs = s.latencyMs)
                                is ServerTestState.Timeout, is ServerTestState.Error -> profile.copy(lastPingMs = -1L)
                                else -> profile
                            }
                        }
                        _profiles.value = mapped
                        _selectedProfile.value?.let { sel ->
                            _selectedProfile.value = mapped.firstOrNull { it.id == sel.id } ?: sel
                        }
                    }
                }
                tester.testBatch(target, method = probeMethod, forceRefresh = true)
                collectJob.cancel()
                storage.saveProfiles(_profiles.value)
            } catch (_: Exception) {
            } finally {
                pingingSubscriptionId = null
            }
        }
    }

    fun deleteSubscription(subId: String) {
        scope.launch {
            storage.deleteSubscription(subId)
            loadData()
        }
    }

    /**
     * Converts all ungrouped/manual profiles into a named subscription group (optionally bound
     * to a subscription URL so it can be refreshed with 1 click).
     */
    fun convertManualProfilesToGroup(
        groupName: String,
        subscriptionUrl: String? = null,
        onComplete: ((Int) -> Unit)? = null
    ) {
        val cleanName = groupName.trim()
        if (cleanName.isBlank()) return
        scope.launch {
            val knownIds = storage.getAllSubscriptions().map { it.id }.toSet()
            val all = storage.getAllProfiles()
            val manual = all.filter { it.subscriptionId == null || !knownIds.contains(it.subscriptionId) }
            if (manual.isEmpty()) {
                onComplete?.invoke(0)
                return@launch
            }
            val normalizedUrl = subscriptionUrl?.trim()?.takeIf { it.isNotBlank() }?.let {
                normalizeSubscriptionUrl(it)?.substringBefore('#')?.trim() ?: it
            } ?: ""
            val groupId = UUID.randomUUID().toString()
            val updated = all.map { prof ->
                if (prof.subscriptionId == null || !knownIds.contains(prof.subscriptionId)) {
                    prof.copy(subscriptionId = groupId)
                } else prof
            }
            storage.saveProfiles(updated)
            storage.saveSubscription(
                DesktopSubscription(
                    id = groupId,
                    name = cleanName,
                    url = normalizedUrl,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    nodeCount = manual.size
                )
            )
            loadData()
            onComplete?.invoke(manual.size)
        }
    }

    fun clearManualProfiles() {
        scope.launch {
            val knownIds = storage.getAllSubscriptions().map { it.id }.toSet()
            val kept = storage.getAllProfiles().filter { it.subscriptionId != null && knownIds.contains(it.subscriptionId) }
            storage.saveProfiles(kept)
            loadData()
        }
    }

    fun deleteProfile(profileId: String) {
        scope.launch {
            storage.deleteProfile(profileId)
            loadData()
        }
    }

    fun addRule(rule: RoutingRule) {
        scope.launch {
            storage.saveRule(rule)
            _rules.value = storage.getAllRules()
            if (connectionState.value.isConnected) connect()
        }
    }

    fun deleteRule(ruleId: String) {
        scope.launch {
            storage.deleteRule(ruleId)
            _rules.value = storage.getAllRules()
            if (connectionState.value.isConnected) connect()
        }
    }

    fun testSinglePing(profile: ProxyProfile) {
        scope.launch {
            val probe = DefaultLatencyProbe()
            val newPing = try {
                probe.probe(profile, method = probeMethod, timeoutMs = 5000L)
            } catch (_: Exception) {
                -1L
            }
            val updated = _profiles.value.map {
                if (it.id == profile.id) it.copy(lastPingMs = newPing) else it
            }
            _profiles.value = updated
            if (_selectedProfile.value?.id == profile.id) {
                _selectedProfile.value = _selectedProfile.value?.copy(lastPingMs = newPing)
            }
            storage.saveProfiles(updated)
        }
    }

    fun testAllPings() {
        if (isPingTestingAll) return
        isPingTestingAll = true
        scope.launch {
            try {
                val current = _profiles.value.filter { !it.isStub }
                val tester = DefaultLatencyTester(DefaultLatencyProbe())
                val collectJob = launch {
                    tester.progress.collect { batchProgress ->
                        val states = batchProgress.currentServerStates
                        val mapped = _profiles.value.map { profile ->
                            when (val s = states[profile.id]) {
                                is ServerTestState.Ok -> profile.copy(lastPingMs = s.latencyMs)
                                is ServerTestState.Timeout, is ServerTestState.Error -> profile.copy(lastPingMs = -1L)
                                else -> profile
                            }
                        }
                        _profiles.value = mapped
                        _selectedProfile.value?.let { sel ->
                            _selectedProfile.value = mapped.firstOrNull { it.id == sel.id } ?: sel
                        }
                    }
                }
                tester.testBatch(current, method = probeMethod, forceRefresh = true)
                collectJob.cancel()
                storage.saveProfiles(_profiles.value)
            } catch (_: Exception) {
            } finally {
                isPingTestingAll = false
            }
        }
    }

    fun sortProfilesByPing() {
        scope.launch {
            val sorted = _profiles.value.sortedWith(
                compareBy<ProxyProfile> {
                    val p = it.lastPingMs
                    if (p == null || p <= 0L) Long.MAX_VALUE else p
                }.thenBy { it.name.lowercase() }
            )
            _profiles.value = sorted
            storage.saveProfiles(sorted)
        }
    }

    fun exportBackup(destinationFile: File, password: String?, onResult: (Boolean, String) -> Unit) {
        scope.launch {
            try {
                val payload = NebulaBackupPayload(
                    profiles = storage.getAllProfiles(),
                    rules = storage.getAllRules(),
                    settings = storage.getSettings()
                )
                val encoded = BackupManager.exportBackup(payload, password?.takeIf { it.isNotBlank() })
                destinationFile.writeText(encoded)
                onResult(true, destinationFile.name)
            } catch (e: Exception) {
                onResult(false, e.message ?: "Export failed")
            }
        }
    }

    fun importBackup(sourceFile: File, password: String?, onResult: (Boolean, String) -> Unit) {
        scope.launch {
            try {
                val raw = sourceFile.readText()
                val payload = BackupManager.importBackup(raw, password?.takeIf { it.isNotBlank() })
                if (payload.profiles.isNotEmpty()) {
                    storage.saveProfiles(payload.profiles)
                }
                if (payload.rules.isNotEmpty()) {
                    payload.rules.forEach { storage.saveRule(it) }
                }
                payload.settings?.let { restored ->
                    storage.updateSettings { restored }
                }
                loadData()
                onResult(true, "${payload.profiles.size} nodes, ${payload.rules.size} rules")
            } catch (e: Exception) {
                onResult(false, e.message ?: "Restore failed")
            }
        }
    }

    fun updateAutostart(enabled: Boolean, minimized: Boolean) {
        autostartEnabled = enabled
        autostartMinimized = minimized
        integration.setAutoStart(enabled, minimized)
        persistSettings(reloadTunnel = false)
    }

    fun persistSettings(reloadTunnel: Boolean = false) {
        scope.launch {
            storage.updateSettings {
                it.copy(
                    languageCode = currentLanguage.code,
                    themeMode = currentThemeMode.name,
                    surfaceStyle = surfaceStyle.name,
                    activeThemeId = currentThemePreset.id,
                    customAccentHex = customAccentHex,
                    backgroundImagePath = backgroundImagePath,
                    backgroundDimAlpha = backgroundDimAlpha,
                    alwaysOnTop = isAlwaysOnTop,
                    globalHotkeysEnabled = globalHotkeysEnabled,
                    autoConnectOnLaunch = autoConnectOnLaunch,
                    autoUpdateSubscriptionHours = autoUpdateSubscriptionHours,
                    lanSharingEnabled = lanSharingEnabled,
                    lanSharingPort = lanSharingPort.coerceIn(1024, 65535),
                    lanSharingPassword = lanSharingPassword,
                    mode = connectionMode,
                    autoSelectMode = autoSelectMode.name,
                    probeMethod = probeMethod.name,
                    startMinimized = autostartMinimized,
                    closeToTray = closeToTray,
                    killSwitchEnabled = killSwitchEnabled,
                    blockQuic = blockQuic,
                    fragmentEnabled = fragmentEnabled,
                    sniSpoofPreset = sniSpoofPreset,
                    remoteDnsUrl = remoteDnsUrl,
                    fakeDnsEnabled = fakeDnsEnabled,
                    disableIpv6 = disableIpv6,
                    tunMtu = tunMtu.coerceIn(1280, 9000),
                    mixedInboundPort = mixedInboundPort.coerceIn(1024, 65535),
                    clashApiPort = clashApiPort.coerceIn(1024, 65535)
                )
            }
            if (reloadTunnel && connectionState.value.isConnected) {
                connect()
            }
        }
    }

    fun dispose() {
        scope.cancel()
    }

    private fun loadWallpaper(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return try {
            val f = File(path)
            if (f.exists()) {
                Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap()
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
