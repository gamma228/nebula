package app.nebula.vpn.ui.phone

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.ui.theme.LocalNebulaColors
import app.nebula.vpn.ui.theme.LocalNebulaTypography

@Composable
internal fun PhoneBrand(status: String, statusTint: Color, demo: String?, onDemo: () -> Unit) {
    val c = LocalNebulaColors.current
    val type = LocalNebulaTypography.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth.value < (if (demo == null) 290f else 352f) * LocalDensity.current.fontScale * type.fontScale
        val logo: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                Canvas(Modifier.size(33.dp)) {
                    val w = size.width
                    val ink = Brush.linearGradient(listOf(c.primary, c.accent))
                    val path = Path().apply {
                        moveTo(w * 0.14f, w * 0.77f)
                        lineTo(w * 0.28f, w * 0.21f)
                        lineTo(w * 0.70f, w * 0.79f)
                        lineTo(w * 0.85f, w * 0.23f)
                    }
                    drawPath(path, ink, style = Stroke(w * 0.145f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawCircle(c.primary, w * 0.065f, Offset(w * 0.53f, w * 0.12f))
                }
                Spacer(Modifier.width(6.dp))
                Text("Nebula", style = type.displayMedium, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp, color = c.textPrimary)
                if (demo != null) {
                    Box(Modifier.padding(start = 4.dp).clip(CircleShape).clickable(onClick = onDemo)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp), contentAlignment = Alignment.Center) {
                        Text(demo, style = type.labelSmall, color = c.statusWarning)
                    }
                }
            }
        }
        val badge: @Composable () -> Unit = {
            Row(Modifier.clip(CircleShape).background(statusTint.copy(alpha = 0.10f))
                .border(1.dp, statusTint.copy(alpha = 0.2f), CircleShape)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(statusTint, CircleShape))
                Spacer(Modifier.width(7.dp))
                Text(status, style = type.labelMedium, color = statusTint, fontWeight = FontWeight.SemiBold)
            }
        }
        if (status.isEmpty()) logo()
        else if (stack) Column { logo(); badge() }
        else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            logo()
            Box(Modifier.weight(1f, fill = false).padding(start = 8.dp)) { badge() }
        }
    }
}

/** Live orbital tracks, twinkling starfield, and orbiting satellites. Reads phase only in draw. */
private fun Modifier.orbits(
    primary: Color,
    accent: Color,
    quiet: Boolean,
    intensity: Float,
    phase: () -> Float,
    active: Boolean,
    busy: Boolean
) = drawWithCache {
    val w = size.width
    val h = size.height
    val mid = Offset(w / 2f, h / 2f)
    val aura = Brush.radialGradient(
        listOf(
            primary.copy(alpha = (0.30f * intensity).coerceIn(0f, 0.75f)),
            accent.copy(alpha = (0.12f * intensity).coerceIn(0f, 0.45f)),
            Color.Transparent
        ),
        mid,
        h * 0.56f
    )
    val line = Stroke(1.05.dp.toPx())
    val trailStroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
    val ellipse = Size(w * 0.98f, h * 0.46f)
    val dots = List(46) { i -> Offset(w * ((i * 43 + 17) % 101) / 101, h * ((i * i * 19 + 3) % 103) / 103) }
    onDrawBehind {
        if (!quiet) {
            val deg = phase()
            val rad = deg * (kotlin.math.PI.toFloat() / 180f)
            val breath = 0.86f + 0.14f * kotlin.math.sin(rad * 2f)
            drawRect(aura, alpha = (if (active || busy) 1f else 0.72f) * breath)
            dots.forEachIndexed { index, dot ->
                if ((dot - mid).getDistance() > h * 0.42f) {
                    val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * kotlin.math.sin(rad * 2f + index * 1.13f))
                    val starColor = if (index % 4 == 0) primary else accent
                    drawCircle(
                        starColor.copy(alpha = ((if (index % 4 == 0) 0.65f else 0.38f) * twinkle).coerceIn(0f, 1f)),
                        if (index % 4 == 0) 1.25.dp.toPx() else 0.75.dp.toPx(),
                        dot
                    )
                }
            }
            repeat(2) { i ->
                val tilt = if (i == 0) -17f else 19f
                val orbitAngle = if (i == 0) rad + 2.75f else -rad * 1.15f + 0.42f
                rotate(tilt) {
                    val color = if (i == 0) primary else accent
                    val x = ellipse.width / 2f
                    val y = ellipse.height / 2f
                    val topLeft = mid - Offset(x, y)
                    drawOval(color.copy(if (active || busy) 0.34f else 0.22f), topLeft, ellipse, style = line)
                    val sat = mid + Offset(x * kotlin.math.cos(orbitAngle), y * kotlin.math.sin(orbitAngle))
                    val satPrev = mid + Offset(
                        x * kotlin.math.cos(orbitAngle - (if (i == 0) 0.24f else -0.24f)),
                        y * kotlin.math.sin(orbitAngle - (if (i == 0) 0.24f else -0.24f))
                    )
                    drawLine(
                        Brush.linearGradient(listOf(Color.Transparent, color.copy(0.62f)), satPrev, sat),
                        satPrev,
                        sat,
                        trailStroke.width,
                        StrokeCap.Round
                    )
                    drawCircle(color.copy(0.24f), 7.dp.toPx(), sat)
                    drawCircle(color, 2.7.dp.toPx(), sat)
                    drawCircle(Color.White.copy(0.85f), 1.1.dp.toPx(), sat)
                }
            }
        }
    }
}

@Composable
internal fun OrbitControl(
    state: ConnectionState, action: String, glyph: ImageVector, onPress: () -> Unit,
    quiet: Boolean, compact: Boolean, scale: Float, intensity: Float, animationSpeed: Float
) {
    val c = LocalNebulaColors.current
    val type = LocalNebulaTypography.current
    val active = state is ConnectionState.Connected
    val warning = (state as? ConnectionState.Connected)?.isDegraded == true
    val busy = state is ConnectionState.Connecting || state is ConnectionState.Reconnecting || state is ConnectionState.Disconnecting
    val failed = state is ConnectionState.Failed || state is ConnectionState.Error
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val speedMul = animationSpeed.coerceIn(0.5f, 2f)
    val duration = if (quiet) 0 else (310 / speedMul).toInt()
    val ink by animateColorAsState(when {
        failed -> c.statusError
        warning -> c.statusWarning
        busy -> c.connConnecting
        active -> c.connConnected
        else -> c.primary
    }, tween(duration), label = "connectionColor")
    val sweep = animateFloatAsState(if (active) 356f else if (busy) 118f else 258f,
        tween(duration * 2, easing = FastOutSlowInEasing), label = "connectionArc")
    val press = animateFloatAsState(if (pressed) 0.96f else 1f, if (quiet) snap() else Polaris.feedback, label = "tap")
    val orbitPeriodMs = when {
        busy -> (1550 / speedMul).toInt().coerceAtLeast(600)
        active -> (6200 / speedMul).toInt().coerceAtLeast(2200)
        else -> (14500 / speedMul).toInt().coerceAtLeast(5000)
    }
    val wavePeriodMs = (2400 / speedMul).toInt().coerceAtLeast(1000)
    val spinState = remember { mutableFloatStateOf(0f) }
    val waveState = remember { mutableFloatStateOf(0f) }
    val curOrbitPeriod by rememberUpdatedState(orbitPeriodMs)
    val curWavePeriod by rememberUpdatedState(wavePeriodMs)
    val curBusy by rememberUpdatedState(busy)
    val curActive by rememberUpdatedState(active)
    LaunchedEffect(quiet) {
        if (quiet) return@LaunchedEffect
        var lastDraw = 0L
        while (true) withFrameNanos { frame ->
            if (lastDraw == 0L) {
                lastDraw = frame
                return@withFrameNanos
            }
            val elapsed = frame - lastDraw
            val minStepNs = when {
                curBusy -> 16_000_000L
                curActive -> 22_000_000L
                else -> 33_000_000L
            }
            if (elapsed >= minStepNs) {
                val dtMs = (elapsed / 1_000_000f).coerceAtMost(100f)
                spinState.floatValue = (spinState.floatValue + (dtMs / curOrbitPeriod) * 360f) % 360f
                if (curActive || curBusy) {
                    waveState.floatValue = (waveState.floatValue + dtMs / curWavePeriod) % 1f
                }
                lastDraw = frame
            }
        }
    }
    val spin: State<Float>? = if (quiet) null else spinState
    val wavePulse: State<Float>? = if (quiet) null else waveState

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val field = minOf(maxWidth * 0.87f, ((if (compact) 206 else 244) * scale.coerceIn(0.70f, 1.40f)).dp)
        val button = field * 0.68f
        val outside = button.value / (LocalDensity.current.fontScale * type.fontScale) < 144f || action.length > 14
        val tint = when {
            active && !warning -> Polaris.onAccent(c.connConnected)
            failed || warning -> ink
            else -> c.textPrimary
        }
        val fill = if (active && !warning) Brush.linearGradient(listOf(c.connConnected, lerp(c.connConnected, if (tint == Color.Black) Color.White else Color.Black, 0.14f)))
            else Brush.radialGradient(listOf(lerp(c.surfaceElevated, ink, 0.14f), c.surface))
        val rimHighlight = Brush.verticalGradient(listOf(Color.White.copy(if (active) 0.48f else 0.28f), ink.copy(0.48f), c.borderSubtle))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.fillMaxWidth().height(field).orbits(
                    ink, c.accent, quiet, intensity.coerceIn(0f, 2f),
                    phase = { spin?.value ?: 0f },
                    active = active,
                    busy = busy
                ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(field)) {
                    val radius = size.minDimension * 0.407f
                    val deg = spin?.value ?: 0f
                    if (!quiet) {
                        val breath = kotlin.math.cos(deg * 0.0349066f)
                        if (active) {
                            drawCircle(
                                ink.copy(0.13f + breath * 0.055f),
                                radius * (1.02f + breath * 0.025f),
                                style = Stroke(14.dp.toPx())
                            )
                            val wp = wavePulse?.value ?: 0f
                            drawCircle(
                                ink.copy(((1f - wp) * 0.34f).coerceIn(0f, 1f)),
                                radius * (0.98f + wp * 0.24f),
                                style = Stroke(1.8.dp.toPx())
                            )
                        } else if (busy) {
                            val wp = wavePulse?.value ?: 0f
                            drawCircle(
                                ink.copy(((1f - wp) * 0.42f).coerceIn(0f, 1f)),
                                radius * (1.16f - wp * 0.22f),
                                style = Stroke(1.8.dp.toPx())
                            )
                        } else {
                            // Subtle living idle breath
                            drawCircle(
                                ink.copy(0.055f + breath * 0.025f),
                                radius * (1.01f + breath * 0.015f),
                                style = Stroke(8.dp.toPx())
                            )
                        }
                    }
                    drawCircle(ink.copy(0.16f), radius, style = Stroke(2.dp.toPx()))
                    drawCircle(ink.copy(0.24f), radius * 1.1f, style = Stroke(0.85.dp.toPx()))
                    rotate(if (active || busy) deg else deg * 0.35f) {
                        val span = sweep.value
                        val brush = Brush.sweepGradient(listOf(ink, c.accent, ink))
                        drawArc(
                            brush, -90f - span * 0.5f, span, false, center - Offset(radius, radius),
                            Size(radius * 2f, radius * 2f), style = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                        rotate(-span / 2f) {
                            val end = center - Offset(0f, radius)
                            drawCircle(ink.copy(0.28f), 8.5.dp.toPx(), end)
                            drawCircle(ink, 4.dp.toPx(), end)
                            drawCircle(Color.White.copy(0.8f), 1.6.dp.toPx(), end)
                        }
                    }
                    if (busy && !quiet) {
                        // Secondary counter-rotating orbital arc for dynamic connecting energy
                        rotate(-deg * 1.6f) {
                            drawArc(
                                c.accent.copy(0.65f), 20f, 68f, false,
                                center - Offset(radius * 1.1f, radius * 1.1f),
                                Size(radius * 2.2f, radius * 2.2f),
                                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
                Column(Modifier.size(button).graphicsLayer { scaleX = press.value; scaleY = press.value }
                    .clip(CircleShape).background(fill).border(1.2.dp, rimHighlight, CircleShape)
                    .clickable(interactionSource = interaction, indication = null,
                        enabled = state !is ConnectionState.Disconnecting, role = Role.Button, onClick = onPress)
                    .semantics { if (outside) contentDescription = action },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(glyph, null, tint = if (active && !warning) tint else Polaris.ink(c.surface, ink), modifier = Modifier.size(button * 0.33f))
                    if (!outside) {
                        Spacer(Modifier.height(6.dp))
                        Text(action, color = tint, style = type.labelLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(0.85f), textAlign = TextAlign.Center)
                    }
                }
            }
            if (outside) Text(action, style = type.titleSmall, color = c.textPrimary,
                textAlign = TextAlign.Center, modifier = Modifier.clip(CircleShape).clickable(enabled = state !is ConnectionState.Disconnecting,
                    onClick = onPress).padding(horizontal = 16.dp, vertical = 10.dp).clearAndSetSemantics { })
        }
    }
}
