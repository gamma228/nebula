package app.nebula.vpn.core

import app.nebula.vpn.core.model.ButtonShape
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.HomeLayoutPreset
import app.nebula.vpn.core.model.NavigationStyle
import app.nebula.vpn.core.model.NebulaThemePackage
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.theme.ContrastGuard
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModelAndContrastTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Test
    fun `default ThemeConfig serializes and deserializes cleanly`() {
        val original = ThemeConfig()
        val serialized = json.encodeToString(ThemeConfig.serializer(), original)
        val deserialized = json.decodeFromString<ThemeConfig>(serialized)

        assertEquals(2, deserialized.version)
        assertEquals("emerald_cyber", deserialized.presetId)
        assertEquals(ThemeMode.AMOLED, deserialized.mode)
        assertEquals(ConnectControlStyle.CLASSIC_ORB, deserialized.connectControlStyle)
        assertEquals(CardDensity.COMFORTABLE, deserialized.density)
        assertEquals(1.0f, deserialized.uiScale)
        assertEquals(1.0f, deserialized.fontScale)
    }

    @Test
    fun `backwards compatibility - old v1 json deserializes with sensible defaults`() {
        val oldJson = """
            {
              "presetId": "oled_crimson",
              "mode": "DARK",
              "primaryColorHex": "#E60049",
              "accentColorHex": "#8A2BE2",
              "surfaceColorHex": "#10070B",
              "backgroundColorHex": "#191216",
              "cornerRadiusDp": 18,
              "buttonShape": "SQUIRCLE",
              "neonBordersEnabled": true,
              "glassBlurEnabled": true,
              "reduceMotion": false,
              "hapticFeedbackEnabled": true,
              "fontScale": 1.0,
              "backgroundType": "SOLID",
              "backgroundBlurRadius": 0,
              "backgroundDimAlpha": 0.3
            }
        """.trimIndent()

        val decoded = json.decodeFromString<ThemeConfig>(oldJson)
        assertEquals("oled_crimson", decoded.presetId)
        assertEquals(ThemeMode.DARK, decoded.mode)
        assertEquals("#E60049", decoded.primaryColorHex)
        assertEquals(ConnectControlStyle.CLASSIC_ORB, decoded.connectControlStyle)
        assertEquals(CardDensity.COMFORTABLE, decoded.density)
        assertEquals(1.0f, decoded.uiScale)
        assertEquals(FontChoice.SYSTEM, decoded.fontChoice)
        assertEquals(NavigationStyle.CLASSIC, decoded.navigationStyle)
    }

    @Test
    fun `clamping ensures extreme scales do not break layout boundaries`() {
        val extreme = ThemeConfig(
            uiScale = 2.5f,
            fontScale = 0.2f,
            connectControlScale = 0.1f,
            connectControlGlowIntensity = 5.0f,
            cornerRadiusDp = 100,
            cardBorderWidthDp = 10.0f,
            glassContainerAlpha = -0.5f,
            glassBlurRadius = 50,
            backgroundBlurRadius = 100,
            backgroundDimAlpha = 1.5f,
            motionDurationMultiplier = 0.1f,
            iconScale = 2.0f,
            homeModuleOrder = listOf("BANDWIDTH_CHART"), // Missing CONNECT_CONTROL
            homeModuleVisibility = mapOf("CONNECT_CONTROL" to false), // Attempt to hide
            navigationTabOrder = listOf("SERVERS"), // Missing HOME & SETTINGS
            navigationTabVisibility = mapOf("HOME" to false, "SETTINGS" to false) // Attempt to hide
        ).clamped()

        assertEquals(1.30f, extreme.uiScale, 0.001f)
        assertEquals(0.85f, extreme.fontScale, 0.001f)
        assertEquals(0.70f, extreme.connectControlScale, 0.001f)
        assertEquals(2.0f, extreme.connectControlGlowIntensity, 0.001f)
        assertEquals(32, extreme.cornerRadiusDp)
        assertEquals(3.0f, extreme.cardBorderWidthDp, 0.001f)
        assertEquals(0.10f, extreme.glassContainerAlpha, 0.001f)
        assertEquals(25, extreme.glassBlurRadius)
        assertEquals(25, extreme.backgroundBlurRadius)
        assertEquals(0.95f, extreme.backgroundDimAlpha, 0.001f)
        assertEquals(0.5f, extreme.motionDurationMultiplier, 0.001f)
        assertEquals(1.25f, extreme.iconScale, 0.001f)

        // Invariants: CONNECT_CONTROL is always in order and visible
        assertTrue("CONNECT_CONTROL must remain in home module order", "CONNECT_CONTROL" in extreme.homeModuleOrder)
        assertTrue("CONNECT_CONTROL must be visible", extreme.isHomeModuleVisible("CONNECT_CONTROL"))

        // Invariants: HOME and SETTINGS are always present and unhideable
        assertTrue("HOME must remain in nav order", "HOME" in extreme.navigationTabOrder)
        assertTrue("SETTINGS must remain in nav order", "SETTINGS" in extreme.navigationTabOrder)
        assertTrue("HOME cannot be hidden", extreme.isNavTabVisible("HOME"))
        assertTrue("SETTINGS cannot be hidden", extreme.isNavTabVisible("SETTINGS"))
    }

    @Test
    fun `ContrastGuard - standard black and white contrast achieves maximum ratio`() {
        val ratio = ContrastGuard.calculateContrastRatio("#000000", "#FFFFFF")
        assertTrue("Black on White ratio should be 21:1", ratio >= 20.9)
        assertTrue("Black on White is accessible", ContrastGuard.isAccessible("#000000", "#FFFFFF"))
    }

    @Test
    fun `ContrastGuard - identical colors fail accessibility and auto-adjust`() {
        val fg = "#12161F"
        val bg = "#12161F"
        val ratio = ContrastGuard.calculateContrastRatio(fg, bg)
        assertEquals(1.0, ratio, 0.01)
        assertFalse(ContrastGuard.isAccessible(fg, bg))

        val result = ContrastGuard.ensureTextContrast(fg, bg)
        assertTrue(result.wasAdjusted)
        assertTrue("Adjusted contrast ratio must be >= 4.5", result.ratio >= 4.5)
        assertEquals("#FFFFFF", result.effectiveColorHex)
    }

    @Test
    fun `ContrastGuard - low contrast text auto-adjusts to accessible fallback`() {
        // Light yellow on pure white has low contrast (~1.1:1)
        val yellowText = "#FFF59D"
        val whiteBg = "#FFFFFF"

        assertFalse(ContrastGuard.isAccessible(yellowText, whiteBg, 4.5))
        val adjusted = ContrastGuard.ensureTextContrast(yellowText, whiteBg, 4.5)
        assertTrue(adjusted.wasAdjusted)
        assertTrue(adjusted.ratio >= 4.5)
        assertEquals("#0A0F14", adjusted.effectiveColorHex)
    }

    @Test
    fun `ContrastGuard - seed color matrix test`() {
        val testSeeds = listOf(
            "#00D084", // Soft Emerald
            "#E60049", // Crimson Red
            "#8A2BE2", // Electric Violet
            "#06B6D4", // Mint Cyan
            "#FFB703", // Amber Warning
            "#3B82F6", // Royal Blue
            "#FFFFFF", // Pure White
            "#000000"  // Pure Black
        )

        val backgrounds = listOf(
            "#000000", // AMOLED
            "#141920", // Dark Slate
            "#FFFFFF", // Light White
            "#F4FAF7"  // Light Mint
        )

        for (seed in testSeeds) {
            for (bg in backgrounds) {
                val result = ContrastGuard.ensureTextContrast(seed, bg, minRatio = 4.5)
                assertTrue(
                    "Seed $seed on bg $bg must achieve >= 4.5 (got ${result.ratio})",
                    result.ratio >= 4.5
                )
            }
        }
    }

    @Test
    fun `NebulaThemePackage serializes and roundtrips with embedded content`() {
        val pkg = NebulaThemePackage(
            format = "nebulatheme",
            formatVersion = 1,
            author = "Architect",
            createdAt = 1732000000000L,
            config = ThemeConfig(presetId = "nord_frost", name = "Nord Frost")
        )

        val encoded = json.encodeToString(NebulaThemePackage.serializer(), pkg)
        val decoded = json.decodeFromString<NebulaThemePackage>(encoded)

        assertEquals("nebulatheme", decoded.format)
        assertEquals(1, decoded.formatVersion)
        assertEquals("Architect", decoded.author)
        assertEquals("nord_frost", decoded.config.presetId)
    }
}
