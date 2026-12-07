package app.nebula.vpn

import android.content.Context
import app.nebula.vpn.core.demo.DemoConnectionPreset
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.HomeLayoutPreset
import app.nebula.vpn.core.model.NebulaThemePackage
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.theme.ContrastGuard
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.theme.FontLoader
import app.nebula.vpn.ui.theme.ThemePackageEngine
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class RedesignComprehensiveTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `theme serialization and v1 to v2 migration preserve user choices`() {
        val v1Json = """
            {
              "version": 1,
              "presetId": "sakura_blossom",
              "name": "Custom Sakura",
              "mode": "LIGHT",
              "primaryColorHex": "#BE185D",
              "accentColorHex": "#E11D48",
              "surfaceColorHex": "#FFFFFF",
              "backgroundColorHex": "#FDF2F8",
              "fontScale": 1.35,
              "uiScale": 1.1
            }
        """.trimIndent()

        val decoded = json.decodeFromString<ThemeConfig>(v1Json)
        val migrated = decoded.migrated()
        assertEquals(2, migrated.version)
        assertEquals(DesignDirection.SOFT_MATERIAL, migrated.direction)
        assertEquals(ThemeMode.LIGHT, migrated.mode)
        assertEquals("#BE185D", migrated.primaryColorHex)
        assertEquals(1.35f, migrated.fontScale, 0.001f)

        val reEncoded = json.encodeToString(ThemeConfig.serializer(), migrated)
        val reDecoded = json.decodeFromString<ThemeConfig>(reEncoded)
        assertEquals(migrated, reDecoded)
    }

    @Test
    fun `clamping protects Connect Control Home Settings and boundary ranges`() {
        val adversarial = ThemeConfig(
            uiScale = 99f,
            fontScale = 0.05f,
            fontWeightOffset = 900,
            connectControlScale = 0.01f,
            connectControlGlowIntensity = 9.0f,
            connectAnimationSpeed = 8.0f,
            cornerRadiusDp = 999,
            cardCornerRadiusDp = -50,
            buttonCornerRadiusDp = 500,
            chipCornerRadiusDp = 500,
            cardBorderWidthDp = 12f,
            cardElevationDp = 99,
            glassContainerAlpha = 0.05f,
            glassBlurRadius = 99,
            backgroundBlurRadius = 999,
            backgroundDimAlpha = -5f,
            backgroundOpacity = 5f,
            motionMode = "INVALID",
            motionDurationMultiplier = 0.01f,
            iconScale = 9f,
            letterSpacingMultiplier = 0.1f,
            lineSpacingMultiplier = 9f,
            homeModuleOrder = listOf("TELEMETRY_HEADER"),
            homeModuleVisibility = mapOf("CONNECT_CONTROL" to false, "BANDWIDTH_CHART" to false),
            navigationTabOrder = listOf("ROUTING", "SERVERS"),
            navigationTabVisibility = mapOf("HOME" to false, "SETTINGS" to false, "TOOLS" to false),
            favoriteColors = (1..30).map { "#${it.toString(16).padStart(6, '0')}" }
        )

        val safe = adversarial.clamped()
        assertEquals(1.30f, safe.uiScale, 0.001f)
        assertEquals(0.85f, safe.fontScale, 0.001f)
        assertEquals(200, safe.fontWeightOffset)
        assertEquals(0.70f, safe.connectControlScale, 0.001f)
        assertEquals(2.0f, safe.connectControlGlowIntensity, 0.001f)
        assertEquals(2.0f, safe.connectAnimationSpeed, 0.001f)
        assertEquals(32, safe.cornerRadiusDp)
        assertEquals(0, safe.cardCornerRadiusDp)
        assertEquals(32, safe.buttonCornerRadiusDp)
        assertEquals(32, safe.chipCornerRadiusDp)
        assertEquals(3.0f, safe.cardBorderWidthDp, 0.001f)
        assertEquals(16, safe.cardElevationDp)
        assertEquals(0.10f, safe.glassContainerAlpha, 0.001f)
        assertEquals(25, safe.glassBlurRadius)
        assertEquals(25, safe.backgroundBlurRadius)
        assertEquals(0.0f, safe.backgroundDimAlpha, 0.001f)
        assertEquals(1.0f, safe.backgroundOpacity, 0.001f)
        assertEquals("FULL", safe.motionMode)
        assertEquals(0.5f, safe.motionDurationMultiplier, 0.001f)
        assertEquals(1.25f, safe.iconScale, 0.001f)
        assertEquals(0.70f, safe.letterSpacingMultiplier, 0.001f)
        assertEquals(1.50f, safe.lineSpacingMultiplier, 0.001f)

        assertTrue(safe.homeModuleOrder.contains("CONNECT_CONTROL"))
        assertTrue(safe.isHomeModuleVisible("CONNECT_CONTROL"))
        assertFalse(safe.isHomeModuleVisible("BANDWIDTH_CHART"))
        assertTrue(safe.navigationTabOrder.containsAll(listOf("HOME", "SETTINGS", "SERVERS", "ROUTING")))
        assertTrue(safe.isNavTabVisible("HOME"))
        assertTrue(safe.isNavTabVisible("SETTINGS"))
        assertFalse(safe.isNavTabVisible("TOOLS"))
        assertEquals(16, safe.favoriteColors.size)
    }

    @Test
    fun `home layout presets enforce expected module visibility while preserving Connect Control`() {
        val minimal = ThemeConfig(homeLayoutPreset = HomeLayoutPreset.MINIMAL, homeModuleVisibility = emptyMap())
        assertTrue(minimal.isHomeModuleVisible("CONNECT_CONTROL"))
        assertTrue(minimal.isHomeModuleVisible("SERVER_CARD"))
        assertFalse(minimal.isHomeModuleVisible("BANDWIDTH_CHART"))

        val classic = ThemeConfig(homeLayoutPreset = HomeLayoutPreset.CLASSIC, homeModuleVisibility = emptyMap())
        assertTrue(classic.isHomeModuleVisible("TELEMETRY_HEADER"))
        assertTrue(classic.isHomeModuleVisible("CONNECT_CONTROL"))
        assertTrue(classic.isHomeModuleVisible("BANDWIDTH_CHART"))
        assertTrue(classic.isHomeModuleVisible("SERVER_CARD"))
        assertTrue(classic.isHomeModuleVisible("SUBSCRIPTION_CARD"))
        assertFalse(classic.isHomeModuleVisible("TRAFFIC_QUOTA"))

        val dashboard = ThemeConfig(
            homeLayoutPreset = HomeLayoutPreset.DASHBOARD,
            homeModuleVisibility = mapOf("CONNECT_CONTROL" to false)
        )
        assertTrue(dashboard.isHomeModuleVisible("CONNECT_CONTROL"))
        assertTrue(dashboard.isHomeModuleVisible("TRAFFIC_QUOTA"))
    }

    @Test
    fun `corrupted and malicious theme payloads are rejected or sanitized`() {
        val tempRoot = createTempDirectory("nebula_pkg_test").toFile()
        val mockCtx = mockk<Context>(relaxed = true).apply {
            every { filesDir } returns tempRoot
            every { cacheDir } returns tempRoot
        }
        try {
            assertTrue(ThemePackageEngine.inspectThemeJson("").isFailure)
            assertTrue(ThemePackageEngine.inspectThemeJson("{not valid json").isFailure)

            val wrongFormat = """{"format":"other","formatVersion":2,"config":{}}"""
            assertTrue(ThemePackageEngine.inspectThemeJson(wrongFormat).isFailure)

            val badVersion = """{"format":"nebulatheme","formatVersion":99,"config":{}}"""
            assertTrue(ThemePackageEngine.inspectThemeJson(badVersion).isFailure)

            val oversizedNoWallpaper = "x".repeat(ThemePackageEngine.MAX_TEXT_JSON_BYTES + 128)
            val oversizedPack = """{"format":"nebulatheme","formatVersion":2,"config":{"name":"$oversizedNoWallpaper"}}"""
            assertTrue(ThemePackageEngine.inspectThemeJson(oversizedPack).isFailure)

            val payloads = listOf(
                """{"format":"nebulatheme","formatVersion":2,"config":{"backgroundImageUri":"https://evil.invalid/bg.png"}}""",
                """{"format":"nebulatheme","formatVersion":2,"config":{"customFontUri":"http://evil.invalid/font.ttf"}}""",
                """{"format":"nebulatheme","formatVersion":2,"config":{"name":"<script>alert(1)</script>"}}""",
                """{"format":"nebulatheme","formatVersion":2,"config":{"name":"javascript:void(0)"}}""",
                """{"format":"nebulatheme","formatVersion":2,"config":{"backgroundImageUri":"file:///etc/passwd"}}"""
            )
            for (payload in payloads) {
                val res = ThemePackageEngine.inspectThemeJson(payload)
                assertTrue("Malicious payload must be rejected: $payload", res.isFailure)
                assertTrue(res.exceptionOrNull() is SecurityException)
            }

            val hiddenCritical = """
                {
                  "format": "nebulatheme",
                  "formatVersion": 2,
                  "config": {
                    "name": "Guarded",
                    "backgroundImageUri": "/data/local/tmp/steal.png",
                    "customFontUri": "/data/local/tmp/font.ttf",
                    "homeModuleVisibility": {"CONNECT_CONTROL": false},
                    "navigationTabVisibility": {"HOME": false, "SETTINGS": false}
                  }
                }
            """.trimIndent()
            val preview = ThemePackageEngine.inspectThemeJson(hiddenCritical).getOrThrow()
            assertTrue(preview.wasClamped)
            assertTrue(preview.config.isHomeModuleVisible("CONNECT_CONTROL"))
            assertTrue(preview.config.isNavTabVisible("HOME"))
            assertTrue(preview.config.isNavTabVisible("SETTINGS"))
            assertEquals(null, preview.config.backgroundImageUri)
            assertEquals(null, preview.config.customFontUri)
            assertTrue(ThemePackageEngine.importThemeJson(mockCtx, hiddenCritical).isSuccess)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `theme export and import round-trip preserves theme config accurately`() = runBlocking {
        val tempRoot = createTempDirectory("nebula_export_rt").toFile()
        val mockCtx = mockk<Context>(relaxed = true).apply {
            every { filesDir } returns tempRoot
            every { cacheDir } returns tempRoot
        }
        try {
            val source = ThemeRepository.PRESET_SOFT_MATERIAL.copy(
                name = "Studio Teal",
                primaryColorHex = "#14B8A6",
                accentColorHex = "#38BDF8",
                density = CardDensity.COMPACT,
                fontScale = 1.25f,
                cornerRadiusDp = 18
            )
            val exportedFile = ThemePackageEngine.exportThemePackage(mockCtx, source, includeWallpaper = false).getOrThrow()
            assertTrue(exportedFile.exists())
            assertTrue(exportedFile.name.endsWith(".nebulatheme"))

            val raw = exportedFile.readText(Charsets.UTF_8)
            val preview = ThemePackageEngine.inspectThemeJson(raw).getOrThrow()
            assertEquals(2, preview.formatVersion)
            assertFalse(preview.hasEmbeddedWallpaper)
            assertFalse(preview.wasClamped)

            val imported = ThemePackageEngine.importThemeJson(mockCtx, raw).getOrThrow()
            assertEquals("Studio Teal", imported.name)
            assertEquals(DesignDirection.SOFT_MATERIAL, imported.direction)
            assertEquals(CardDensity.COMPACT, imported.density)
            assertEquals("#14B8A6", imported.primaryColorHex)
            assertEquals(1.25f, imported.fontScale, 0.001f)
            assertEquals(18, imported.cornerRadiusDp)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `contrast guard enforces WCAG AA across many palette seeds and surface modes`() {
        val seeds = listOf(
            "#24E5A9" to "#5CC8FF",
            "#FF2E6E" to "#A78BFA",
            "#F5B700" to "#F97316",
            "#111827" to "#64748B",
            "#FFFFFF" to "#CBD5E1",
            "#00FF66" to "#22D3EE",
            "#FB7185" to "#FBBF24",
            "#BE185D" to "#EC4899"
        )
        val surfaces = listOf(
            "#FFFFFF" to false, // Light surface
            "#F1F5F9" to false, // Soft light
            "#131C2E" to true,  // Aurora Dark
            "#15171E" to true,  // Clean Mono Dark
            "#1C1D26" to true,  // Soft Material Dark
            "#000000" to true   // AMOLED pure black
        )

        for ((primary, accent) in seeds) {
            for ((surface, isDark) in surfaces) {
                val palette = ContrastGuard.generateTonalPalette(primary, accent, surface, isDark)
                assertTrue(
                    "Muted text ${palette.mutedTextHex} on $surface must be >= 4.5:1",
                    ContrastGuard.calculateContrastRatio(palette.mutedTextHex, surface) >= 4.5
                )
                assertTrue(
                    "Primary ${palette.primaryHex} on $surface must be >= 3.0:1",
                    ContrastGuard.calculateContrastRatio(palette.primaryHex, surface) >= 3.0
                )
                assertTrue(
                    "onPrimary ${palette.onPrimaryHex} on ${palette.primaryHex} must be >= 4.5:1",
                    ContrastGuard.calculateContrastRatio(palette.onPrimaryHex, palette.primaryHex) >= 4.5
                )
                assertTrue(
                    "onPrimaryContainer ${palette.onPrimaryContainerHex} on ${palette.primaryContainerHex} must be >= 4.5:1",
                    ContrastGuard.calculateContrastRatio(palette.onPrimaryContainerHex, palette.primaryContainerHex) >= 4.5
                )
                assertTrue(
                    "onSecondaryContainer ${palette.onSecondaryContainerHex} on ${palette.secondaryContainerHex} must be >= 4.5:1",
                    ContrastGuard.calculateContrastRatio(palette.onSecondaryContainerHex, palette.secondaryContainerHex) >= 4.5
                )
            }
        }
    }

    @Test
    fun `built in presets cover all three directions and multiple modes with unique ids`() {
        val presets = ThemeRepository.BUILT_IN_PRESETS
        assertTrue(presets.size >= 15)
        assertEquals(presets.size, presets.map { it.presetId }.toSet().size)

        val directions = presets.map { it.direction }.toSet()
        assertEquals(setOf(DesignDirection.AURORA_GLASS, DesignDirection.CLEAN_MONO, DesignDirection.SOFT_MATERIAL), directions)

        val modes = presets.map { it.mode }.toSet()
        assertTrue(ThemeMode.DARK in modes)
        assertTrue(ThemeMode.LIGHT in modes)
        assertTrue(ThemeMode.AMOLED in modes)

        assertEquals(ThemeRepository.PRESET_AURORA_GLASS, ThemeRepository.DEFAULT_THEME)
        assertEquals(ThemeRepository.PRESET_CLEAN_MONO, ThemeRepository.getPresetById("clean_mono"))
        assertEquals(ThemeRepository.DEFAULT_THEME, ThemeRepository.getPresetById("non_existent_preset"))
    }

    @Test
    fun `font validation rejects corrupt empty and oversized files while accepting SFNT headers`() {
        val tempRoot = createTempDirectory("nebula_font_test").toFile()
        try {
            val missing = File(tempRoot, "missing.ttf")
            assertFalse(FontLoader.isValidFontFile(missing))

            val empty = File(tempRoot, "empty.ttf").apply { writeBytes(ByteArray(0)) }
            assertFalse(FontLoader.isValidFontFile(empty))

            val garbage = File(tempRoot, "garbage.ttf").apply { writeBytes("HTML<!doctype html>".toByteArray()) }
            assertFalse(FontLoader.isValidFontFile(garbage))

            val ttf = File(tempRoot, "valid.ttf").apply {
                writeBytes(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00, 0x0A, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
            }
            assertTrue(FontLoader.isValidFontFile(ttf))

            val otf = File(tempRoot, "valid.otf").apply {
                writeBytes(byteArrayOf(0x4F, 0x54, 0x54, 0x4F, 0x00, 0x0C, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)) // OTTO
            }
            assertTrue(FontLoader.isValidFontFile(otf))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `demo mode uses isolated synthetic RFC 5737 hosts and transitions cleanly across scenarios`() {
        val demo = DemoModeManager()
        assertFalse(demo.isDemoMode.value)

        demo.enableDemo(DemoScenario.POPULATED, DemoConnectionPreset.CONNECTED)
        assertTrue(demo.isDemoMode.value)
        assertEquals(16, demo.profiles.value.size)
        assertEquals(3, demo.subscriptions.value.size)
        assertTrue(demo.rules.value.isNotEmpty())
        assertTrue(demo.connectionState.value is ConnectionState.Connected)

        val hosts = demo.profiles.value.map { it.server }
        assertTrue(
            "Demo servers must use reserved RFC 5737 / .example hosts",
            hosts.all { it.endsWith(".example") || it.startsWith("198.51.100.") || it.startsWith("203.0.113.") || it.startsWith("192.0.2.") }
        )

        demo.applyScenario(DemoScenario.ERROR, DemoConnectionPreset.ERROR)
        assertTrue(demo.connectionState.value is ConnectionState.Failed)
        assertNotNull(demo.statusBannerMessage.value)

        demo.applyScenario(DemoScenario.EMPTY, DemoConnectionPreset.DISCONNECTED)
        assertTrue(demo.profiles.value.isEmpty())
        assertTrue(demo.subscriptions.value.isEmpty())

        demo.disableDemo()
        assertFalse(demo.isDemoMode.value)
        assertTrue(demo.profiles.value.isEmpty())
        assertTrue(demo.connectionState.value is ConnectionState.Disconnected)
    }

    @Test
    fun `formatter helpers handle country flags bytes speeds and durations safely`() {
        assertEquals("🇩🇪", NebulaFormatters.getCountryFlag("DE Frankfurt-01"))
        assertEquals("🇳🇱", NebulaFormatters.getCountryFlag("Amsterdam Reality"))
        assertEquals("🇺🇸", NebulaFormatters.getCountryFlag("US New York WireGuard"))
        assertEquals("🇬🇧", NebulaFormatters.getCountryFlag("London Node 🇬🇧"))
        assertEquals("🌐", NebulaFormatters.getCountryFlag("Custom Unnamed Relay"))

        assertEquals("0 B", NebulaFormatters.formatBytes(0))
        assertEquals("512 B", NebulaFormatters.formatBytes(512))
        assertEquals("1.5 KB", NebulaFormatters.formatBytes(1536))
        assertEquals("2.0 MB", NebulaFormatters.formatBytes(2L * 1024L * 1024L))

        assertEquals("0 KB/s", NebulaFormatters.formatSpeed(0))
        assertEquals("500.0 KB/s", NebulaFormatters.formatSpeed(500L * 1024L))
        assertEquals("12.5 MB/s", NebulaFormatters.formatSpeed((12.5 * 1024 * 1024).toLong()))

        assertEquals("00:00", NebulaFormatters.formatDuration(-5))
        assertEquals("05:09", NebulaFormatters.formatDuration(309))
        assertEquals("1:02:03", NebulaFormatters.formatDuration(3723))
    }
}
