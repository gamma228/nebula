package app.nebula.vpn.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class NebulaTypographyTokens(
    val displayLarge: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    val displayMedium: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp
    ),
    val titleLarge: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    val titleMedium: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    val titleSmall: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val bodyLarge: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    val bodyMedium: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    val bodySmall: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    val labelLarge: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    val labelMedium: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    val labelSmall: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    val telemetryValue: TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    val telemetryMono: TextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    val logMonospace: TextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontFeatureSettings = "tnum"
    ),
    val fontScale: Float = 1.0f
)

private fun applyWeightOffset(base: FontWeight, offset: Int): FontWeight {
    if (offset == 0) return base
    val target = (base.weight + offset).coerceIn(300, 800)
    return FontWeight(target)
}

fun createNebulaTypography(
    fontScale: Float = 1.0f,
    fontFamily: FontFamily = FontFamily.Default,
    letterSpacingMultiplier: Float = 1.0f,
    lineSpacingMultiplier: Float = 1.0f,
    monospaceFamily: FontFamily = FontFamily.Monospace,
    fontWeightOffset: Int = 0
): NebulaTypographyTokens {
    val scale = fontScale.coerceIn(0.85f, 1.50f)
    val lsMul = letterSpacingMultiplier.coerceIn(0.7f, 1.5f)
    val lhMul = lineSpacingMultiplier.coerceIn(0.8f, 1.5f)

    return NebulaTypographyTokens(
        displayLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Bold, fontWeightOffset),
            fontSize = (32 * scale).sp,
            lineHeight = (40 * scale * lhMul).sp,
            letterSpacing = (-0.5 * lsMul).sp
        ),
        displayMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Bold, fontWeightOffset),
            fontSize = (24 * scale).sp,
            lineHeight = (32 * scale * lhMul).sp,
            letterSpacing = (-0.25 * lsMul).sp
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.SemiBold, fontWeightOffset),
            fontSize = (20 * scale).sp,
            lineHeight = (26 * scale * lhMul).sp
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.SemiBold, fontWeightOffset),
            fontSize = (16 * scale).sp,
            lineHeight = (22 * scale * lhMul).sp
        ),
        titleSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Medium, fontWeightOffset),
            fontSize = (14 * scale).sp,
            lineHeight = (20 * scale * lhMul).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Normal, fontWeightOffset),
            fontSize = (15 * scale).sp,
            lineHeight = (22 * scale * lhMul).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Normal, fontWeightOffset),
            fontSize = (13 * scale).sp,
            lineHeight = (18 * scale * lhMul).sp
        ),
        bodySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Normal, fontWeightOffset),
            fontSize = (12 * scale).sp,
            lineHeight = (16 * scale * lhMul).sp
        ),
        labelLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.SemiBold, fontWeightOffset),
            fontSize = (13 * scale).sp,
            lineHeight = (18 * scale * lhMul).sp
        ),
        labelMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Medium, fontWeightOffset),
            fontSize = (12 * scale).sp,
            lineHeight = (16 * scale * lhMul).sp
        ),
        labelSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.Medium, fontWeightOffset),
            fontSize = (11 * scale).sp,
            lineHeight = (14 * scale * lhMul).sp
        ),
        telemetryValue = TextStyle(
            fontFamily = fontFamily,
            fontWeight = applyWeightOffset(FontWeight.SemiBold, fontWeightOffset),
            fontSize = (15 * scale).sp,
            lineHeight = (20 * scale * lhMul).sp,
            fontFeatureSettings = "tnum"
        ),
        telemetryMono = TextStyle(
            fontFamily = monospaceFamily,
            fontWeight = applyWeightOffset(FontWeight.Medium, fontWeightOffset),
            fontSize = (12 * scale).sp,
            lineHeight = (16 * scale * lhMul).sp,
            fontFeatureSettings = "tnum"
        ),
        logMonospace = TextStyle(
            fontFamily = monospaceFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12 * scale).sp,
            lineHeight = (17 * scale * lhMul).sp,
            fontFeatureSettings = "tnum"
        ),
        fontScale = scale
    )
}

fun NebulaTypographyTokens.toMaterial3(): Typography = Typography(
    displayLarge = displayLarge,
    displayMedium = displayMedium,
    titleLarge = titleLarge,
    titleMedium = titleMedium,
    titleSmall = titleSmall,
    bodyLarge = bodyLarge,
    bodyMedium = bodyMedium,
    bodySmall = bodySmall,
    labelLarge = labelLarge,
    labelMedium = labelMedium,
    labelSmall = labelSmall
)

val LocalNebulaTypography = staticCompositionLocalOf { NebulaTypographyTokens() }
