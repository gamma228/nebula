package app.nebula.vpn.core

import app.nebula.vpn.core.model.ButtonShape
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.HomeLayoutPreset
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.theme.ContrastGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeEngineV2MigrationTest {

    @Test
    fun testV1ThemeMigratesWithoutLosingUserCustomizations() {
        val v1Monochrome = ThemeConfig(
            version = 1,
            presetId = "monochrome",
            name = "Legacy Mono",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#E5E7EB",
            accentColorHex = "#9CA3AF",
            backgroundImageUri = "/data/user/0/app.nebula.vpn/files/custom_wallpaper.jpg",
            fontScale = 1.25f,
            uiScale = 1.15f
        )

        val migratedMono = v1Monochrome.migrated()
        assertEquals(2, migratedMono.version)
        assertEquals(DesignDirection.CLEAN_MONO, migratedMono.direction)
        assertEquals("#E5E7EB", migratedMono.primaryColorHex)
        assertEquals("/data/user/0/app.nebula.vpn/files/custom_wallpaper.jpg", migratedMono.backgroundImageUri)
        assertEquals(1.25f, migratedMono.fontScale, 0.001f)
        assertEquals(1.15f, migratedMono.uiScale, 0.001f)

        val v1Emerald = ThemeConfig(
            version = 1,
            presetId = "emerald_cyber",
            surfaceStyle = SurfaceStyle.SOLID,
            mode = ThemeMode.DARK
        )
        val migratedEmerald = v1Emerald.migrated()
        assertEquals(2, migratedEmerald.version)
        assertEquals(DesignDirection.AURORA_GLASS, migratedEmerald.direction)
        assertEquals(SurfaceStyle.GLASS, migratedEmerald.surfaceStyle)
    }

    @Test
    fun testClampingProtectsEssentialNavigationAndConnectInvariants() {
        val maliciousConfig = ThemeConfig(
            uiScale = 5.0f,
            fontScale = 0.1f,
            connectControlScale = 4.0f,
            cornerRadiusDp = 120,
            cardCornerRadiusDp = -10,
            buttonCornerRadiusDp = 99,
            chipCornerRadiusDp = 99,
            cardBorderWidthDp = 20.0f,
            cardElevationDp = 100,
            backgroundBlurRadius = 80,
            backgroundDimAlpha = 2.0f,
            backgroundOpacity = 0.0f,
            fontWeightOffset = -999,
            homeLayoutPreset = HomeLayoutPreset.DASHBOARD,
            homeModuleOrder = listOf("SERVER_CARD"),
            homeModuleVisibility = mapOf("CONNECT_CONTROL" to false, "SERVER_CARD" to false),
            navigationTabOrder = listOf("SERVERS"),
            navigationTabVisibility = mapOf("HOME" to false, "SETTINGS" to false, "TOOLS" to false),
            recentColors = (1..30).map { "#${it.toString(16).padStart(6, '0')}" }
        )

        val clamped = maliciousConfig.clamped()
        assertEquals(1.30f, clamped.uiScale, 0.001f)
        assertEquals(0.85f, clamped.fontScale, 0.001f)
        assertEquals(1.40f, clamped.connectControlScale, 0.001f)
        assertEquals(32, clamped.cornerRadiusDp)
        assertEquals(0, clamped.cardCornerRadiusDp)
        assertEquals(32, clamped.buttonCornerRadiusDp)
        assertEquals(32, clamped.chipCornerRadiusDp)
        assertEquals(3.0f, clamped.cardBorderWidthDp, 0.001f)
        assertEquals(16, clamped.cardElevationDp)
        assertEquals(25, clamped.backgroundBlurRadius)
        assertEquals(0.95f, clamped.backgroundDimAlpha, 0.001f)
        assertEquals(0.10f, clamped.backgroundOpacity, 0.001f)
        assertEquals(-100, clamped.fontWeightOffset)

        assertTrue(clamped.homeModuleOrder.contains("CONNECT_CONTROL"))
        assertTrue(clamped.isHomeModuleVisible("CONNECT_CONTROL"))
        assertFalse(clamped.isHomeModuleVisible("SERVER_CARD"))

        assertTrue(clamped.navigationTabOrder.containsAll(listOf("HOME", "SERVERS", "SETTINGS")))
        assertTrue(clamped.isNavTabVisible("HOME"))
        assertTrue(clamped.isNavTabVisible("SETTINGS"))
        assertFalse(clamped.isNavTabVisible("TOOLS"))
        assertEquals(12, clamped.recentColors.size)
    }

    @Test
    fun testContrastGuardEnforcesWcagAcrossAllDifficultSeedsAndSurfaces() {
        val trickySeeds = listOf(
            "#FFFF00", "#00FF00", "#00D084", "#24E5A9", "#5CC8FF",
            "#7C8CFF", "#111111", "#FFFFFF", "#F4F4F5", "#888888",
            "#FF00FF", "#FF5500", "#0000FF", "#7BDFF2", "#C3B1FF",
            "#FF2E63", "#0D9488", "#FACC15", "#0A0F14", "#FB7185"
        )
        val surfaces = listOf(
            "#0B111E" to true,  // Aurora Dark
            "#0A101B" to true,  // AMOLED
            "#FFFFFF" to false  // Light
        )

        for ((surfaceHex, isDark) in surfaces) {
            for (seed in trickySeeds) {
                val tonal = ContrastGuard.generateTonalPalette(
                    primarySeedHex = seed,
                    accentSeedHex = seed,
                    surfaceHex = surfaceHex,
                    isDark = isDark
                )
                val primaryVsSurface = ContrastGuard.calculateContrastRatio(tonal.primaryHex, surfaceHex)
                assertTrue(
                    "Primary ${tonal.primaryHex} on $surfaceHex ratio=$primaryVsSurface (< 3.0) for seed=$seed",
                    primaryVsSurface >= 2.95
                )

                val onPrimaryVsPrimary = ContrastGuard.calculateContrastRatio(tonal.onPrimaryHex, tonal.primaryHex)
                assertTrue(
                    "OnPrimary ${tonal.onPrimaryHex} on ${tonal.primaryHex} ratio=$onPrimaryVsPrimary (< 4.5)",
                    onPrimaryVsPrimary >= 4.45
                )

                val onContVsCont = ContrastGuard.calculateContrastRatio(
                    tonal.onPrimaryContainerHex,
                    tonal.primaryContainerHex
                )
                assertTrue(
                    "OnContainer ${tonal.onPrimaryContainerHex} on ${tonal.primaryContainerHex} ratio=$onContVsCont (< 4.5)",
                    onContVsCont >= 4.45
                )

                val mutedVsSurface = ContrastGuard.calculateContrastRatio(tonal.mutedTextHex, surfaceHex)
                assertTrue(
                    "Muted ${tonal.mutedTextHex} on $surfaceHex ratio=$mutedVsSurface (< 4.5)",
                    mutedVsSurface >= 4.45
                )
            }
        }
    }
}
