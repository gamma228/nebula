package app.nebula.vpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nebula.vpn.ui.theme.LocalAmbientAnimationsActive
import kotlin.math.PI
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.R
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.DesignDirection
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.ui.theme.LocalNebulaColors
import app.nebula.vpn.ui.theme.LocalNebulaShapes
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaIconRole
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.nebulaTween
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NebulaConnectHero(
    state: ConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    themeConfig: ThemeConfig = LocalThemeConfig.current
) {
    NebulaConnectControl(
        state = state,
        onClick = onClick,
        themeConfig = themeConfig,
        modifier = modifier
    )
}

@Composable
fun NebulaConnectHero(
    isConnected: Boolean,
    isConnecting: Boolean,
    isError: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDegraded: Boolean = false,
    themeConfig: ThemeConfig = LocalThemeConfig.current
) {
    NebulaConnectControl(
        isConnected = isConnected,
        isConnecting = isConnecting,
        isError = isError,
        isDegraded = isDegraded,
        onClick = onClick,
        themeConfig = themeConfig,
        modifier = modifier
    )
}

@Composable
fun NebulaConnectControl(
    state: ConnectionState,
    onClick: () -> Unit,
    themeConfig: ThemeConfig = LocalThemeConfig.current,
    modifier: Modifier = Modifier,
    actionLabel: String? = null
) {
    val isConnected = state is ConnectionState.Connected
    val isConnecting = state is ConnectionState.Connecting || state is ConnectionState.Reconnecting
    val isError = state is ConnectionState.Failed || state is ConnectionState.Error
    val isDegraded = (state as? ConnectionState.Connected)?.isDegraded == true
    NebulaConnectControl(
        isConnected = isConnected,
        isConnecting = isConnecting,
        isError = isError,
        onClick = onClick,
        themeConfig = themeConfig,
        modifier = modifier,
        isDegraded = isDegraded,
        actionLabel = if (state is ConnectionState.Disconnecting) stringResource(R.string.state_disconnecting) else actionLabel,
        enabled = state !is ConnectionState.Disconnecting
    )
}

@Composable
fun NebulaConnectControl(
    isConnected: Boolean,
    isConnecting: Boolean,
    isError: Boolean,
    onClick: () -> Unit,
    themeConfig: ThemeConfig = LocalThemeConfig.current,
    modifier: Modifier = Modifier,
    isDegraded: Boolean = false,
    actionLabel: String? = null,
    enabled: Boolean = true
) {
    val colors = LocalNebulaColors.current
    val motion = NebulaTheme.motion
    val icons = NebulaTheme.icons
    val reduceMotion = LocalReduceMotion.current || motion.isOff
    val ambientActive = LocalAmbientAnimationsActive.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val animSpeed = themeConfig.connectAnimationSpeed.coerceIn(0.5f, 2.0f)
    val scaleMultiplier = themeConfig.connectControlScale.coerceIn(0.70f, 1.40f)
    val glowMultiplier = if (colors.direction == DesignDirection.CLEAN_MONO && themeConfig.connectControlGlowIntensity == 0f) {
        0f
    } else {
        themeConfig.connectControlGlowIntensity.coerceIn(0.0f, 2.0f)
    }

    var wasConnected by remember { mutableStateOf(isConnected) }
    val celebrateBurst = remember { Animatable(0f) }
    LaunchedEffect(isConnected, reduceMotion, ambientActive) {
        if (isConnected && !wasConnected && !reduceMotion && ambientActive) {
            celebrateBurst.snapTo(0f)
            celebrateBurst.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
            )
            celebrateBurst.snapTo(0f)
        } else {
            celebrateBurst.snapTo(0f)
        }
        wasConnected = isConnected
    }

    val targetStatusColor = when {
        isError -> colors.connError
        isConnected && isDegraded -> colors.connDegraded
        isConnected -> colors.connConnected
        isConnecting -> colors.connConnecting
        else -> colors.connDisconnected
    }

    val targetGlowColor = when {
        isError -> colors.connError
        isConnected && isDegraded -> colors.connDegraded
        isConnected -> colors.orbGlow
        isConnecting -> colors.accent
        else -> Color.Transparent
    }

    val statusColor by animateColorAsState(
        targetValue = targetStatusColor,
        animationSpec = nebulaTween(motion.durationState, reduceMotion),
        label = "StatusColor"
    )

    val glowColor by animateColorAsState(
        targetValue = targetGlowColor,
        animationSpec = nebulaTween(motion.durationState, reduceMotion),
        label = "GlowColor"
    )

    val burstPop = if (celebrateBurst.value > 0f) {
        1f + 0.055f * sin(PI * celebrateBurst.value).toFloat()
    } else 1f
    val pressScale by animateFloatAsState(
        targetValue = (if (isPressed) 0.94f else if (isConnected) 1.02f else 1.0f) * burstPop,
        animationSpec = motion.snappySpring(),
        label = "PressScale"
    )

    val pulseDuration = (2000f / animSpeed).toInt().coerceAtLeast(600)
    val spinDuration = (2400f / animSpeed).toInt().coerceAtLeast(700)

    val pulseScale: Float
    val rotationAngle: Float
    if (ambientActive && !reduceMotion && motion.durationAmbientPulse > 0 && isConnecting) {
        val infiniteTransition = rememberInfiniteTransition(label = "HeroPulse")
        val p by infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(pulseDuration, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "PulseScale"
        )
        val r by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(spinDuration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "SpinAngle"
        )
        pulseScale = p
        rotationAngle = r
    } else {
        pulseScale = 1.0f
        rotationAngle = 0f
    }

    val accessibilityDesc = actionLabel ?: when {
        isError -> stringResource(R.string.home_error_retry)
        isConnected -> stringResource(R.string.action_disconnect)
        isConnecting -> stringResource(R.string.common_cancel)
        else -> stringResource(R.string.action_connect)
    }

    val performClickWithHaptic = {
        if (themeConfig.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        onClick()
    }

    val baseControlSize: Dp = (176 * scaleMultiplier).dp.coerceAtLeast(48.dp)
    val heroIcon = when {
        isConnected && isDegraded -> icons.resolve(NebulaIconRole.WARNING)
        isConnected -> icons.resolve(NebulaIconRole.SHIELD)
        isConnecting -> icons.resolve(NebulaIconRole.REFRESH)
        isError -> icons.resolve(NebulaIconRole.WARNING)
        else -> icons.resolve(NebulaIconRole.POWER)
    }

    val clickModifier = Modifier
        .semantics {
            role = Role.Button
            contentDescription = accessibilityDesc
        }
        .focusable(interactionSource = interactionSource)
        .then(if (isFocused) Modifier.border(2.dp, colors.accent, CircleShape) else Modifier)
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = ripple(bounded = false, color = statusColor),
            onClick = performClickWithHaptic
        )

    when (themeConfig.connectControlStyle) {
        ConnectControlStyle.CLASSIC_ORB -> {
            DirectionHeroOrb(
                actionLabel = accessibilityDesc,
                modifier = modifier
                    .size(baseControlSize)
                    .scale(pressScale)
                    .then(clickModifier),
                size = baseControlSize,
                direction = colors.direction,
                glowColor = glowColor,
                statusColor = statusColor,
                glowMultiplier = glowMultiplier,
                pulseScale = pulseScale,
                rotationAngle = rotationAngle,
                isConnected = isConnected,
                isConnecting = isConnecting,
                isError = isError,
                showLabel = themeConfig.connectShowLabel,
                heroIcon = heroIcon,
                burstProgress = celebrateBurst.value
            )
        }
        ConnectControlStyle.ROUND_BUTTON -> {
            RoundButtonControl(
                modifier = modifier
                    .size(baseControlSize)
                    .scale(pressScale)
                    .then(clickModifier),
                size = baseControlSize,
                statusColor = statusColor,
                glowColor = glowColor,
                glowMultiplier = glowMultiplier,
                pulseScale = pulseScale,
                isConnected = isConnected,
                heroIcon = heroIcon,
                direction = colors.direction,
                rotationAngle = rotationAngle
            )
        }
        ConnectControlStyle.SQUIRCLE -> {
            SquircleReactorControl(
                actionLabel = accessibilityDesc,
                modifier = modifier
                    .size(baseControlSize)
                    .scale(pressScale)
                    .then(clickModifier),
                size = baseControlSize,
                statusColor = statusColor,
                glowColor = glowColor,
                glowMultiplier = glowMultiplier,
                pulseScale = pulseScale,
                isConnected = isConnected,
                isConnecting = isConnecting,
                isError = isError,
                isDegraded = isDegraded,
                heroIcon = heroIcon
            )
        }
        ConnectControlStyle.PILL_TOGGLE -> {
            PillToggleControl(
                actionLabel = accessibilityDesc,
                modifier = modifier
                    .fillMaxWidth()
                    .scale(pressScale)
                    .then(clickModifier),
                statusColor = statusColor,
                isConnected = isConnected,
                isConnecting = isConnecting,
                isError = isError,
                heroIcon = heroIcon
            )
        }
        ConnectControlStyle.MINIMAL_SWITCH -> {
            MinimalSwitchControl(
                actionLabel = accessibilityDesc,
                modifier = modifier.fillMaxWidth(),
                isConnected = isConnected,
                isConnecting = isConnecting,
                isError = isError,
                onCheckedChange = { if (enabled) performClickWithHaptic() }
            )
        }
    }
}

@Composable
private fun DirectionHeroOrb(
    actionLabel: String,
    modifier: Modifier,
    size: Dp,
    direction: DesignDirection,
    glowColor: Color,
    statusColor: Color,
    glowMultiplier: Float,
    pulseScale: Float,
    rotationAngle: Float,
    isConnected: Boolean,
    isConnecting: Boolean,
    isError: Boolean,
    showLabel: Boolean,
    heroIcon: androidx.compose.ui.graphics.vector.ImageVector,
    burstProgress: Float = 0f
) {
    val colors = LocalNebulaColors.current
    val typography = NebulaTheme.typography
    val settle = animateFloatAsState(
        targetValue = if (isConnected) 174f else 105f,
        animationSpec = tween(if (LocalReduceMotion.current || NebulaTheme.motion.isOff) 0 else 480),
        label = "TunnelRing"
    )

    Box(
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = (this.size.minDimension / 2f) * 0.94f

            if (burstProgress > 0f && direction != DesignDirection.CLEAN_MONO) {
                val burstAlpha = (1f - burstProgress).coerceIn(0f, 1f) * 0.65f
                drawCircle(
                    color = statusColor.copy(alpha = burstAlpha),
                    radius = radius * (0.64f + 0.40f * burstProgress),
                    center = center,
                    style = Stroke(width = (3.5f * (1f - burstProgress) + 1f).dp.toPx())
                )
            }

            if (direction == DesignDirection.CLEAN_MONO) {
                // Precision mechanical dial ticks (no glow)
                val outerR = radius * 0.90f
                val innerR = radius * 0.82f
                val tickCount = 24
                for (i in 0 until tickCount) {
                    val deg = i * (360f / tickCount) + (if (isConnecting) rotationAngle else 0f)
                    val rad = Math.toRadians(deg.toDouble())
                    val activeTick = isConnected || (isConnecting && i % 3 == 0)
                    drawLine(
                        color = if (activeTick) statusColor.copy(alpha = 0.75f) else colors.borderSubtle,
                        start = Offset(
                            center.x + (innerR * cos(rad)).toFloat(),
                            center.y + (innerR * sin(rad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (outerR * cos(rad)).toFloat(),
                            center.y + (outerR * sin(rad)).toFloat()
                        ),
                        strokeWidth = if (i % 6 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Butt
                    )
                }
            } else {
                // Aurora Glass / Soft Material celestial bloom & orbital rings
                if (glowColor != Color.Transparent && glowMultiplier > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = (if (isConnected) 0.42f else 0.48f) * glowMultiplier),
                                glowColor.copy(alpha = 0.14f * glowMultiplier),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius * pulseScale
                        ),
                        radius = radius * pulseScale,
                        center = center
                    )
                }

                val outerTrackRadius = radius * 0.90f
                val ringColor = if (isConnected || isConnecting || isError) statusColor else colors.primary
                repeat(48) { index ->
                    rotate(index * 7.5f, pivot = center) {
                        val major = index % 4 == 0
                        drawLine(
                            colors.textSecondary.copy(alpha = if (major) 0.52f else 0.22f),
                            Offset(center.x, center.y - radius),
                            Offset(center.x, center.y - radius * if (major) 0.93f else 0.965f),
                            if (major) 1.4.dp.toPx() else 1.dp.toPx(), StrokeCap.Round
                        )
                    }
                }
                rotate(rotationAngle, pivot = center) {
                    val r = outerTrackRadius * 0.9f
                    drawCircle(ringColor.copy(alpha = 0.2f), r, center, style = Stroke(1.5.dp.toPx()))
                    repeat(2) { arc ->
                        drawArc(
                            if (arc == 0 || isError) ringColor else colors.orbRingSecondary,
                            startAngle = 205f + arc * 180f,
                            sweepAngle = settle.value,
                            useCenter = false,
                            topLeft = center - Offset(r, r),
                            size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }

        val coreSize = size * 0.66f
        val coreModifier = when (direction) {
            DesignDirection.CLEAN_MONO -> Modifier
                .size(coreSize)
                .clip(CircleShape)
                .background(if (isConnected) statusColor else colors.surfaceElevated)
                .border(1.5.dp, if (isConnected) statusColor else colors.borderStrong, CircleShape)
            DesignDirection.SOFT_MATERIAL -> Modifier
                .size(coreSize)
                .clip(RoundedCornerShape(38))
                .background(if (isConnected) statusColor else colors.surfaceElevated)
                .border(0.dp, Color.Transparent, RoundedCornerShape(38))
            DesignDirection.AURORA_GLASS -> Modifier
                .size(coreSize)
                .clip(CircleShape)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.surfaceContainerHigh, colors.surfaceElevated, colors.surface),
                        radius = 220f
                    )
                )
                .border(
                    width = if (isConnected || isError) 2.dp else 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(statusColor.copy(alpha = 0.92f), colors.orbRingSecondary.copy(alpha = 0.25f))
                    ),
                    shape = CircleShape
                )
        }

        val coreTint = when {
            direction == DesignDirection.CLEAN_MONO && isConnected -> colors.onPrimary
            direction == DesignDirection.SOFT_MATERIAL && isConnected -> colors.onPrimary
            isConnected -> statusColor
            isError || isConnecting -> statusColor
            else -> colors.primary
        }

        Box(modifier = coreModifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = heroIcon,
                    contentDescription = null,
                    tint = coreTint,
                    modifier = Modifier.size(coreSize * (if (showLabel) 0.34f else 0.42f))
                )
                if (showLabel) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = actionLabel,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = coreTint
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundButtonControl(
    modifier: Modifier,
    size: Dp,
    statusColor: Color,
    glowColor: Color,
    glowMultiplier: Float,
    pulseScale: Float,
    isConnected: Boolean,
    heroIcon: androidx.compose.ui.graphics.vector.ImageVector,
    direction: DesignDirection,
    rotationAngle: Float
) {
    val colors = LocalNebulaColors.current
    val buttonBg = if (isConnected) statusColor else colors.surfaceElevated

    Box(
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        if (direction != DesignDirection.CLEAN_MONO && glowColor != Color.Transparent && glowMultiplier > 0f) {
            Canvas(modifier = Modifier.size(size)) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val radius = (this.size.minDimension / 2f) * pulseScale
                drawCircle(
                    color = glowColor.copy(alpha = 0.22f * glowMultiplier),
                    radius = radius,
                    center = center
                )
            }
        }

        Box(
            modifier = Modifier
                .size(size * 0.74f)
                .clip(CircleShape)
                .background(buttonBg)
                .border(2.dp, statusColor.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = heroIcon,
                contentDescription = null,
                tint = if (isConnected) colors.onStatusOk else statusColor,
                modifier = Modifier.size(size * 0.34f)
            )
        }
    }
}

@Composable
private fun SquircleReactorControl(
    actionLabel: String,
    modifier: Modifier,
    size: Dp,
    statusColor: Color,
    glowColor: Color,
    glowMultiplier: Float,
    pulseScale: Float,
    isConnected: Boolean,
    isConnecting: Boolean,
    isError: Boolean,
    isDegraded: Boolean,
    heroIcon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val colors = LocalNebulaColors.current
    val shapes = LocalNebulaShapes.current
    val typography = NebulaTheme.typography
    val cardShape = RoundedCornerShape(maxOf(22, shapes.cornerRadiusDp).dp)

    Box(
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        if (glowColor != Color.Transparent && glowMultiplier > 0f) {
            Box(
                modifier = Modifier
                    .size(size)
                    .scale(pulseScale)
                    .clip(cardShape)
                    .background(glowColor.copy(alpha = 0.16f * glowMultiplier))
            )
        }

        Box(
            modifier = Modifier
                .size(size * 0.82f)
                .clip(cardShape)
                .background(if (isConnected) colors.primaryContainer else colors.surfaceElevated)
                .border(2.dp, statusColor.copy(alpha = if (isConnected) 0.9f else 0.45f), cardShape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = heroIcon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(size * 0.30f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = actionLabel,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                    color = if (isConnected) colors.onPrimaryContainer else colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PillToggleControl(
    actionLabel: String,
    modifier: Modifier,
    statusColor: Color,
    isConnected: Boolean,
    isConnecting: Boolean,
    isError: Boolean,
    heroIcon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val colors = LocalNebulaColors.current
    val shapes = LocalNebulaShapes.current
    val typography = NebulaTheme.typography

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(shapes.pill)
            .background(if (isConnected) colors.primaryContainer else colors.surfaceElevated)
            .border(1.5.dp, if (isConnected || isError) statusColor else colors.borderStrong, shapes.pill)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = actionLabel,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (isConnected) colors.onPrimaryContainer else colors.textPrimary
                )
            }

            Icon(
                imageVector = heroIcon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun MinimalSwitchControl(
    actionLabel: String,
    modifier: Modifier,
    isConnected: Boolean,
    isConnecting: Boolean,
    isError: Boolean,
    onCheckedChange: () -> Unit
) {
    val colors = LocalNebulaColors.current
    val typography = NebulaTheme.typography

    NebulaSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = actionLabel,
                    style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Text(
                    text = when {
                        isError -> stringResource(R.string.home_hero_error)
                        isConnected -> stringResource(R.string.state_connected)
                        isConnecting -> stringResource(R.string.state_connecting)
                        else -> stringResource(R.string.state_disconnected)
                    },
                    style = typography.bodySmall,
                    color = when {
                        isError -> colors.statusError
                        isConnected -> colors.statusOk
                        else -> colors.textMuted
                    }
                )
            }

            Switch(
                checked = isConnected || isConnecting,
                onCheckedChange = { onCheckedChange() },
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surfaceElevated
                )
            )
        }
    }
}
