package app.nebula.vpn.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.ui.theme.LocalAmbientAnimationsActive
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaIconRole
import app.nebula.vpn.ui.theme.NebulaTheme

@Composable
fun NebulaEmptyState(
    title: String,
    description: String,
    buttonText: String? = null,
    onButtonClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(modifier = Modifier.size(96.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f

            if (colors.direction == DesignDirection.CLEAN_MONO) {
                drawRect(
                    color = colors.borderStrong,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = colors.primary,
                    radius = radius * 0.25f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else {
                drawCircle(
                    color = colors.primary.copy(alpha = 0.26f),
                    radius = radius * 0.9f,
                    center = center,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    )
                )
                drawCircle(
                    color = colors.accent.copy(alpha = 0.35f),
                    radius = radius * 0.62f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = colors.primary,
                    radius = radius * 0.18f,
                    center = center
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.lg))

        Text(
            text = title,
            style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        Text(
            text = description,
            style = typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        if (buttonText != null && onButtonClick != null) {
            Spacer(modifier = Modifier.height(spacing.lg))
            NebulaPrimaryButton(
                text = buttonText,
                onClick = onButtonClick
            )
        }
    }
}

@Composable
fun NebulaErrorState(
    title: String,
    description: String,
    primaryActionText: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val icons = NebulaTheme.icons

    NebulaSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        accentHighlight = colors.statusError.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.statusErrorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icons.resolve(NebulaIconRole.WARNING),
                    contentDescription = null,
                    tint = colors.statusError,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = title,
                style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(spacing.xxs))
            Text(
                text = description,
                style = typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (primaryActionText != null && onPrimaryAction != null) {
                Spacer(modifier = Modifier.height(spacing.md))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (secondaryActionText != null && onSecondaryAction != null) {
                        NebulaOutlinedButton(
                            text = secondaryActionText,
                            onClick = onSecondaryAction
                        )
                    }
                    NebulaDangerButton(
                        text = primaryActionText,
                        onClick = onPrimaryAction
                    )
                }
            }
        }
    }
}

@Composable
fun NebulaSkeletonLoader(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current || motion.isOff
    val ambientActive = LocalAmbientAnimationsActive.current
    val liteUiMode = LocalThemeConfig.current.liteUiMode

    val shimmerColors = remember(colors.surfaceElevated, colors.surfaceContainerHigh) {
        listOf(
            colors.surfaceElevated,
            colors.surfaceContainerHigh.copy(alpha = 0.95f),
            colors.surfaceElevated
        )
    }

    val shimmerFraction = if (ambientActive && !reduceMotion && !liteUiMode) {
        val transition = rememberInfiniteTransition(label = "skeletonShimmer")
        val anim by transition.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerOffset"
        )
        anim
    } else {
        -1f
    }

    Box(
        modifier = modifier
            .height(height)
            .clip(shapes.sm)
            .drawBehind {
                if (shimmerFraction < 0f) {
                    drawRect(color = colors.surfaceElevated.copy(alpha = 0.72f))
                } else {
                    val w = size.width.coerceAtLeast(1f)
                    val startX = shimmerFraction * w - w * 0.45f
                    val endX = startX + w * 0.75f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = shimmerColors,
                            start = Offset(startX, 0f),
                            end = Offset(endX, size.height)
                        )
                    )
                }
            }
    )
}

@Composable
fun NebulaServerRowSkeleton(modifier: Modifier = Modifier) {
    val spacing = NebulaTheme.spacing

    NebulaSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
            ) {
                NebulaSkeletonLoader(modifier = Modifier.size(40.dp), height = 40.dp)
            }
            Spacer(modifier = Modifier.width(spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                NebulaSkeletonLoader(modifier = Modifier.fillMaxWidth(0.68f), height = 16.dp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NebulaSkeletonLoader(modifier = Modifier.width(56.dp), height = 14.dp)
                    NebulaSkeletonLoader(modifier = Modifier.width(78.dp), height = 14.dp)
                }
            }
            Spacer(modifier = Modifier.width(spacing.sm))
            NebulaSkeletonLoader(modifier = Modifier.width(48.dp), height = 22.dp)
        }
    }
}
