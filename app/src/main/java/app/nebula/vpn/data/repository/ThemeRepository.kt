package app.nebula.vpn.data.repository

import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.ButtonShape
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.IconStyle
import app.nebula.vpn.core.model.MonospaceFontChoice
import app.nebula.vpn.core.model.NavigationStyle
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.data.database.dao.ThemeDao
import app.nebula.vpn.data.database.entity.ThemeEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThemeRepository @Inject constructor(
    private val themeDao: ThemeDao,
    private val settingsRepository: SettingsRepository
) {
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        // Direction A (Selected Default): Aurora Glass
        val PRESET_AURORA_GLASS = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "aurora_glass",
            name = "Aurora Glass",
            mode = ThemeMode.DARK,
            primaryColorHex = "#24E5A9",
            accentColorHex = "#5CC8FF",
            secondaryColorHex = "#7C8CFF",
            surfaceColorHex = "#131C2E",
            backgroundColorHex = "#0B111E",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 20,
            cardBorderWidthDp = 1.0f,
            surfaceStyle = SurfaceStyle.GLASS,
            glassContainerAlpha = 0.84f,
            glassBlurRadius = 14,
            glassBlurEnabled = true,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO,
            iconStyle = IconStyle.ROUNDED,
            connectControlStyle = ConnectControlStyle.CLASSIC_ORB,
            backgroundType = BackgroundType.GRADIENT
        )

        // Direction B: Clean Mono
        val PRESET_CLEAN_MONO = ThemeConfig(
            direction = DesignDirection.CLEAN_MONO,
            presetId = "clean_mono",
            name = "Clean Mono",
            mode = ThemeMode.DARK,
            primaryColorHex = "#F4F4F5",
            accentColorHex = "#A1A1AA",
            surfaceColorHex = "#15171E",
            backgroundColorHex = "#0D0E12",
            buttonShape = ButtonShape.SHARP,
            cornerRadiusDp = 6,
            cardBorderWidthDp = 1.0f,
            neonBordersEnabled = false,
            surfaceStyle = SurfaceStyle.OUTLINED,
            connectControlGlowIntensity = 0.0f,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO,
            iconStyle = IconStyle.OUTLINED,
            connectControlStyle = ConnectControlStyle.ROUND_BUTTON,
            backgroundType = BackgroundType.SOLID
        )

        // Direction C: Soft Material
        val PRESET_SOFT_MATERIAL = ThemeConfig(
            direction = DesignDirection.SOFT_MATERIAL,
            presetId = "soft_material",
            name = "Soft Material",
            mode = ThemeMode.DARK,
            primaryColorHex = "#7BDFF2",
            accentColorHex = "#C3B1FF",
            secondaryColorHex = "#74F0C1",
            surfaceColorHex = "#1C1D26",
            backgroundColorHex = "#13131A",
            buttonShape = ButtonShape.PILL,
            cornerRadiusDp = 24,
            cardBorderWidthDp = 0.0f,
            surfaceStyle = SurfaceStyle.TONAL,
            dynamicMaterialYou = true,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO,
            iconStyle = IconStyle.ROUNDED,
            navigationStyle = NavigationStyle.FLOATING_PILL,
            connectControlStyle = ConnectControlStyle.SQUIRCLE,
            backgroundType = BackgroundType.SOLID
        )

        val PRESET_EMERALD_CYBER = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "emerald_cyber",
            name = "Cyber Emerald",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#00D084",
            accentColorHex = "#06B6D4",
            surfaceColorHex = "#090E14",
            backgroundColorHex = "#000000",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 16,
            surfaceStyle = SurfaceStyle.GLASS,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_OLED_CRIMSON = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "oled_crimson",
            name = "OLED Crimson",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#FF2E6E",
            accentColorHex = "#A78BFA",
            surfaceColorHex = "#12080D",
            backgroundColorHex = "#000000",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 16,
            surfaceStyle = SurfaceStyle.NEON_MINIMAL,
            neonBordersEnabled = true,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_CYBER_VIOLET = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "cyber_violet",
            name = "Cyber Violet",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#9D6BFF",
            accentColorHex = "#22D3EE",
            surfaceColorHex = "#0D0A1A",
            backgroundColorHex = "#000000",
            buttonShape = ButtonShape.ROUNDED,
            cornerRadiusDp = 24,
            surfaceStyle = SurfaceStyle.NEON_MINIMAL,
            neonBordersEnabled = true,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_MONOCHROME = ThemeConfig(
            direction = DesignDirection.CLEAN_MONO,
            presetId = "monochrome",
            name = "Monochrome Minimal",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#FFFFFF",
            accentColorHex = "#94A3B8",
            surfaceColorHex = "#0B0C0F",
            backgroundColorHex = "#000000",
            buttonShape = ButtonShape.SHARP,
            cornerRadiusDp = 4,
            surfaceStyle = SurfaceStyle.OUTLINED,
            connectControlGlowIntensity = 0.0f,
            iconStyle = IconStyle.SHARP,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_NORD_FROST = ThemeConfig(
            direction = DesignDirection.SOFT_MATERIAL,
            presetId = "nord_frost",
            name = "Nord Frost",
            mode = ThemeMode.DARK,
            primaryColorHex = "#88C0D0",
            accentColorHex = "#81A1C1",
            surfaceColorHex = "#2E3440",
            backgroundColorHex = "#1E222A",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 16,
            surfaceStyle = SurfaceStyle.TONAL,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_SOLARIZED_AMBER = ThemeConfig(
            direction = DesignDirection.CLEAN_MONO,
            presetId = "solarized_amber",
            name = "Solarized Amber",
            mode = ThemeMode.DARK,
            primaryColorHex = "#F5B700",
            accentColorHex = "#F97316",
            surfaceColorHex = "#073642",
            backgroundColorHex = "#002B36",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 16,
            surfaceStyle = SurfaceStyle.SOLID,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_SUNSET_BLAZE = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "sunset_blaze",
            name = "Sunset Blaze",
            mode = ThemeMode.DARK,
            primaryColorHex = "#FF6E42",
            accentColorHex = "#FBBF24",
            surfaceColorHex = "#1E110C",
            backgroundColorHex = "#120A07",
            buttonShape = ButtonShape.ROUNDED,
            cornerRadiusDp = 22,
            surfaceStyle = SurfaceStyle.GLASS,
            neonBordersEnabled = true,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_SAKURA_BLOSSOM = ThemeConfig(
            direction = DesignDirection.SOFT_MATERIAL,
            presetId = "sakura_blossom",
            name = "Sakura Blossom",
            mode = ThemeMode.LIGHT,
            primaryColorHex = "#BE185D",
            accentColorHex = "#E11D48",
            surfaceColorHex = "#FFFFFF",
            backgroundColorHex = "#FDF2F8",
            buttonShape = ButtonShape.PILL,
            cornerRadiusDp = 24,
            cardBorderWidthDp = 0.0f,
            surfaceStyle = SurfaceStyle.TONAL,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_DEEP_OCEAN = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "deep_ocean",
            name = "Deep Ocean",
            mode = ThemeMode.DARK,
            primaryColorHex = "#38BDF8",
            accentColorHex = "#22D3EE",
            surfaceColorHex = "#0C1D30",
            backgroundColorHex = "#06111E",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 18,
            surfaceStyle = SurfaceStyle.GLASS,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_FOREST_MOSS = ThemeConfig(
            direction = DesignDirection.SOFT_MATERIAL,
            presetId = "forest_moss",
            name = "Forest Moss",
            mode = ThemeMode.DARK,
            primaryColorHex = "#34D399",
            accentColorHex = "#A3E635",
            surfaceColorHex = "#11241B",
            backgroundColorHex = "#0A1711",
            buttonShape = ButtonShape.SQUIRCLE,
            cornerRadiusDp = 18,
            surfaceStyle = SurfaceStyle.TONAL,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val PRESET_MATRIX_TERMINAL = ThemeConfig(
            direction = DesignDirection.CLEAN_MONO,
            presetId = "matrix_terminal",
            name = "Matrix Terminal",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#00FF66",
            accentColorHex = "#34D399",
            surfaceColorHex = "#04160A",
            backgroundColorHex = "#000000",
            buttonShape = ButtonShape.SHARP,
            cornerRadiusDp = 4,
            surfaceStyle = SurfaceStyle.NEON_MINIMAL,
            neonBordersEnabled = true,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO,
            fontChoice = FontChoice.VARIABLE
        )

        val PRESET_MIDNIGHT_GOLD = ThemeConfig(
            direction = DesignDirection.AURORA_GLASS,
            presetId = "midnight_gold",
            name = "Midnight Gold",
            mode = ThemeMode.AMOLED,
            primaryColorHex = "#FACC15",
            accentColorHex = "#FB923C",
            surfaceColorHex = "#141208",
            backgroundColorHex = "#000000",
            buttonShape = ButtonShape.ROUNDED,
            cornerRadiusDp = 20,
            surfaceStyle = SurfaceStyle.GLASS,
            fontChoice = FontChoice.VARIABLE,
            monospaceChoice = MonospaceFontChoice.VARIABLE_MONO
        )

        val DEFAULT_THEME = PRESET_AURORA_GLASS

        val BUILT_IN_PRESETS = listOf(
            PRESET_AURORA_GLASS,
            PRESET_CLEAN_MONO,
            PRESET_SOFT_MATERIAL,
            PRESET_EMERALD_CYBER,
            PRESET_OLED_CRIMSON,
            PRESET_CYBER_VIOLET,
            PRESET_MONOCHROME,
            PRESET_NORD_FROST,
            PRESET_SOLARIZED_AMBER,
            PRESET_SUNSET_BLAZE,
            PRESET_SAKURA_BLOSSOM,
            PRESET_DEEP_OCEAN,
            PRESET_FOREST_MOSS,
            PRESET_MATRIX_TERMINAL,
            PRESET_MIDNIGHT_GOLD
        )

        fun getPresetById(presetId: String): ThemeConfig {
            return BUILT_IN_PRESETS.firstOrNull { it.presetId == presetId } ?: DEFAULT_THEME
        }
    }

    val activeTheme: Flow<ThemeConfig> = settingsRepository.themeConfigJson.map { jsonStr ->
        if (jsonStr != null) {
            try {
                json.decodeFromString<ThemeConfig>(jsonStr).migrated().clamped()
            } catch (_: Exception) {
                DEFAULT_THEME
            }
        } else {
            DEFAULT_THEME
        }
    }

    suspend fun setActiveTheme(theme: ThemeConfig) {
        val clamped = theme.clamped()
        settingsRepository.setThemeConfigJson(json.encodeToString(ThemeConfig.serializer(), clamped))
    }

    val customThemes: Flow<List<ThemeConfig>> = themeDao.getAllThemes().map { entities ->
        entities.mapNotNull {
            try {
                json.decodeFromString<ThemeConfig>(it.configJson)
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun saveCustomTheme(name: String, theme: ThemeConfig) {
        val clamped = theme.copy(name = name).clamped()
        val configStr = json.encodeToString(ThemeConfig.serializer(), clamped)
        themeDao.insertTheme(
            ThemeEntity(
                id = clamped.presetId,
                name = name,
                configJson = configStr,
                isPreset = false
            )
        )
    }

    suspend fun deleteCustomTheme(presetId: String) {
        themeDao.deleteThemeById(presetId)
    }
}
