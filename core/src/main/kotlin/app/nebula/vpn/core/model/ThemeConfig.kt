package app.nebula.vpn.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class DesignDirection {
    AURORA_GLASS,
    CLEAN_MONO,
    SOFT_MATERIAL
}

@Serializable
enum class ThemeMode {
    LIGHT,
    DARK,
    AMOLED,
    SYSTEM
}

@Serializable
enum class ButtonShape {
    PILL,
    ROUNDED,
    SQUIRCLE,
    SHARP
}

@Serializable
enum class BackgroundType {
    SOLID,
    GRADIENT,
    USER_IMAGE
}

@Serializable
enum class SurfaceStyle {
    SOLID,
    TONAL,
    GLASS,
    OUTLINED,
    NEON_MINIMAL
}

@Serializable
enum class ConnectControlStyle {
    CLASSIC_ORB,
    ROUND_BUTTON,
    SQUIRCLE,
    PILL_TOGGLE,
    MINIMAL_SWITCH
}

@Serializable
enum class CardDensity {
    COMPACT,
    COMFORTABLE,
    SPACIOUS
}

@Serializable
enum class FontChoice {
    SYSTEM,
    VARIABLE,
    CUSTOM
}

@Serializable
enum class MonospaceFontChoice {
    DEFAULT,
    VARIABLE_MONO
}

@Serializable
enum class IconStyle {
    ROUNDED,
    OUTLINED,
    FILLED,
    SHARP
}

@Serializable
enum class NavigationStyle {
    CLASSIC,
    FLOATING_PILL,
    ICON_ONLY
}

@Serializable
enum class HomeLayoutPreset {
    MINIMAL,
    CLASSIC,
    DASHBOARD
}

@Serializable
data class ListDetailsConfig(
    val showPing: Boolean = true,
    val showProtocol: Boolean = true,
    val showCountryFlag: Boolean = true,
    val showSubscriptionName: Boolean = true,
    val showSecurityBadges: Boolean = true,
    val latencyColorCoding: Boolean = true,
    val flagStyle: String = "EMOJI"
)

@Serializable
data class ThemeConfig(
    val version: Int = 2,
    val direction: DesignDirection = DesignDirection.AURORA_GLASS,
    val presetId: String = "emerald_cyber",
    val name: String = "Cyber Emerald",
    val mode: ThemeMode = ThemeMode.AMOLED,
    val primaryColorHex: String = "#00D084",   // Soft Emerald
    val accentColorHex: String = "#06B6D4",    // Cool Mint Cyan
    val secondaryColorHex: String = "",
    val surfaceColorHex: String = "#090E14",   // Dark Obsidian Slate
    val backgroundColorHex: String = "#000000", // Pure OLED Dark
    val cardBorderColorHex: String = "#2BFFFFFF",
    val backgroundOverrideHex: String = "",
    val surfaceOverrideHex: String = "",
    val textPrimaryOverrideHex: String = "",
    val dynamicMaterialYou: Boolean = false,
    val wallpaperPaletteExtract: Boolean = false,
    val recentColors: List<String> = emptyList(),
    val favoriteColors: List<String> = emptyList(),
    val cardElevationDp: Int = 0,
    val cardBorderWidthDp: Float = 1.0f,
    val cornerRadiusDp: Int = 16,
    val cardCornerRadiusDp: Int? = null,
    val buttonCornerRadiusDp: Int? = null,
    val chipCornerRadiusDp: Int? = null,
    val buttonShape: ButtonShape = ButtonShape.SQUIRCLE,
    val neonBordersEnabled: Boolean = false,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.SOLID,
    val glassBlurRadius: Int = 0,
    val glassContainerAlpha: Float = 0.85f,
    val glassBlurEnabled: Boolean = true,
    val liteUiMode: Boolean = false,
    val density: CardDensity = CardDensity.COMFORTABLE,
    val uiScale: Float = 1.0f,
    val fontScale: Float = 1.0f,
    val fontChoice: FontChoice = FontChoice.SYSTEM,
    val fontWeightOffset: Int = 0,
    val customFontUri: String? = null,
    val customFontName: String? = null,
    val monospaceChoice: MonospaceFontChoice = MonospaceFontChoice.DEFAULT,
    val letterSpacingMultiplier: Float = 1.0f,
    val lineSpacingMultiplier: Float = 1.0f,
    val iconStyle: IconStyle = IconStyle.ROUNDED,
    val iconScale: Float = 1.0f,
    val launcherIconAlias: String = "DEFAULT",
    val motionMode: String = "FULL", // FULL, REDUCED, OFF
    val reduceMotion: Boolean = false,
    val motionDurationMultiplier: Float = 1.0f,
    val hapticFeedbackEnabled: Boolean = true,
    val connectControlStyle: ConnectControlStyle = ConnectControlStyle.CLASSIC_ORB,
    val connectControlScale: Float = 1.0f,
    val connectControlGlowIntensity: Float = 1.0f,
    val connectRingStyle: String = "ORBIT",
    val connectGlowStyle: String = "CORONA",
    val connectShowLabel: Boolean = false,
    val connectAnimationStyle: String = "BREATHE",
    val connectAnimationSpeed: Float = 1.0f,
    val homeLayoutPreset: HomeLayoutPreset = HomeLayoutPreset.CLASSIC,
    val homeModuleOrder: List<String> = listOf(
        "CONNECT_CONTROL",
        "SERVER_CARD",
        "TELEMETRY_HEADER",
        "BANDWIDTH_CHART",
        "SUBSCRIPTION_CARD",
        "QUICK_ACTIONS",
        "IP_INFO"
    ),
    val homeModuleVisibility: Map<String, Boolean> = emptyMap(),
    val homeModuleSizes: Map<String, String> = emptyMap(),
    val navigationStyle: NavigationStyle = NavigationStyle.CLASSIC,
    val navLabelsEnabled: Boolean = true,
    val navIndicatorStyle: String = "PILL",
    val navigationTabOrder: List<String> = listOf(
        "HOME",
        "SERVERS",
        "ROUTING",
        "TOOLS",
        "SETTINGS"
    ),
    val navigationTabVisibility: Map<String, Boolean> = emptyMap(),
    val serverListDetails: ListDetailsConfig = ListDetailsConfig(),
    val serverListSort: String = "DEFAULT",
    val backgroundType: BackgroundType = BackgroundType.SOLID,
    val backgroundImageUri: String? = null,
    val backgroundFitMode: String = "CROP",
    val backgroundBlurRadius: Int = 0,
    val backgroundDimAlpha: Float = 0.3f,
    val backgroundOpacity: Float = 1.0f,
    val backgroundParallax: Boolean = false,
    val scenery: Scenery = Scenery.FLOW,
    val connectedButtonHex: String? = null,
    val connectedStatusHex: String? = null,
    val backgroundAnimated: Boolean = false
) {
    /**
     * Clamps and normalizes numeric properties into safe, usable bounds.
     * Guarantees essential invariants:
     * 1. Home and Settings navigation tabs can never be hidden.
     * 2. Connect control can never be removed from home screen.
     */
    fun clamped(): ThemeConfig {
        val safeUiScale = uiScale.coerceIn(0.85f, 1.30f)
        val safeFontScale = fontScale.coerceIn(0.85f, 1.50f)
        val safeConnectScale = connectControlScale.coerceIn(0.70f, 1.40f)
        val safeGlow = connectControlGlowIntensity.coerceIn(0.0f, 2.0f)
        val safeCornerRadius = cornerRadiusDp.coerceIn(0, 32)
        val safeCardCorner = cardCornerRadiusDp?.coerceIn(0, 32)
        val safeButtonCorner = buttonCornerRadiusDp?.coerceIn(0, 32)
        val safeChipCorner = chipCornerRadiusDp?.coerceIn(0, 32)
        val safeBorderWidth = cardBorderWidthDp.coerceIn(0.0f, 3.0f)
        val safeElevation = cardElevationDp.coerceIn(0, 16)
        val safeGlassAlpha = glassContainerAlpha.coerceIn(0.10f, 1.0f)
        val safeGlassBlur = glassBlurRadius.coerceIn(0, 25)
        val safeBgBlur = backgroundBlurRadius.coerceIn(0, 25)
        val safeBgDim = backgroundDimAlpha.coerceIn(0.0f, 0.95f)
        val safeBgOpacity = backgroundOpacity.coerceIn(0.10f, 1.0f)
        val safeMotionMultiplier = motionDurationMultiplier.coerceIn(0.5f, 1.5f)
        val safeConnectAnimSpeed = connectAnimationSpeed.coerceIn(0.5f, 2.0f)
        val safeIconScale = iconScale.coerceIn(0.85f, 1.25f)
        val safeLetterSpacing = letterSpacingMultiplier.coerceIn(0.7f, 1.5f)
        val safeLineSpacing = lineSpacingMultiplier.coerceIn(0.8f, 1.5f)
        val safeWeightOffset = fontWeightOffset.coerceIn(-100, 200)

        // Ensure "CONNECT_CONTROL" is present in home module order
        val safeHomeOrder = if ("CONNECT_CONTROL" in homeModuleOrder) {
            homeModuleOrder.distinct()
        } else {
            (listOf("CONNECT_CONTROL") + homeModuleOrder).distinct()
        }

        // Ensure "CONNECT_CONTROL" cannot be set to false in visibility map
        val safeHomeVisibility = homeModuleVisibility.toMutableMap().apply {
            put("CONNECT_CONTROL", true)
        }

        // Ensure "HOME" and "SETTINGS" are always in navigation tab order
        val cleanNavOrder = navigationTabOrder.distinct().toMutableList()
        if ("HOME" !in cleanNavOrder) cleanNavOrder.add(0, "HOME")
        if ("SETTINGS" !in cleanNavOrder) cleanNavOrder.add("SETTINGS")

        // Ensure "HOME" and "SETTINGS" can never be hidden
        val safeNavVisibility = navigationTabVisibility.toMutableMap().apply {
            put("HOME", true)
            put("SETTINGS", true)
        }

        val normalizedMotionMode = when (motionMode.uppercase()) {
            "REDUCED", "OFF" -> motionMode.uppercase()
            else -> if (reduceMotion) "REDUCED" else "FULL"
        }

        return copy(
            uiScale = safeUiScale,
            fontScale = safeFontScale,
            fontWeightOffset = safeWeightOffset,
            connectControlScale = safeConnectScale,
            connectControlGlowIntensity = safeGlow,
            connectAnimationSpeed = safeConnectAnimSpeed,
            cornerRadiusDp = safeCornerRadius,
            cardCornerRadiusDp = safeCardCorner,
            buttonCornerRadiusDp = safeButtonCorner,
            chipCornerRadiusDp = safeChipCorner,
            cardBorderWidthDp = safeBorderWidth,
            cardElevationDp = safeElevation,
            glassContainerAlpha = safeGlassAlpha,
            glassBlurRadius = safeGlassBlur,
            backgroundBlurRadius = safeBgBlur,
            backgroundDimAlpha = safeBgDim,
            backgroundOpacity = safeBgOpacity,
            motionMode = normalizedMotionMode,
            motionDurationMultiplier = safeMotionMultiplier,
            iconScale = safeIconScale,
            letterSpacingMultiplier = safeLetterSpacing,
            lineSpacingMultiplier = safeLineSpacing,
            homeModuleOrder = safeHomeOrder,
            homeModuleVisibility = safeHomeVisibility,
            navigationTabOrder = cleanNavOrder,
            navigationTabVisibility = safeNavVisibility,
            recentColors = recentColors.distinct().take(12),
            favoriteColors = favoriteColors.distinct().take(16)
        )
    }

    fun isHomeModuleVisible(moduleKey: String): Boolean {
        if (moduleKey == "CONNECT_CONTROL") return true
        return homeModuleVisibility[moduleKey] ?: when (homeLayoutPreset) {
            HomeLayoutPreset.MINIMAL -> moduleKey in setOf("CONNECT_CONTROL", "SERVER_CARD")
            HomeLayoutPreset.CLASSIC -> moduleKey in setOf(
                "TELEMETRY_HEADER",
                "CONNECT_CONTROL",
                "BANDWIDTH_CHART",
                "SERVER_CARD",
                "SUBSCRIPTION_CARD"
            )
            HomeLayoutPreset.DASHBOARD -> true
        }
    }

    fun isNavTabVisible(tabKey: String): Boolean {
        if (tabKey == "HOME" || tabKey == "SETTINGS") return true
        return navigationTabVisibility[tabKey] ?: true
    }

    /**
     * Migrates persisted v1 configs cleanly to v2 without discarding user preferences
     * (preserves colors, mode, wallpaper URI, scales, and custom font paths).
     */
    fun migrated(): ThemeConfig {
        val migratedDirection = if (version < 2) {
            when (presetId) {
                "monochrome", "matrix_terminal" -> DesignDirection.CLEAN_MONO
                "nord_frost", "sakura_blossom", "forest_moss" -> DesignDirection.SOFT_MATERIAL
                else -> direction
            }
        } else {
            direction
        }
        val migratedSurface = if (version < 2 && surfaceStyle == SurfaceStyle.SOLID && migratedDirection == DesignDirection.AURORA_GLASS) {
            SurfaceStyle.GLASS
        } else {
            surfaceStyle
        }
        return copy(
            version = 2,
            // Only replace the untouched legacy layout. Preserve user-arranged widgets.
            homeModuleOrder = if (homeModuleOrder == listOf("TELEMETRY_HEADER", "CONNECT_CONTROL",
                    "QUICK_ACTIONS", "BANDWIDTH_CHART", "SERVER_CARD", "SUBSCRIPTION_CARD", "IP_INFO")
                && homeModuleVisibility.isEmpty() && homeModuleSizes.isEmpty()
            ) ThemeConfig().homeModuleOrder else homeModuleOrder,
            direction = migratedDirection,
            surfaceStyle = migratedSurface
        ).clamped()
    }
}

@Serializable
data class NebulaThemePackage(
    val format: String = "nebulatheme",
    val formatVersion: Int = 2,
    val author: String = "Nebula User",
    val createdAt: Long = 0L,
    val config: ThemeConfig,
    val embeddedWallpaperBase64: String? = null
)

@Serializable
enum class Scenery { FLOW, GRADIENT, GLOW, MESH, SILK, SPACE, SAKURA, SNOW, MATRIX, PLAIN }
