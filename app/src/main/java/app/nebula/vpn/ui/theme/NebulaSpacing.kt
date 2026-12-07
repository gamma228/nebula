package app.nebula.vpn.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.vpn.core.model.CardDensity

/**
 * Consistent 4 dp spacing grid across all components, cards, and screen layouts.
 */
@Immutable
data class NebulaSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val mlg: Dp = 20.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 40.dp,
    val xxxl: Dp = 48.dp,
    val minTouchTarget: Dp = 48.dp,
    val cardPaddingHorizontal: Dp = 16.dp,
    val cardPaddingVertical: Dp = 16.dp,
    val serverCardMinHeight: Dp = 72.dp,
    val serverCardHeight: Dp = 72.dp,
    val iconContainerSize: Dp = 40.dp,
    val chartHeight: Dp = 120.dp,
    val density: CardDensity = CardDensity.COMFORTABLE,
    val uiScale: Float = 1.0f
)

private fun snap4dp(raw: Float): Dp {
    val snapped = ((raw / 4f).let { kotlin.math.round(it) } * 4f).coerceAtLeast(4f)
    return snapped.dp
}

fun createNebulaSpacing(
    density: CardDensity = CardDensity.COMFORTABLE,
    uiScale: Float = 1.0f
): NebulaSpacing {
    val scale = uiScale.coerceIn(0.85f, 1.30f)

    return when (density) {
        CardDensity.COMPACT -> NebulaSpacing(
            xxs = 4.dp,
            xs = snap4dp(8f * scale),
            sm = snap4dp(8f * scale),
            md = snap4dp(12f * scale),
            mlg = snap4dp(16f * scale),
            lg = snap4dp(20f * scale),
            xl = snap4dp(24f * scale),
            xxl = snap4dp(32f * scale),
            xxxl = snap4dp(40f * scale),
            minTouchTarget = 48.dp,
            cardPaddingHorizontal = snap4dp(12f * scale),
            cardPaddingVertical = snap4dp(12f * scale),
            serverCardMinHeight = maxOf(64f, 64f * scale).dp,
            serverCardHeight = maxOf(64f, 64f * scale).dp,
            iconContainerSize = maxOf(36f, 36f * scale).dp,
            chartHeight = snap4dp(100f * scale),
            density = density,
            uiScale = scale
        )
        CardDensity.COMFORTABLE -> NebulaSpacing(
            xxs = 4.dp,
            xs = snap4dp(8f * scale),
            sm = snap4dp(12f * scale),
            md = snap4dp(16f * scale),
            mlg = snap4dp(20f * scale),
            lg = snap4dp(24f * scale),
            xl = snap4dp(32f * scale),
            xxl = snap4dp(40f * scale),
            xxxl = snap4dp(48f * scale),
            minTouchTarget = 48.dp,
            cardPaddingHorizontal = snap4dp(16f * scale),
            cardPaddingVertical = snap4dp(16f * scale),
            serverCardMinHeight = maxOf(72f, 72f * scale).dp,
            serverCardHeight = maxOf(72f, 72f * scale).dp,
            iconContainerSize = maxOf(40f, 40f * scale).dp,
            chartHeight = snap4dp(120f * scale),
            density = density,
            uiScale = scale
        )
        CardDensity.SPACIOUS -> NebulaSpacing(
            xxs = 4.dp,
            xs = snap4dp(12f * scale),
            sm = snap4dp(16f * scale),
            md = snap4dp(20f * scale),
            mlg = snap4dp(24f * scale),
            lg = snap4dp(28f * scale),
            xl = snap4dp(36f * scale),
            xxl = snap4dp(44f * scale),
            xxxl = snap4dp(52f * scale),
            minTouchTarget = 48.dp,
            cardPaddingHorizontal = snap4dp(20f * scale),
            cardPaddingVertical = snap4dp(20f * scale),
            serverCardMinHeight = maxOf(80f, 80f * scale).dp,
            serverCardHeight = maxOf(80f, 80f * scale).dp,
            iconContainerSize = maxOf(44f, 44f * scale).dp,
            chartHeight = snap4dp(140f * scale),
            density = density,
            uiScale = scale
        )
    }
}

val LocalNebulaSpacing = staticCompositionLocalOf { NebulaSpacing() }
