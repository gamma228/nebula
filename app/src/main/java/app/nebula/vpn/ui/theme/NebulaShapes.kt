package app.nebula.vpn.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.vpn.core.model.ButtonShape

@Immutable
data class NebulaShapes(
    val xs: CornerBasedShape = RoundedCornerShape(4.dp),
    val sm: CornerBasedShape = RoundedCornerShape(8.dp),
    val md: CornerBasedShape = RoundedCornerShape(12.dp),
    val lg: CornerBasedShape = RoundedCornerShape(16.dp),
    val xl: CornerBasedShape = RoundedCornerShape(24.dp),
    val pill: CornerBasedShape = RoundedCornerShape(50),
    val card: CornerBasedShape,
    val button: CornerBasedShape,
    val chip: CornerBasedShape,
    val bottomSheet: CornerBasedShape,
    val dialog: CornerBasedShape,
    val cornerRadiusDp: Int = 16,
    val borderWidth: Dp = 1.dp,
    val elevationDp: Dp = 0.dp,
    val neonBorders: Boolean = false
)

fun createNebulaShapes(
    buttonShape: ButtonShape = ButtonShape.SQUIRCLE,
    cornerRadiusDp: Int = 16,
    cardBorderWidthDp: Float = 1.0f,
    neonBordersEnabled: Boolean = false,
    cardCornerRadiusOverride: Int? = null,
    buttonCornerRadiusOverride: Int? = null,
    chipCornerRadiusOverride: Int? = null,
    cardElevationDp: Int = 0
): NebulaShapes {
    val clampedRadius = cornerRadiusDp.coerceIn(0, 32)
    val borderWidthDp = cardBorderWidthDp.coerceIn(0.0f, 3.0f).dp
    val elevation = cardElevationDp.coerceIn(0, 16).dp

    val effectiveCardRadius = (cardCornerRadiusOverride ?: clampedRadius).coerceIn(0, 32)

    return when (buttonShape) {
        ButtonShape.PILL -> {
            val cardRadius = (cardCornerRadiusOverride ?: maxOf(20, clampedRadius)).coerceIn(0, 32).dp
            val chipShape = chipCornerRadiusOverride?.let { RoundedCornerShape(it.dp) } ?: RoundedCornerShape(50)
            NebulaShapes(
                card = RoundedCornerShape(cardRadius),
                button = RoundedCornerShape(50),
                chip = chipShape,
                bottomSheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                dialog = RoundedCornerShape(28.dp),
                cornerRadiusDp = clampedRadius,
                borderWidth = borderWidthDp,
                elevationDp = elevation,
                neonBorders = neonBordersEnabled
            )
        }
        ButtonShape.ROUNDED -> {
            val cardRadius = (cardCornerRadiusOverride ?: maxOf(18, clampedRadius)).coerceIn(0, 32).dp
            val btnRadius = (buttonCornerRadiusOverride ?: maxOf(14, effectiveCardRadius - 4)).coerceIn(0, 32).dp
            val chipShape = RoundedCornerShape((chipCornerRadiusOverride ?: 50).let { if (it == 50) 50 else it }.dp)
            NebulaShapes(
                card = RoundedCornerShape(cardRadius),
                button = if (buttonCornerRadiusOverride != null) RoundedCornerShape(btnRadius) else RoundedCornerShape(50),
                chip = if (chipCornerRadiusOverride != null) RoundedCornerShape(chipCornerRadiusOverride.dp) else RoundedCornerShape(50),
                bottomSheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                dialog = RoundedCornerShape(28.dp),
                cornerRadiusDp = clampedRadius,
                borderWidth = borderWidthDp,
                elevationDp = elevation,
                neonBorders = neonBordersEnabled
            )
        }
        ButtonShape.SQUIRCLE -> {
            val cardRadius = effectiveCardRadius.dp
            val buttonRadius = (buttonCornerRadiusOverride ?: maxOf(6, effectiveCardRadius - 2)).coerceIn(0, 32).dp
            val chipRadius = (chipCornerRadiusOverride ?: maxOf(6, effectiveCardRadius / 2 + 2)).coerceIn(0, 32).dp
            val dialogRadius = minOf(32, effectiveCardRadius + 4).dp
            NebulaShapes(
                card = RoundedCornerShape(cardRadius),
                button = RoundedCornerShape(buttonRadius),
                chip = RoundedCornerShape(chipRadius),
                bottomSheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                dialog = RoundedCornerShape(dialogRadius),
                cornerRadiusDp = clampedRadius,
                borderWidth = borderWidthDp,
                elevationDp = elevation,
                neonBorders = neonBordersEnabled
            )
        }
        ButtonShape.SHARP -> {
            val sharpCard = (cardCornerRadiusOverride ?: minOf(6, clampedRadius)).coerceIn(0, 32).dp
            val sharpBtn = (buttonCornerRadiusOverride ?: 4).coerceIn(0, 32).dp
            val sharpChip = (chipCornerRadiusOverride ?: 4).coerceIn(0, 32).dp
            NebulaShapes(
                card = RoundedCornerShape(sharpCard),
                button = RoundedCornerShape(sharpBtn),
                chip = RoundedCornerShape(sharpChip),
                bottomSheet = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                dialog = RoundedCornerShape(8.dp),
                cornerRadiusDp = clampedRadius,
                borderWidth = borderWidthDp,
                elevationDp = elevation,
                neonBorders = neonBordersEnabled
            )
        }
    }
}

val LocalNebulaShapes = staticCompositionLocalOf { createNebulaShapes(ButtonShape.SQUIRCLE) }
