package app.nebula.vpn.desktop

import androidx.compose.ui.ImageComposeScene
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.ThemeMode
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
            "copy_terminal_proxy"
        )
        for (lang in AppLanguage.entries) {
            for (key in keys) {
                val v = DesktopStrings.get(key, lang)
                assertTrue("Missing translation for $key in ${lang.code}", v != key && v.isNotBlank())
            }
        }
    }

    @Test
    fun renderAllRedesignedScreensToScreenshots() {
        val outDir = File("C:/Users/User/.gemini/antigravity/brain/733adc2f-8452-4988-8393-aacf6cc68a82/scratch/desktop_shots")
        outDir.mkdirs()

        val tempWorkDir = File.createTempFile("nebula_desktop_render_", "")
        tempWorkDir.delete()
        tempWorkDir.mkdirs()

        val state = DesktopAppState(workingDir = tempWorkDir)
        runBlocking {
            state.storage.saveProfiles(
                listOf(
                    ProxyProfile(
                        id = "p1",
                        name = "DE Frankfurt Reality",
                        protocol = ProtocolType.VLESS,
                        server = "198.51.100.10",
                        port = 443,
                        authSecret = "00000000-0000-0000-0000-000000000001",
                        lastPingMs = 38
                    ),
                    ProxyProfile(
                        id = "p2",
                        name = "FI Helsinki WireGuard",
                        protocol = ProtocolType.WIREGUARD,
                        server = "198.51.100.20",
                        port = 51820,
                        authSecret = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                        lastPingMs = 52
                    ),
                    ProxyProfile(
                        id = "p3",
                        name = "NL Amsterdam Hysteria2",
                        protocol = ProtocolType.HYSTERIA2,
                        server = "198.51.100.30",
                        port = 8443,
                        authSecret = "sample-secret",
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

        fun capture(filename: String, configure: () -> Unit) {
            configure()
            val scene = ImageComposeScene(width = 1100, height = 720) {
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
                    viaTunnel = true
                )
                state.currentScreen = NavScreen.HOME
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
