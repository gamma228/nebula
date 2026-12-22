package app.nebula.vpn.ui.theme

import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nebula.vpn.core.model.ButtonShape
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.theme.ContrastGuard
import app.nebula.vpn.data.repository.ThemeRepository

val LocalThemeConfig = compositionLocalOf { ThemeRepository.DEFAULT_THEME }

object NebulaTheme {
    val colors: NebulaColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNebulaColors.current

    val spacing: NebulaSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalNebulaSpacing.current

    val shapes: NebulaShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalNebulaShapes.current

    val motion: NebulaMotion
        @Composable
        @ReadOnlyComposable
        get() = LocalNebulaMotion.current

    val typography: NebulaTypographyTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalNebulaTypography.current

    val icons: NebulaIconTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalNebulaIcons.current
}

fun ThemeConfig.getCardShape(): CornerBasedShape = createNebulaShapes(
    buttonShape = buttonShape,
    cornerRadiusDp = cornerRadiusDp,
    cardCornerRadiusOverride = cardCornerRadiusDp
).card

fun ThemeConfig.getChipShape(): CornerBasedShape = createNebulaShapes(
    buttonShape = buttonShape,
    cornerRadiusDp = cornerRadiusDp,
    chipCornerRadiusOverride = chipCornerRadiusDp
).chip

fun ThemeConfig.getButtonShape(): CornerBasedShape = createNebulaShapes(
    buttonShape = buttonShape,
    cornerRadiusDp = cornerRadiusDp,
    buttonCornerRadiusOverride = buttonCornerRadiusDp
).button

private fun colorToHex6(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format("#%06X", rgb)
}

@Composable
fun NebulaTheme(
    config: ThemeConfig = ThemeRepository.DEFAULT_THEME,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (config.mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val isAmoled = config.mode == ThemeMode.AMOLED ||
        (config.mode == ThemeMode.SYSTEM && isDark && config.presetId == "monochrome")

    val presetRef = if (config.presetId.startsWith("saved_") || config.presetId.startsWith("import_"))
        config else ThemeRepository.getPresetById(config.presetId)

    // Direction-aware surface defaults for Light / Dark / AMOLED
    val (bgHex, surfaceHex, surfaceElevatedHex, surfaceHighHex) = remember(
        config.direction, config.presetId, isDark, isAmoled,
        config.backgroundOverrideHex, config.surfaceOverrideHex, config.backgroundColorHex, config.surfaceColorHex
    ) {
        val (defBg, defSurf, defElev, defHigh) = when {
            isAmoled -> when (config.direction) {
                DesignDirection.AURORA_GLASS -> listOf("#000000", "#0A101B", "#121C2E", "#1A2740")
                DesignDirection.CLEAN_MONO -> listOf("#000000", "#0B0C0F", "#14161C", "#1E212A")
                DesignDirection.SOFT_MATERIAL -> listOf("#000000", "#0F1016", "#1A1B24", "#242632")
            }
            isDark -> when (config.direction) {
                DesignDirection.AURORA_GLASS -> listOf(
                    presetRef.backgroundColorHex.ifEmpty { "#0B111E" },
                    presetRef.surfaceColorHex.ifEmpty { "#131C2E" },
                    "#1B2740",
                    "#22314F"
                )
                DesignDirection.CLEAN_MONO -> listOf(
                    if (config.presetId == "clean_mono") "#0D0E12" else presetRef.backgroundColorHex.ifEmpty { "#0D0E12" },
                    if (config.presetId == "clean_mono") "#15171E" else presetRef.surfaceColorHex.ifEmpty { "#15171E" },
                    "#1E212B",
                    "#282C38"
                )
                DesignDirection.SOFT_MATERIAL -> listOf(
                    if (config.presetId == "soft_material") "#13131A" else presetRef.backgroundColorHex.ifEmpty { "#13131A" },
                    if (config.presetId == "soft_material") "#1C1D26" else presetRef.surfaceColorHex.ifEmpty { "#1C1D26" },
                    "#262834",
                    "#303342"
                )
            }
            else -> when (config.direction) {
                DesignDirection.AURORA_GLASS -> listOf("#F1F5F9", "#FFFFFF", "#E6EEF7", "#DAE5F2")
                DesignDirection.CLEAN_MONO -> listOf("#FAFAFA", "#FFFFFF", "#F0F0F3", "#E4E4E9")
                DesignDirection.SOFT_MATERIAL -> listOf("#F7F5FA", "#FFFFFF", "#EDE9F5", "#E2DCF0")
            }
        }
        val finalBg = if (isAmoled) "#000000" else config.backgroundOverrideHex.ifBlank { defBg }
        val finalSurf = config.surfaceOverrideHex.ifBlank { defSurf }
        listOf(finalBg, finalSurf, defElev, defHigh)
    }

    // Seed resolution (optionally pulled from Android 12+ Material You)
    val dynamicPalette = if (config.dynamicMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val rawPrimaryBase = dynamicPalette?.primary?.let(::colorToHex6)
        ?: config.primaryColorHex.ifEmpty { presetRef.primaryColorHex }
    val rawPrimaryHex = if (
        !isDark &&
        (config.presetId == "clean_mono" || config.presetId == "monochrome") &&
        config.primaryColorHex.equals("#F4F4F5", ignoreCase = true)
    ) {
        "#111827"
    } else {
        rawPrimaryBase
    }
    val rawAccentHex = dynamicPalette?.tertiary?.let(::colorToHex6)
        ?: config.secondaryColorHex.ifEmpty { config.accentColorHex.ifEmpty { presetRef.accentColorHex } }

    val palette = remember(rawPrimaryHex, rawAccentHex, surfaceHex, isDark) {
        ContrastGuard.generateTonalPalette(
            primarySeedHex = rawPrimaryHex,
            accentSeedHex = rawAccentHex,
            surfaceHex = surfaceHex,
            isDark = isDark
        )
    }

    // Tune semantic status colors against elevated surface to maintain crisp contrast in BOTH dark & light modes
    val statusOkHex = remember(surfaceHex, isDark) {
        ContrastGuard.tuneAccentForBackground(if (isDark) "#24E5A9" else "#077A5C", surfaceHex, 4.5).effectiveColorHex
    }
    val statusWarnHex = remember(surfaceHex, isDark) {
        ContrastGuard.tuneAccentForBackground(if (isDark) "#FBBF24" else "#A15C07", surfaceHex, 4.5).effectiveColorHex
    }
    val statusErrHex = remember(surfaceHex, isDark) {
        ContrastGuard.tuneAccentForBackground(if (isDark) "#FB7185" else "#C81E37", surfaceHex, 4.5).effectiveColorHex
    }

    val textPrimaryHex = ContrastGuard.ensureTextContrast(
        foregroundHex = config.textPrimaryOverrideHex.ifBlank { if (isDark) "#F8FAFC" else "#0F172A" },
        backgroundHex = surfaceHex,
        minRatio = 4.5
    ).effectiveColorHex

    val textSecondaryHex = ContrastGuard.tuneAccentForBackground(
        accentHex = if (isDark) "#CBD5E1" else "#334155",
        backgroundHex = surfaceElevatedHex,
        minRatio = 4.5
    ).effectiveColorHex

    val textMutedHex = ContrastGuard.tuneAccentForBackground(
        accentHex = if (isDark) "#94A3B8" else "#526075",
        backgroundHex = surfaceElevatedHex,
        minRatio = 4.5
    ).effectiveColorHex

    val primary = parseColor(palette.primaryHex, EmeraldGreen)
    val onPrimary = parseColor(palette.onPrimaryHex, Color.Black)
    val primaryContainer = parseColor(palette.primaryContainerHex, primary.copy(alpha = 0.16f))
    val onPrimaryContainer = parseColor(palette.onPrimaryContainerHex, primary)
    val accent = parseColor(palette.secondaryHex, MintTeal)
    val onSecondary = parseColor(palette.onSecondaryHex, Color.Black)
    val secondaryContainer = parseColor(palette.secondaryContainerHex, accent.copy(alpha = 0.16f))
    val onSecondaryContainer = parseColor(palette.onSecondaryContainerHex, accent)

    val background = parseColor(bgHex, Color.Black)
    val surface = parseColor(surfaceHex, Color(0xFF131C2E))
    val surfaceElevated = parseColor(surfaceElevatedHex, Color(0xFF1B2740))
    val surfaceContainerHigh = parseColor(surfaceHighHex, surfaceElevated)
    val surfaceSubtle = Color(android.graphics.Color.parseColor(ContrastGuard.blendHex(surfaceHex, bgHex, 0.55)))

    val textPrimary = parseColor(textPrimaryHex, Color.White)
    val textSecondary = parseColor(textSecondaryHex, Color(0xFFCBD5E1))
    val textMuted = parseColor(textMutedHex, Color(0xFF94A3B8))

    val statusOk = parseColor(statusOkHex, StatusGreen)
    val statusWarning = parseColor(statusWarnHex, StatusYellow)
    val statusError = parseColor(statusErrHex, StatusRed)

    val onStatusOk = parseColor(ContrastGuard.ensureTextContrast("#FFFFFF", statusOkHex, 4.5).effectiveColorHex, Color.Black)
    val onStatusWarning = parseColor(ContrastGuard.ensureTextContrast("#FFFFFF", statusWarnHex, 4.5).effectiveColorHex, Color.Black)
    val onStatusError = parseColor(ContrastGuard.ensureTextContrast("#FFFFFF", statusErrHex, 4.5).effectiveColorHex, Color.White)

    // Ensure distinct DL vs UL colors (chartUpload avoids hue collision with green chartDownload)
    val chartDownload = statusOk
    val chartUpload = remember(chartDownload, accent, isDark, config.direction) {
        if (config.direction == DesignDirection.CLEAN_MONO) {
            if (isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280)
        } else {
            val rgbDiff = kotlin.math.abs(accent.red - chartDownload.red) +
                kotlin.math.abs(accent.green - chartDownload.green) +
                kotlin.math.abs(accent.blue - chartDownload.blue)
            val hueLooksGreenOrTeal = accent.green > accent.red * 1.1f && accent.blue <= accent.green * 1.05f
            if (rgbDiff < 0.45f || hueLooksGreenOrTeal || config.direction == DesignDirection.SOFT_MATERIAL) {
                if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
            } else {
                accent
            }
        }
    }

    val effectiveSurfaceStyle = if (config.liteUiMode && config.surfaceStyle == SurfaceStyle.GLASS) {
        SurfaceStyle.TONAL
    } else {
        config.surfaceStyle
    }

    val surfaceGlass = when (effectiveSurfaceStyle) {
        SurfaceStyle.GLASS -> surface.copy(alpha = config.glassContainerAlpha.coerceIn(0.60f, 0.96f))
        SurfaceStyle.TONAL -> surfaceElevated
        else -> surface
    }

    val borderSubtle = when {
        config.neonBordersEnabled || effectiveSurfaceStyle == SurfaceStyle.NEON_MINIMAL ->
            primary.copy(alpha = if (isDark) 0.45f else 0.35f)
        config.direction == DesignDirection.SOFT_MATERIAL && config.cardBorderWidthDp == 0f ->
            Color.Transparent
        isAmoled -> Color(0x2BFFFFFF)
        isDark -> when (config.direction) {
            DesignDirection.AURORA_GLASS -> Color(0x1EFFFFFF)
            DesignDirection.CLEAN_MONO -> Color(0xFF2B2E3B)
            DesignDirection.SOFT_MATERIAL -> Color(0x18FFFFFF)
        }
        else -> Color(0xFFE2E8F0)
    }

    val borderStrong = if (isDark) Color(0x38FFFFFF) else Color(0xFFCBD5E1)

    val glowColor = if (config.direction == DesignDirection.CLEAN_MONO && config.connectControlGlowIntensity == 0f) {
        Color.Transparent
    } else {
        primary
    }

    val nebulaColors = NebulaColors(
        direction = config.direction,
        surfaceStyle = effectiveSurfaceStyle,
        background = background,
        surface = surface,
        surfaceElevated = surfaceElevated,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceSubtle = surfaceSubtle,
        surfaceGlass = surfaceGlass,
        glassHighlight = if (isDark) Color(0x22FFFFFF) else Color(0x88FFFFFF),
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = accent,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        accent = accent,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textMuted = textMuted,
        statusOk = statusOk,
        onStatusOk = onStatusOk,
        statusOkContainer = statusOk.copy(alpha = if (isDark) 0.16f else 0.12f),
        statusWarning = statusWarning,
        onStatusWarning = onStatusWarning,
        statusWarningContainer = statusWarning.copy(alpha = if (isDark) 0.18f else 0.12f),
        statusError = statusError,
        onStatusError = onStatusError,
        statusErrorContainer = statusError.copy(alpha = if (isDark) 0.18f else 0.12f),
        connDisconnected = textMuted,
        connConnecting = if (config.direction == DesignDirection.CLEAN_MONO) textPrimary else accent,
        connConnected = config.connectedButtonHex?.let { parseColor(it, primary) } ?: primary,
        connDegraded = statusWarning,
        connError = statusError,
        chartDownload = chartDownload,
        chartUpload = chartUpload,
        borderSubtle = borderSubtle,
        borderStrong = borderStrong,
        borderActive = primary,
        scrim = if (isDark) Color(0xCC04070F) else Color(0x990F172A),
        orbGlow = glowColor,
        orbRingSecondary = accent,
        isDark = isDark,
        isAmoled = isAmoled
    )

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = nebulaColors.primary,
            onPrimary = nebulaColors.onPrimary,
            primaryContainer = nebulaColors.primaryContainer,
            onPrimaryContainer = nebulaColors.onPrimaryContainer,
            secondary = nebulaColors.secondary,
            onSecondary = nebulaColors.onSecondary,
            secondaryContainer = nebulaColors.secondaryContainer,
            onSecondaryContainer = nebulaColors.onSecondaryContainer,
            background = nebulaColors.background,
            surface = nebulaColors.surface,
            surfaceVariant = nebulaColors.surfaceElevated,
            onBackground = nebulaColors.textPrimary,
            onSurface = nebulaColors.textPrimary,
            onSurfaceVariant = nebulaColors.textSecondary,
            error = nebulaColors.statusError,
            onError = nebulaColors.onStatusError,
            outline = nebulaColors.borderSubtle
        )
    } else {
        lightColorScheme(
            primary = nebulaColors.primary,
            onPrimary = nebulaColors.onPrimary,
            primaryContainer = nebulaColors.primaryContainer,
            onPrimaryContainer = nebulaColors.onPrimaryContainer,
            secondary = nebulaColors.secondary,
            onSecondary = nebulaColors.onSecondary,
            secondaryContainer = nebulaColors.secondaryContainer,
            onSecondaryContainer = nebulaColors.onSecondaryContainer,
            background = nebulaColors.background,
            surface = nebulaColors.surface,
            surfaceVariant = nebulaColors.surfaceElevated,
            onBackground = nebulaColors.textPrimary,
            onSurface = nebulaColors.textPrimary,
            onSurfaceVariant = nebulaColors.textSecondary,
            error = nebulaColors.statusError,
            onError = nebulaColors.onStatusError,
            outline = nebulaColors.borderSubtle
        )
    }

    var customFontRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(config.fontChoice, config.customFontUri) {
        val uri = config.customFontUri
        if (config.fontChoice == app.nebula.vpn.core.model.FontChoice.CUSTOM && !uri.isNullOrBlank()) {
            FontLoader.ensureCustomFontLoaded(context, uri)
            customFontRevision++
        }
    }
    val customFontFamily = remember(config.fontChoice, config.customFontUri, customFontRevision) {
        FontLoader.resolveFontFamily(
            context = context,
            choice = config.fontChoice,
            customFontUri = config.customFontUri
        )
    }
    val customMonoFamily = remember(config.monospaceChoice) {
        FontLoader.resolveMonospaceFamily(config.monospaceChoice)
    }

    val sysDensity = androidx.compose.ui.platform.LocalDensity.current
    val combinedFontScale = (sysDensity.fontScale * config.fontScale).coerceIn(0.85f, 1.55f)
    val effectiveThemeFontScale = (combinedFontScale / sysDensity.fontScale.coerceAtLeast(0.5f)).coerceIn(0.55f, 1.50f)

    val typographyTokens = createNebulaTypography(
        fontScale = effectiveThemeFontScale,
        fontFamily = customFontFamily,
        monospaceFamily = customMonoFamily,
        letterSpacingMultiplier = config.letterSpacingMultiplier,
        lineSpacingMultiplier = config.lineSpacingMultiplier,
        fontWeightOffset = config.fontWeightOffset
    )

    val shapes = createNebulaShapes(
        buttonShape = config.buttonShape,
        cornerRadiusDp = config.cornerRadiusDp,
        cardBorderWidthDp = config.cardBorderWidthDp,
        neonBordersEnabled = config.neonBordersEnabled,
        cardCornerRadiusOverride = config.cardCornerRadiusDp,
        buttonCornerRadiusOverride = config.buttonCornerRadiusDp,
        chipCornerRadiusOverride = config.chipCornerRadiusDp,
        cardElevationDp = config.cardElevationDp
    )

    val spacing = createNebulaSpacing(
        density = config.density,
        uiScale = config.uiScale
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    var sysRemoveAnim by remember(context) { mutableStateOf(isSystemRemoveAnimationsEnabled(context)) }
    var isLifecycleResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isScreenInteractive by remember(context) {
        val pm = context.getSystemService(PowerManager::class.java)
        mutableStateOf(pm?.isInteractive != false)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            isLifecycleResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> false
                else -> lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            }
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                sysRemoveAnim = isSystemRemoveAnimationsEnabled(context)
                val pm = context.getSystemService(PowerManager::class.java)
                isScreenInteractive = pm?.isInteractive != false
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                val pm = context.getSystemService(PowerManager::class.java)
                isScreenInteractive = pm?.isInteractive != false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Pause all ambient GPU animations immediately on ON_PAUSE/screen-off for zero background battery drain.
    val motion = createNebulaMotion(
        durationMultiplier = config.motionDurationMultiplier,
        reduceMotion = config.reduceMotion || config.liteUiMode,
        motionMode = config.motionMode,
        systemRemoveAnimations = sysRemoveAnim
    )
    val ambientAnimationsActive = !motion.isOff &&
        motion.durationAmbientPulse > 0 &&
        !config.liteUiMode &&
        isLifecycleResumed &&
        isScreenInteractive

    val icons = createNebulaIcons(style = config.iconStyle, scale = config.iconScale)

    CompositionLocalProvider(
        LocalThemeConfig provides config,
        LocalNebulaColors provides nebulaColors,
        LocalNebulaSpacing provides spacing,
        LocalNebulaShapes provides shapes,
        LocalNebulaMotion provides motion,
        LocalReduceMotion provides motion.isReduced,
        LocalAmbientAnimationsActive provides ambientAnimationsActive,
        LocalNebulaTypography provides typographyTokens,
        LocalNebulaIcons provides icons
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = Shapes(
                small = shapes.chip,
                medium = shapes.card,
                large = shapes.dialog
            ),
            typography = typographyTokens.toMaterial3(),
            content = content
        )
    }
}

fun parseColor(hex: String, default: Color): Color {
    return try {
        val clean = hex.removePrefix("#").trim()
        val longVal = clean.toLong(16)
        when (clean.length) {
            6 -> Color(0xFF000000 or longVal)
            8 -> Color(longVal)
            else -> default
        }
    } catch (_: Exception) {
        default
    }
}
