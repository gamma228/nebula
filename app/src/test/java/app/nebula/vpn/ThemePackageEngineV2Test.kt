package app.nebula.vpn

import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.NebulaThemePackage
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.ui.theme.ThemePackageEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePackageEngineV2Test {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun testInspectThemeJsonPreviewsValidV2PackageWithoutMutation() {
        val pack = NebulaThemePackage(
            format = "nebulatheme",
            formatVersion = 2,
            author = "Tester",
            createdAt = 1700000000000L,
            config = ThemeConfig(
                version = 2,
                name = "Deep Space",
                primaryColorHex = "#24E5A9",
                fontScale = 1.15f
            ),
            embeddedWallpaperBase64 = null
        )
        val raw = json.encodeToString(pack)
        val result = ThemePackageEngine.inspectThemeJson(raw)
        assertTrue(result.isSuccess)
        val preview = result.getOrThrow()
        assertEquals("Deep Space", preview.config.name)
        assertEquals("Tester", preview.author)
        assertEquals(2, preview.formatVersion)
        assertFalse(preview.wasClamped)
        assertFalse(preview.hasEmbeddedWallpaper)
    }

    @Test
    fun testInspectThemeJsonClampsDangerousScalesAndPreservesCriticalInvariants() {
        val badConfig = ThemeConfig(
            version = 1,
            name = "Clamped Export",
            uiScale = 9.0f,
            fontScale = 0.2f,
            cornerRadiusDp = 999,
            backgroundImageUri = "/tmp/local_secret.png",
            customFontUri = "/tmp/evil_font.ttf",
            homeModuleVisibility = mapOf("CONNECT_CONTROL" to false),
            navigationTabVisibility = mapOf("HOME" to false, "SETTINGS" to false)
        )
        val pack = NebulaThemePackage(
            format = "nebulatheme",
            formatVersion = 1,
            author = "LegacyUser",
            config = badConfig
        )
        val result = ThemePackageEngine.inspectThemeJson(json.encodeToString(pack))
        assertTrue(result.isSuccess)
        val preview = result.getOrThrow()
        assertTrue(preview.wasClamped)
        assertEquals(1.30f, preview.config.uiScale, 0.001f)
        assertEquals(0.85f, preview.config.fontScale, 0.001f)
        assertEquals(32, preview.config.cornerRadiusDp)
        assertEquals(null, preview.config.backgroundImageUri)
        assertEquals(null, preview.config.customFontUri)
        assertEquals(BackgroundType.SOLID, preview.config.backgroundType)
        assertTrue(preview.config.isHomeModuleVisible("CONNECT_CONTROL"))
        assertTrue(preview.config.isNavTabVisible("HOME"))
        assertTrue(preview.config.isNavTabVisible("SETTINGS"))
    }

    @Test
    fun testInspectThemeJsonRejectsExternalUrlsScriptsAndUnknownFormats() {
        val withUrl = """{"format":"nebulatheme","formatVersion":2,"config":{"name":"Evil","backgroundImageUri":"https://evil.example/img.png"}}"""
        assertTrue(ThemePackageEngine.inspectThemeJson(withUrl).exceptionOrNull() is SecurityException)

        val withScript = """{"format":"nebulatheme","formatVersion":2,"config":{"name":"<script>alert(1)</script>"}}"""
        assertTrue(ThemePackageEngine.inspectThemeJson(withScript).exceptionOrNull() is SecurityException)

        val withFileUri = """{"format":"nebulatheme","formatVersion":2,"config":{"name":"File","backgroundImageUri":"file:///etc/passwd"}}"""
        assertTrue(ThemePackageEngine.inspectThemeJson(withFileUri).exceptionOrNull() is SecurityException)

        val badVersion = """{"format":"nebulatheme","formatVersion":99,"config":{"name":"Future"}}"""
        assertTrue(ThemePackageEngine.inspectThemeJson(badVersion).exceptionOrNull() is IllegalArgumentException)

        val hugeNoWallpaper = "{" + "\"padding\":\"" + "A".repeat(600_000) + "\"}"
        assertTrue(ThemePackageEngine.inspectThemeJson(hugeNoWallpaper).isFailure)
    }
}
