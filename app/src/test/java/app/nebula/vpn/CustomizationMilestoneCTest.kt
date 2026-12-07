package app.nebula.vpn

import android.content.Context
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.NebulaThemePackage
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.ui.theme.FontLoader
import app.nebula.vpn.ui.theme.ThemePackageEngine
import app.nebula.vpn.ui.theme.ThemeSafetyNet
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CustomizationMilestoneCTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // --- Font Validation Tests ---

    @Test
    fun testFontValidationMagicBytesTrueType() {
        val tempFile = File.createTempFile("test_ttf", ".ttf")
        try {
            // Write valid TrueType header: 0x00 0x01 0x00 0x00 + 8 bytes padding
            tempFile.writeBytes(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00, 0x0B, 0x00, 0x80.toByte(), 0x00, 0x03, 0x00, 0x20))
            assertTrue("Valid TrueType header should pass", FontLoader.isValidFontFile(tempFile))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testFontValidationMagicBytesOpenType() {
        val tempFile = File.createTempFile("test_otf", ".otf")
        try {
            // Write valid OpenType header: 'OTTO' + 8 bytes padding
            tempFile.writeBytes("OTTO12345678".toByteArray(Charsets.US_ASCII))
            assertTrue("Valid OpenType header should pass", FontLoader.isValidFontFile(tempFile))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testFontValidationRejectsCorruptAndNonFontFiles() {
        val tempFile = File.createTempFile("fake_font", ".ttf")
        try {
            tempFile.writeText("This is not a font file, just plain text")
            assertFalse("Arbitrary text file must be rejected as font", FontLoader.isValidFontFile(tempFile))
        } finally {
            tempFile.delete()
        }
    }

    // --- Theme Packaging and Security Tests ---

    @Test
    fun testThemePackageImportValidJson() {
        val context = mockk<Context>(relaxed = true)
        val validConfig = ThemeConfig(
            presetId = "nord_frost",
            name = "Nord Frost",
            mode = ThemeMode.DARK,
            primaryColorHex = "#88C0D0",
            connectControlStyle = ConnectControlStyle.PILL_TOGGLE,
            density = CardDensity.COMPACT,
            uiScale = 1.10f
        )
        val pkg = NebulaThemePackage(
            config = validConfig
        )
        val jsonStr = json.encodeToString(NebulaThemePackage.serializer(), pkg)

        val result = ThemePackageEngine.importThemeJson(context, jsonStr)
        assertTrue("Import of valid theme package should succeed", result.isSuccess)

        val imported = result.getOrThrow()
        assertEquals("nord_frost", imported.presetId)
        assertEquals(ConnectControlStyle.PILL_TOGGLE, imported.connectControlStyle)
        assertEquals(CardDensity.COMPACT, imported.density)
        assertEquals(1.10f, imported.uiScale, 0.001f)
    }

    @Test
    fun testThemePackageRejectsExternalUrls() {
        val context = mockk<Context>(relaxed = true)
        val maliciousJson = """
            {
              "format": "nebulatheme",
              "formatVersion": 1,
              "config": {
                "name": "Malicious Theme",
                "backgroundImageUri": "https://evil-server.com/track.jpg"
              }
            }
        """.trimIndent()

        val result = ThemePackageEngine.importThemeJson(context, maliciousJson)
        assertTrue("Import must fail when external URLs are present", result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    @Test
    fun testThemePackageRejectsScriptInjection() {
        val context = mockk<Context>(relaxed = true)
        val maliciousJson = """
            {
              "format": "nebulatheme",
              "formatVersion": 1,
              "config": {
                "name": "<script>alert('xss')</script>"
              }
            }
        """.trimIndent()

        val result = ThemePackageEngine.importThemeJson(context, maliciousJson)
        assertTrue("Import must fail when script tags are injected", result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    @Test
    fun testThemePackageClampsOutOfBoundsTokensOnImport() {
        val context = mockk<Context>(relaxed = true)
        val extremeJson = """
            {
              "format": "nebulatheme",
              "formatVersion": 1,
              "config": {
                "name": "Extreme Values",
                "uiScale": 5.0,
                "fontScale": 0.1,
                "connectControlScale": 0.1,
                "cornerRadiusDp": 200,
                "cardBorderWidthDp": 20.0
              }
            }
        """.trimIndent()

        val result = ThemePackageEngine.importThemeJson(context, extremeJson)
        assertTrue(result.isSuccess)

        val clamped = result.getOrThrow()
        assertEquals(1.30f, clamped.uiScale, 0.001f)
        assertEquals(0.85f, clamped.fontScale, 0.001f)
        assertEquals(0.70f, clamped.connectControlScale, 0.001f)
        assertEquals(32, clamped.cornerRadiusDp)
        assertEquals(3.0f, clamped.cardBorderWidthDp, 0.001f)
    }

    // --- Safety Net Tests ---

    @Test
    fun testThemeSafetyNetIdentifiesExtremeUiScale() {
        val normal = ThemeConfig(uiScale = 1.0f)
        val extremeHigh = ThemeConfig(uiScale = 1.30f)
        val extremeLow = ThemeConfig(uiScale = 0.85f)
        val moderate = ThemeConfig(uiScale = 1.05f)

        assertTrue("Scale 1.30x should be flagged as risky", ThemeSafetyNet.isRiskyChange(normal, extremeHigh))
        assertTrue("Scale 0.85x should be flagged as risky", ThemeSafetyNet.isRiskyChange(normal, extremeLow))
        assertFalse("Scale 1.05x should be safe", ThemeSafetyNet.isRiskyChange(normal, moderate))
    }

    @Test
    fun testThemeSafetyNetIdentifiesExtremeFontScale() {
        val normal = ThemeConfig(fontScale = 1.0f)
        val extremeFont = ThemeConfig(fontScale = 1.45f)
        val moderateFont = ThemeConfig(fontScale = 1.10f)

        assertTrue("Font scale 1.45x should be flagged as risky", ThemeSafetyNet.isRiskyChange(normal, extremeFont))
        assertFalse("Font scale 1.10x should be safe", ThemeSafetyNet.isRiskyChange(normal, moderateFont))
    }

    @Test
    fun testThemeSafetyNetIdentifiesCustomFontSwitch() {
        val systemTheme = ThemeConfig(fontChoice = FontChoice.SYSTEM)
        val customTheme = ThemeConfig(fontChoice = FontChoice.CUSTOM, customFontUri = "/data/fonts/custom.ttf")

        assertTrue("Switching to custom font must trigger safety confirmation", ThemeSafetyNet.isRiskyChange(systemTheme, customTheme))
        assertFalse("Switching between system and bundled is safe", ThemeSafetyNet.isRiskyChange(systemTheme, systemTheme.copy(fontChoice = FontChoice.VARIABLE)))
    }
}
