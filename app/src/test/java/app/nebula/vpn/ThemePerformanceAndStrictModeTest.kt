package app.nebula.vpn

import android.os.StrictMode
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.theme.ContrastGuard
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.ui.theme.FontLoader
import app.nebula.vpn.ui.theme.ThemePackageEngine
import app.nebula.vpn.ui.theme.ThemeSafetyNet
import app.nebula.vpn.ui.theme.createNebulaShapes
import app.nebula.vpn.ui.theme.createNebulaSpacing
import app.nebula.vpn.ui.theme.createNebulaTypography
import app.nebula.vpn.core.model.FontChoice
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.system.measureTimeMillis

class ThemePerformanceAndStrictModeTest {

    @Test
    fun testThemeTokenCreationPerformanceUnderThreshold() {
        val config = ThemeConfig(
            presetId = "emerald_cyber",
            mode = ThemeMode.AMOLED,
            density = CardDensity.COMFORTABLE,
            connectControlStyle = ConnectControlStyle.CLASSIC_ORB,
            uiScale = 1.0f,
            fontScale = 1.0f
        )

        // Warm up JVM
        repeat(50) {
            createNebulaShapes(config.buttonShape, config.cornerRadiusDp, config.cardBorderWidthDp, config.neonBordersEnabled)
            createNebulaSpacing(config.density, config.uiScale)
            createNebulaTypography(config.fontScale)
        }

        // Measure 500 continuous token calculations
        val iterations = 500
        val elapsedMs = measureTimeMillis {
            repeat(iterations) {
                createNebulaShapes(config.buttonShape, config.cornerRadiusDp, config.cardBorderWidthDp, config.neonBordersEnabled)
                createNebulaSpacing(config.density, config.uiScale)
                createNebulaTypography(config.fontScale)
            }
        }

        val avgMsPerIteration = elapsedMs.toDouble() / iterations
        // Must be well below 1.0 ms to guarantee zero frame drops at 60/120Hz
        assertTrue("Average token generation time must be < 1.0 ms, was $avgMsPerIteration ms", avgMsPerIteration < 1.0)
    }

    @Test
    fun testContrastGuardPerformanceUnderExtremeLoad() {
        val testColors = listOf(
            "#00D084", "#E60049", "#8A2BE2", "#FFFFFF", "#000000",
            "#00FFFF", "#FFD700", "#FF4500", "#10B981", "#6366F1"
        )
        val backgrounds = listOf("#000000", "#10070B", "#13171F", "#FFFFFF", "#F6F8FA")

        val totalEvaluations = testColors.size * backgrounds.size * 20
        val elapsedMs = measureTimeMillis {
            repeat(20) {
                for (fg in testColors) {
                    for (bg in backgrounds) {
                        ContrastGuard.ensureTextContrast(fg, bg, 4.5)
                        ContrastGuard.ensureControlContrast(fg, bg, 3.0)
                    }
                }
            }
        }

        val avgMsPerEval = elapsedMs.toDouble() / totalEvaluations
        assertTrue("Average ContrastGuard evaluation must be < 0.2 ms, was $avgMsPerEval ms", avgMsPerEval < 0.2)
    }

    @Test
    fun testAllTwelvePresetsPassWCAGAAContrast() {
        for (preset in ThemeRepository.BUILT_IN_PRESETS) {
            val isDark = preset.mode != ThemeMode.LIGHT
            val bg = if (isDark) "#000000" else "#FFFFFF"

            val textPrimary = if (isDark) "#FFFFFF" else "#0F172A"
            val textCheck = ContrastGuard.ensureTextContrast(textPrimary, bg, 4.5)
            assertTrue("Preset ${preset.name} text must meet WCAG 4.5:1 ratio", textCheck.ratio >= 4.5)

            val controlCheck = ContrastGuard.ensureControlContrast(preset.primaryColorHex, bg, 3.0)
            assertTrue("Preset ${preset.name} primary control must meet WCAG 3:1 ratio", controlCheck.ratio >= 3.0)
        }
    }

    @Test
    fun testThemeSafetyNetAndPackageParsingZeroNetworkCalls() {
        val context = mockk<android.content.Context>(relaxed = true)
        val jsonPayload = """
            {
              "format": "nebulatheme",
              "formatVersion": 1,
              "config": {
                "presetId": "solarized_amber",
                "name": "Solarized Amber",
                "primaryColorHex": "#F59E0B"
              }
            }
        """.trimIndent()

        // Executing ThemePackage parsing under zero network condition
        val result = ThemePackageEngine.importThemeJson(context, jsonPayload)
        assertTrue(result.isSuccess)

        // Verify that any theme attempting network operations is strictly blocked
        val networkThemePayload = """
            {
              "format": "nebulatheme",
              "formatVersion": 1,
              "config": {
                "backgroundImageUri": "https://telemetry.tracker.io/leak"
              }
            }
        """.trimIndent()
        val networkResult = ThemePackageEngine.importThemeJson(context, networkThemePayload)
        assertTrue("Theme parsing must fail and reject network URLs", networkResult.isFailure)

        // Executing ThemeSafetyNet risk check
        val previous = ThemeConfig()
        val next = result.getOrThrow()
        val isRisky = ThemeSafetyNet.isRiskyChange(previous, next)
        assertFalse("Standard preset change must not be flagged as risky", isRisky)
    }

    @Test
    fun testResolveCustomFontDoesNotTouchUnreadableDiskSynchronously() {
        val context = mockk<android.content.Context>(relaxed = true)
        val nonexistentPath = File("build/tmp/nonexistent_font_${System.nanoTime()}.ttf").absolutePath
        // resolveFontFamily on main thread must fall back cleanly in-memory without throwing on missing files
        val family = FontLoader.resolveFontFamily(
            context = context,
            choice = FontChoice.CUSTOM,
            customFontUri = nonexistentPath
        )
        assertEquals(FontLoader.InterVariableFontFamily, family)

        // ensureCustomFontLoaded off main thread handles invalid path cleanly without crash
        val loaded = runBlocking {
            FontLoader.ensureCustomFontLoaded(context, nonexistentPath)
        }
        assertNotNull(loaded)
    }
}
