package app.nebula.vpn.desktop

import androidx.compose.ui.ImageComposeScene
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.storage.DesktopSubscription
import app.nebula.vpn.desktop.i18n.AppLanguage
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.state.ExitIpSnapshot
import app.nebula.vpn.desktop.state.NavScreen
import app.nebula.vpn.desktop.theme.DesktopThemePreset
import app.nebula.vpn.desktop.theme.PaletteGenerator
import app.nebula.vpn.desktop.theme.buildColorScheme
import app.nebula.vpn.desktop.tray.TrayTextSanitizer
import app.nebula.vpn.desktop.ui.DesktopApp
import app.nebula.vpn.desktop.ui.screens.DoctorItem
import app.nebula.vpn.desktop.ui.screens.buildDoctorReport
import app.nebula.vpn.desktop.ui.components.MiniModeWidget
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopVisualAndContrastAuditTest {

    @Test
    fun testWcagContrastAcrossAllModesAndPresets() {
        val modes = listOf(ThemeMode.DARK, ThemeMode.AMOLED, ThemeMode.LIGHT)
        for (mode in modes) {
            for (preset in DesktopThemePreset.entries) {
                val scheme = buildColorScheme(mode, preset, "#00D084")
                val bgRatio = PaletteGenerator.calculateContrast(scheme.onBackground, scheme.background)
                val surfRatio = PaletteGenerator.calculateContrast(scheme.onSurface, scheme.surface)
                val mutedRatio = PaletteGenerator.calculateContrast(scheme.onSurfaceVariant, scheme.surface)
                val primaryRatio = PaletteGenerator.calculateContrast(scheme.onPrimary, scheme.primary)

                assertTrue("onBackground/background contrast too low ($bgRatio) for $mode/$preset", bgRatio >= 7.0f)
                assertTrue("onSurface/surface contrast too low ($surfRatio) for $mode/$preset", surfRatio >= 7.0f)
                assertTrue("onSurfaceVariant/surface contrast too low ($mutedRatio) for $mode/$preset", mutedRatio >= 4.5f)
                assertTrue("onPrimary/primary contrast too low ($primaryRatio) for $mode/$preset", primaryRatio >= 4.5f)
            }
        }
    }

    @Test
    fun testTrayTextSanitizerConvertsFlagsAndStripsTofuEmojis() {
        assertEquals(
            "[NL] LTE Авто - Нидерланды",
            TrayTextSanitizer.sanitizeForWin32Menu("🚀⚡🇳🇱 LTE Авто - Нидерланды")
        )
        assertEquals(
            "[SE] LTE Авто - Швеция",
            TrayTextSanitizer.sanitizeForWin32Menu("🔥🇸🇪 LTE Авто - Швеция")
        )
        assertEquals(
            "[DE] LTE Авто - Германия #2",
            TrayTextSanitizer.sanitizeForWin32Menu("⚡🇩🇪 LTE Авто - Германия #2")
        )
        assertEquals(
            "Авто | Самый быстрый",
            TrayTextSanitizer.sanitizeForWin32Menu("✨🚀 Авто | Самый быстрый")
        )
        val cleaned = TrayTextSanitizer.sanitizeForWin32Menu("🌐🔥🇳🇱🇩🇪 Test")
        assertFalse("Must contain no UTF-16 surrogates (emoji tofu)", cleaned.any { Character.isSurrogate(it) })
        assertEquals("[NL] [DE] Test", cleaned)
    }

    @Test
    fun testSubscriptionUrlNormalizationAndLegacyGrouping() {
        val tmpDir = File.createTempFile("nebula_sub_test_", "")
        tmpDir.delete()
        tmpDir.mkdirs()
        val state = DesktopAppState(workingDir = tmpDir)
        try {
            assertEquals(
                "https://sub.quattro.example/api/v1",
                state.normalizeSubscriptionUrl("https://sub.quattro.example/api/v1")
            )
            assertEquals(
                "https://sub.quattro.example/api/v1",
                state.normalizeSubscriptionUrl("happ://add/https%3A%2F%2Fsub.quattro.example%2Fapi%2Fv1")
            )
            assertEquals(
                "https://sub.quattro.example/api/v1",
                state.normalizeSubscriptionUrl("v2rayng://install-sub?url=https%3A%2F%2Fsub.quattro.example%2Fapi%2Fv1&name=Quattro")
            )
            assertEquals(
                "https://sub.quattro.example/api/v1",
                state.normalizeSubscriptionUrl("clash://install-config?url=https%3A%2F%2Fsub.quattro.example%2Fapi%2Fv1")
            )

            runBlocking {
                state.storage.saveProfiles(
                    listOf(
                        ProxyProfile(
                            id = "legacy1",
                            name = "NL Node",
                            protocol = ProtocolType.VLESS,
                            server = "198.51.100.1",
                            port = 443,
                            authSecret = "00000000-0000-0000-0000-000000000001",
                            subscriptionId = null
                        )
                    )
                )
                state.loadData()
                kotlinx.coroutines.delay(150)

                var movedCount = 0
                state.convertManualProfilesToGroup("Quattro", "https://sub.quattro.example/api/v1") { movedCount = it }
                kotlinx.coroutines.delay(250)

                assertEquals(1, movedCount)
                val subs = state.storage.getAllSubscriptions()
                assertEquals(1, subs.size)
                assertEquals("Quattro", subs.first().name)
                assertEquals("https://sub.quattro.example/api/v1", subs.first().url)
                val profs = state.storage.getAllProfiles()
                assertEquals(subs.first().id, profs.first().subscriptionId)
            }
        } finally {
            state.dispose()
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testNewDesktopStringsParityAcrossAllFiveLanguages() {
        val keys = listOf(
            "tab_appearance", "tab_tunnel", "tab_system", "tab_backup",
            "surface_style", "open_theme_gallery", "strategy_title",
            "probe_method", "settings_network", "settings_apply_network",
            "settings_windows", "backup_title", "about_title",
            "edit_node", "sort_by_ping", "scan_screen_qr",
            "rule_simulator", "rules_empty", "doctor_empty", "logs_copy_all",
            "tray_mode", "tray_strategy", "tray_mini_mode", "tray_full_mode",
            "tray_copy_proxy", "exit_ip_title", "exit_ip_check", "fastest_node",
            "settings_hotkeys", "settings_autoconnect", "settings_lan_sharing",
            "copy_terminal_proxy", "group_name_optional", "group_manual",
            "group_update", "group_updating", "group_ping", "group_edit_title"
        )
        for (lang in AppLanguage.entries) {
            for (key in keys) {
                val v = DesktopStrings.get(key, lang)
                assertTrue("Missing translation for $key in ${lang.code}", v != key && v.isNotBlank())
            }
        }
    }

    @Test
    fun doctorReportContainsOnlySummaryChecks() {
        val temp = java.nio.file.Files.createTempDirectory("nebula-report-").toFile()
        val state = DesktopAppState(workingDir = temp)
        try {
            val report = buildDoctorReport(state, listOf(
                DoctorItem("Proxy Server Reachability (private.example:443)", "private-endpoint", false),
                DoctorItem("Local Inbound Port (127.0.0.1:8080)", "private-file-path", true)
            ))
            assertTrue("[FAIL] Proxy Server Reachability" in report)
            assertFalse("private" in report || "127.0.0.1" in report || "RECENT LOGS" in report)
        } finally {
            state.dispose()
            temp.deleteRecursively()
        }
    }

    @Test
    fun renderAllRedesignedScreensToScreenshots() {
        val outDir = File("build/reports/nebula-ui")
        outDir.mkdirs()

        val tempWorkDir = File.createTempFile("nebula_desktop_render_", "")
        tempWorkDir.delete()
        tempWorkDir.mkdirs()

        val state = DesktopAppState(workingDir = tempWorkDir)
        runBlocking {
            state.storage.saveSubscription(
                DesktopSubscription(
                    id = "sub-quattro",
                    name = "Quattro VPN",
                    url = "https://sub.quattro.example/api/v1/client/subscribe",
                    uploadBytes = 4L * 1024 * 1024 * 1024,
                    downloadBytes = 18L * 1024 * 1024 * 1024,
                    totalBytes = 100L * 1024 * 1024 * 1024,
                    expireEpochSeconds = 1805000000L,
                    lastUpdatedEpochMs = System.currentTimeMillis(),
                    nodeCount = 2
                )
            )
            state.storage.saveProfiles(
                listOf(
                    ProxyProfile(
                        id = "p1",
                        name = "DE Frankfurt Reality",
                        protocol = ProtocolType.VLESS,
                        server = "198.51.100.10",
                        port = 443,
                        authSecret = "00000000-0000-0000-0000-000000000001",
                        subscriptionId = "sub-quattro",
                        lastPingMs = 38
                    ),
                    ProxyProfile(
                        id = "p2",
                        name = "NL Amsterdam Hysteria2",
                        protocol = ProtocolType.HYSTERIA2,
                        server = "198.51.100.30",
                        port = 8443,
                        authSecret = "sample-secret",
                        subscriptionId = "sub-quattro",
                        lastPingMs = 52
                    ),
                    ProxyProfile(
                        id = "p3",
                        name = "FI Helsinki WireGuard",
                        protocol = ProtocolType.WIREGUARD,
                        server = "198.51.100.20",
                        port = 51820,
                        authSecret = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                        subscriptionId = null,
                        lastPingMs = 145
                    )
                )
            )
            state.storage.setSelectedProfileId("p1")
            listOf(
                RoutingRule(id = "r1", type = RuleType.PROCESS_NAME, value = "telegram.exe", action = RuleAction.PROXY),
                RoutingRule(id = "r2", type = RuleType.RULE_SET, value = "geoip-ru", action = RuleAction.DIRECT),
                RoutingRule(id = "r3", type = RuleType.RULE_SET, value = "geosite-category-ads-all", action = RuleAction.BLOCK)
            ).forEach { state.storage.saveRule(it) }
            state.loadData()
            kotlinx.coroutines.delay(150)
        }

        fun capture(filename: String, width: Int = 1100, height: Int = 720, configure: () -> Unit) {
            configure()
            val scene = ImageComposeScene(width = width, height = height) {
                DesktopApp(state)
            }
            try {
                val img = scene.render(100_000_000L)
                val data = img.encodeToData(EncodedImageFormat.PNG)!!
                File(outDir, filename).writeBytes(data.bytes)
            } finally {
                scene.close()
            }
        }

        try {
            state.currentLanguage = AppLanguage.RU

            capture("01_home_dark.png") {
                state.currentThemeMode = ThemeMode.DARK
                state.currentThemePreset = DesktopThemePreset.EMERALD_CYBER
                state.exitIpInfo = ExitIpSnapshot(
                    ip = "198.51.100.42",
                    country = "Germany",
                    countryCode = "DE",
                    city = "Frankfurt",
                    isp = "Hetzner Online",
                    http204Ms = 41,
                    viaTunnel = false
                )
                state.currentScreen = NavScreen.HOME
            }
            state.connectionMode = "TUN"
            state.killSwitchEnabled = true
            val blockedScene = ImageComposeScene(width = 905, height = 750) {
                app.nebula.vpn.desktop.theme.DesktopTheme(
                    mode = state.currentThemeMode, preset = state.currentThemePreset,
                    customAccentHex = state.customAccentHex, surfaceStyle = state.surfaceStyle, hasWallpaper = false
                ) {
                    androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                        app.nebula.vpn.desktop.ui.screens.HomeScreen(
                            state, app.nebula.vpn.core.model.ConnectionState.Failed("test"),
                            app.nebula.vpn.core.windows.ProtectionState.LOCKED
                        )
                    }
                }
            }
            try {
                val png = blockedScene.render(100_000_000L).encodeToData(EncodedImageFormat.PNG)!!
                File(outDir, "01b_recovery.png").writeBytes(png.bytes)
            } finally {
                blockedScene.close()
                state.connectionMode = "SYSTEM_PROXY"
                state.killSwitchEnabled = false
            }
            capture("02_settings_appearance_oled.png") {
                state.currentThemeMode = ThemeMode.AMOLED
                state.currentThemePreset = DesktopThemePreset.OLED_CRIMSON
                state.settingsTabIndex = 0
                state.currentScreen = NavScreen.SETTINGS
            }
            capture("02b_settings_tunnel_oled.png") {
                state.currentThemeMode = ThemeMode.AMOLED
                state.currentThemePreset = DesktopThemePreset.EMERALD_CYBER
                state.settingsTabIndex = 1
                state.currentScreen = NavScreen.SETTINGS
            }
            capture("02c_settings_system_dark.png") {
                state.currentThemeMode = ThemeMode.DARK
                state.currentThemePreset = DesktopThemePreset.CYBER_VIOLET
                state.settingsTabIndex = 2
                state.currentScreen = NavScreen.SETTINGS
            }
            capture("02d_settings_backup_light.png") {
                state.currentThemeMode = ThemeMode.LIGHT
                state.currentThemePreset = DesktopThemePreset.EMERALD_CYBER
                state.settingsTabIndex = 3
                state.currentScreen = NavScreen.SETTINGS
            }
            capture("03_servers_dark.png") {
                state.currentThemeMode = ThemeMode.DARK
                state.currentThemePreset = DesktopThemePreset.CYBER_VIOLET
                state.currentScreen = NavScreen.SERVERS
            }
            capture("04_routing_oled.png") {
                state.currentThemeMode = ThemeMode.AMOLED
                state.currentThemePreset = DesktopThemePreset.NORDIC_FROST
                state.currentScreen = NavScreen.ROUTING
            }
            capture("05_tools_dark.png") {
                state.currentThemeMode = ThemeMode.DARK
                state.currentThemePreset = DesktopThemePreset.EMERALD_CYBER
                state.currentScreen = NavScreen.TOOLS
            }
            capture("06_home_light.png") {
                state.currentThemeMode = ThemeMode.LIGHT
                state.currentThemePreset = DesktopThemePreset.EMERALD_CYBER
                state.currentScreen = NavScreen.HOME
            }

            capture("08_home_de_small.png", 940, 600) {
                state.currentLanguage = AppLanguage.DE
                state.currentThemeMode = ThemeMode.DARK
                state.currentThemePreset = DesktopThemePreset.NORDIC_FROST
                state.exitIpInfo = null
            }
            capture("09_home_zh.png", 1024, 660) {
                state.currentLanguage = AppLanguage.ZH
                state.currentThemePreset = DesktopThemePreset.CYBER_VIOLET
            }
            state.currentLanguage = AppLanguage.RU

            // Capture compact Mini-Mode HUD widget
            state.currentThemeMode = ThemeMode.AMOLED
            state.currentThemePreset = DesktopThemePreset.EMERALD_CYBER
            val miniScene = ImageComposeScene(width = 340, height = 186) {
                MiniModeWidget(state = state, onExpand = {})
            }
            try {
                val img = miniScene.render(100_000_000L)
                File(outDir, "07_mini_mode_oled.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally {
                miniScene.close()
            }
        } finally {
            state.dispose()
            tempWorkDir.deleteRecursively()
        }

        assertTrue(File(outDir, "01_home_dark.png").length() > 10_000)
        assertTrue(File(outDir, "02_settings_appearance_oled.png").length() > 10_000)
    }
}
