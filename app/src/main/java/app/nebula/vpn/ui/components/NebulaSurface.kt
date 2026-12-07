package app.nebula.vpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.nebulaTween

/**
 * Core container primitive supporting Solid, Tonal, Glass, Outlined, and Neon-Minimal surface modes.
 */
@Composable
fun NebulaSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = NebulaTheme.shapes.card,
    accentHighlight: Color? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    contentPaddingHorizontal: Dp = NebulaTheme.spacing.cardPaddingHorizontal,
    contentPaddingVertical: Dp = NebulaTheme.spacing.cardPaddingVertical,
    onClick: (() -> Unit)? = null,
    surfaceStyleOverride: SurfaceStyle? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current
    val style = surfaceStyleOverride ?: colors.surfaceStyle

    val targetContainerColor = when {
        selected && style == SurfaceStyle.TONAL -> colors.primaryContainer
        style == SurfaceStyle.GLASS -> colors.surfaceGlass
        style == SurfaceStyle.TONAL -> colors.surfaceElevated
        else -> colors.surface
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = nebulaTween(motion.durationSelection, reduceMotion),
        label = "surfaceBg"
    )

    val effectiveBorderColor = when {
        accentHighlight != null -> accentHighlight
        selected -> colors.primary
        style == SurfaceStyle.NEON_MINIMAL -> colors.primary.copy(alpha = 0.55f)
        style == SurfaceStyle.OUTLINED -> colors.borderStrong
        style == SurfaceStyle.GLASS -> colors.borderSubtle
        shapes.neonBorders -> colors.primary.copy(alpha = 0.50f)
        else -> colors.borderSubtle
    }

    val effectiveBorderWidth = when {
        selected -> maxOf(1.5.dp, shapes.borderWidth)
        style == SurfaceStyle.TONAL && !shapes.neonBorders && accentHighlight == null -> 0.dp
        style == SurfaceStyle.OUTLINED -> maxOf(1.dp, shapes.borderWidth)
        else -> shapes.borderWidth
    }

    val glassTopSpecular = style == SurfaceStyle.GLASS && colors.direction != DesignDirection.CLEAN_MONO
    val borderStroke = if (effectiveBorderWidth > 0.dp && effectiveBorderColor != Color.Transparent) {
        BorderStroke(effectiveBorderWidth, effectiveBorderColor)
    } else null

    Surface(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .semantics { role = Role.Button }
                } else Modifier
            ),
        shape = shape,
        color = containerColor,
        shadowElevation = if (style == SurfaceStyle.TONAL && !colors.isDark) 2.dp else shapes.elevationDp,
        border = borderStroke
    ) {
        val innerModifier = Modifier
            .then(
                if (glassTopSpecular) {
                    Modifier.drawBehind {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, colors.glassHighlight, Color.Transparent)
                            ),
                            start = Offset(12f, 1f),
                            end = Offset(size.width - 12f, 1f),
                            strokeWidth = 1.5f
                        )
                    }
                } else Modifier
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = androidx.compose.material3.ripple(color = colors.primary),
                        onClick = onClick
                    )
                } else Modifier
            )
            .padding(horizontal = contentPaddingHorizontal, vertical = contentPaddingVertical)

        Box(modifier = innerModifier, content = content)
    }
}

/**
 * Vertical Column variant of [NebulaSurfaceCard] for multi-element cards so children stack cleanly
 * instead of overlapping inside the base [Box].
 */
@Composable
fun NebulaColumnCard(
    modifier: Modifier = Modifier,
    shape: Shape = NebulaTheme.shapes.card,
    accentHighlight: Color? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    contentPaddingHorizontal: Dp = NebulaTheme.spacing.cardPaddingHorizontal,
    contentPaddingVertical: Dp = NebulaTheme.spacing.cardPaddingVertical,
    onClick: (() -> Unit)? = null,
    surfaceStyleOverride: SurfaceStyle? = null,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    NebulaSurfaceCard(
        modifier = modifier,
        shape = shape,
        accentHighlight = accentHighlight,
        selected = selected,
        enabled = enabled,
        contentPaddingHorizontal = contentPaddingHorizontal,
        contentPaddingVertical = contentPaddingVertical,
        onClick = onClick,
        surfaceStyleOverride = surfaceStyleOverride
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}
