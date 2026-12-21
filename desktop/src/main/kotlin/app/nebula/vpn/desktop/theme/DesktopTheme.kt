package app.nebula.vpn.desktop.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeMode

enum class DesktopThemePreset(
    val id: String,
    val displayNameKey: String,
    val primaryHex: String,
    val accentHex: String
) {
    EMERALD_CYBER("emerald_cyber", "preset_emerald", "#00D084", "#06B6D4"),
    OLED_CRIMSON("oled_crimson", "preset_crimson", "#FF3366", "#FF7597"),
    CYBER_VIOLET("cyber_violet", "preset_violet", "#A855F7", "#EC4899"),
    NORDIC_FROST("nordic_frost", "preset_frost", "#00E5FF", "#3B82F6"),
    SOLAR_AMBER("solar_amber", "preset_amber", "#F59E0B", "#EF4444"),
    MONOCHROME("monochrome_titanium", "preset_titanium", "#E2E8F0", "#94A3B8"),
    CUSTOM("custom", "preset_custom", "#00D084", "#8A2BE2");

    companion object {
        fun fromId(id: String): DesktopThemePreset {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: EMERALD_CYBER
        }
    }
}

data class DesktopSurfaceTokens(
    val cardBackground: Color,
    val elevatedCardBackground: Color,
    val cardBorder: Color,
    val sidebarBackground: Color,
    val success: Color,
    val warning: Color,
    val isDark: Boolean,
    val surfaceStyle: SurfaceStyle
)

val LocalDesktopSurfaceTokens = staticCompositionLocalOf {
    DesktopSurfaceTokens(
        cardBackground = Color(0xFF111827),
        elevatedCardBackground = Color(0xFF192336),
        cardBorder = Color(0x18FFFFFF),
        sidebarBackground = Color(0xFF0C1220),
        success = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
        isDark = true,
        surfaceStyle = SurfaceStyle.GLASS
    )
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF00D084)): Color {
    val clean = hex.removePrefix("#").trim()
    return try {
        when (clean.length) {
            6 -> Color(clean.toLong(16) or 0xFF000000L)
            8 -> Color(clean.toLong(16))
            3 -> {
                val r = clean[0].toString().repeat(2)
                val g = clean[1].toString().repeat(2)
                val b = clean[2].toString().repeat(2)
                Color("$r$g$b".toLong(16) or 0xFF000000L)
            }
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

private fun bestOnColor(bg: Color): Color {
    val whiteContrast = PaletteGenerator.calculateContrast(Color.White, bg)
    val darkText = Color(0xFF090D16)
    val darkContrast = PaletteGenerator.calculateContrast(darkText, bg)
    return if (darkContrast >= whiteContrast) {
        PaletteGenerator.ensureContrast(darkText, bg, 4.5f)
    } else {
        PaletteGenerator.ensureContrast(Color.White, bg, 4.5f)
    }
}

fun buildColorScheme(
    mode: ThemeMode,
    preset: DesktopThemePreset,
    customAccentHex: String
): ColorScheme {
    val rawPrimary = if (preset == DesktopThemePreset.CUSTOM) {
        parseHexColor(customAccentHex, Color(0xFF00D084))
    } else {
        parseHexColor(preset.primaryHex)
    }
    val secondary = parseHexColor(preset.accentHex)

    return when (mode) {
        ThemeMode.LIGHT -> {
            val bg = Color(0xFFF8FAFC)
            val surface = Color(0xFFFFFFFF)
            val surfaceVariant = Color(0xFFEEF2F6)
            val primary = PaletteGenerator.ensureContrast(rawPrimary, surface, 4.5f)
            val onPrimary = bestOnColor(primary)
            val readableSecondary = PaletteGenerator.ensureContrast(secondary, surface, 4.5f)
            val onBg = Color(0xFF0F172A)
            val onSurface = Color(0xFF0F172A)
            val onSurfaceVariant = Color(0xFF475569)
            lightColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primary.copy(alpha = 0.14f),
                onPrimaryContainer = PaletteGenerator.ensureContrast(primary, bg, 4.5f),
                secondary = readableSecondary,
                onSecondary = bestOnColor(readableSecondary),
                background = bg,
                onBackground = onBg,
                surface = surface,
                onSurface = onSurface,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                outline = Color(0xFFCBD5E1),
                outlineVariant = Color(0xFFE2E8F0),
                error = Color(0xFFDC2626),
                onError = Color.White,
                errorContainer = Color(0xFFFEE2E2),
                onErrorContainer = Color(0xFF991B1B)
            )
        }

        ThemeMode.AMOLED -> {
            val bg = Color(0xFF000000)
            val surface = Color(0xFF0E1015)
            val surfaceVariant = Color(0xFF1A1E27)
            val primary = PaletteGenerator.ensureContrast(rawPrimary, surface, 4.5f)
            val onPrimary = bestOnColor(primary)
            val readableSecondary = PaletteGenerator.ensureContrast(secondary, surface, 4.5f)
            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primary.copy(alpha = 0.18f),
                onPrimaryContainer = PaletteGenerator.ensureContrast(primary, surface, 4.5f),
                secondary = readableSecondary,
                onSecondary = bestOnColor(readableSecondary),
                background = bg,
                onBackground = Color(0xFFF8FAFC),
                surface = surface,
                onSurface = Color(0xFFF8FAFC),
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = Color(0xFFA7B3C6),
                outline = Color(0xFF333C4D),
                outlineVariant = Color(0x26FFFFFF),
                error = Color(0xFFFF5C6C),
                onError = Color(0xFF280005),
                errorContainer = Color(0xFF3B1018),
                onErrorContainer = Color(0xFFFFD6DB)
            )
        }

        ThemeMode.DARK, ThemeMode.SYSTEM -> {
            val (bg, surface, surfaceVariant, onSurfaceVariant) = when (preset) {
                DesktopThemePreset.OLED_CRIMSON -> QuadColor(
                    Color(0xFF09070B),
                    Color(0xFF131018),
                    Color(0xFF1F1926),
                    Color(0xFFB5A9BE)
                )
                DesktopThemePreset.CYBER_VIOLET -> QuadColor(
                    Color(0xFF0C0A16),
                    Color(0xFF151226),
                    Color(0xFF221C3A),
                    Color(0xFFB8A9E3)
                )
                DesktopThemePreset.NORDIC_FROST -> QuadColor(
                    Color(0xFF070F1C),
                    Color(0xFF0F1B30),
                    Color(0xFF192B47),
                    Color(0xFF9AC5E8)
                )
                DesktopThemePreset.SOLAR_AMBER -> QuadColor(
                    Color(0xFF120F0A),
                    Color(0xFF1C1710),
                    Color(0xFF2B2318),
                    Color(0xFFD6C098)
                )
                DesktopThemePreset.MONOCHROME -> QuadColor(
                    Color(0xFF0D0F12),
                    Color(0xFF171A20),
                    Color(0xFF242933),
                    Color(0xFFA5B0C2)
                )
                else -> QuadColor(
                    Color(0xFF080F19),
                    Color(0xFF111C2B),
                    Color(0xFF1B2A3D),
                    Color(0xFFACBBD0)
                )
            }
            val primary = PaletteGenerator.ensureContrast(rawPrimary, surface, 4.5f)
            val onPrimary = bestOnColor(primary)
            val readableSecondary = PaletteGenerator.ensureContrast(secondary, surface, 4.5f)
            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primary.copy(alpha = 0.18f),
                onPrimaryContainer = PaletteGenerator.ensureContrast(primary, surface, 4.5f),
                secondary = readableSecondary,
                onSecondary = bestOnColor(readableSecondary),
                background = bg,
                onBackground = Color(0xFFF8FAFC),
                surface = surface,
                onSurface = Color(0xFFF1F5F9),
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                outline = Color(0xFF39465E),
                outlineVariant = Color(0x20FFFFFF),
                error = Color(0xFFFF5C6C),
                onError = Color(0xFF280005),
                errorContainer = Color(0xFF3D131D),
                onErrorContainer = Color(0xFFFFD8DF)
            )
        }
    }
}

private data class QuadColor(
    val bg: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color
)

@Composable
fun DesktopTheme(
    mode: ThemeMode = ThemeMode.DARK,
    preset: DesktopThemePreset = DesktopThemePreset.EMERALD_CYBER,
    customAccentHex: String = "#00D084",
    surfaceStyle: SurfaceStyle = SurfaceStyle.GLASS,
    hasWallpaper: Boolean = false,
    content: @Composable () -> Unit
) {
    val effectiveMode = if (mode == ThemeMode.SYSTEM) {
        if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT
    } else mode

    val colors = buildColorScheme(effectiveMode, preset, customAccentHex)
    val isDark = effectiveMode != ThemeMode.LIGHT

    val cardAlpha = when {
        hasWallpaper && surfaceStyle == SurfaceStyle.GLASS -> if (isDark) 0.78f else 0.86f
        hasWallpaper -> if (isDark) 0.90f else 0.94f
        surfaceStyle == SurfaceStyle.GLASS -> if (isDark) 0.92f else 0.97f
        surfaceStyle == SurfaceStyle.OUTLINED -> if (isDark) 0.45f else 0.70f
        else -> 1.0f
    }

    val tokens = DesktopSurfaceTokens(
        cardBackground = colors.surface.copy(alpha = cardAlpha),
        elevatedCardBackground = colors.surfaceVariant.copy(alpha = if (hasWallpaper) 0.86f else 0.95f),
        cardBorder = when (surfaceStyle) {
            SurfaceStyle.OUTLINED -> colors.primary.copy(alpha = if (isDark) 0.42f else 0.32f)
            SurfaceStyle.GLASS -> if (isDark) Color(0x19FFFFFF) else Color(0x240F172A)
            else -> if (isDark) Color(0x14FFFFFF) else Color(0x1A0F172A)
        },
        sidebarBackground = if (hasWallpaper) {
            colors.surface.copy(alpha = if (isDark) 0.82f else 0.90f)
        } else {
            colors.surface
        },
        success = if (isDark) Color(0xFF10B981) else Color(0xFF04724E),
        warning = if (isDark) Color(0xFFF59E0B) else Color(0xFF935600),
        isDark = isDark,
        surfaceStyle = surfaceStyle
    )

    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onBackground,
            LocalDesktopSurfaceTokens provides tokens,
            content = content
        )
    }
}
