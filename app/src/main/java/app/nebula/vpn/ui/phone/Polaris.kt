package app.nebula.vpn.ui.phone

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.model.Scenery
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
import androidx.compose.ui.geometry.lerp as lerpOffset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.ui.theme.LocalNebulaColors
import app.nebula.vpn.ui.theme.LocalNebulaTypography
import kotlin.math.*

internal object Polaris {
    val unit = 8.dp
    val gutter = unit * 2
    val target = unit * 6
    val radius = unit * 3
    val panel = RoundedCornerShape(radius)
    val inset = RoundedCornerShape(radius - unit)
    val feedback = spring<Float>(dampingRatio = 0.78f, stiffness = 520f)

    fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (max(x, y) + 0.05f) / (min(x, y) + 0.05f)
    }

    fun ink(surface: Color, desired: Color): Color {
        val bg = surface.copy(alpha = 1f)
        if (contrast(bg, desired.compositeOver(bg)) >= 4.5f) return desired
        val limit = if (contrast(bg, Color.White) > contrast(bg, Color.Black)) Color.White else Color.Black
        var low = 0f
        var high = 1f
        repeat(10) {
            val mid = (low + high) / 2f
            if (contrast(bg, lerp(desired.copy(1f), limit, mid)) < 4.5f) low = mid else high = mid
        }
        return lerp(desired.copy(1f), limit, high)
    }
    fun onAccent(fill: Color) = if (contrast(fill, Color.Black) >= contrast(fill, Color.White)) Color.Black else Color.White
    fun time(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return listOf(s / 3600, s / 60 % 60, s % 60).joinToString(":") { it.toString().padStart(2, '0') }
    }
}

internal enum class Phase(val rate: Float) {
    Idle(0.62f), Starting(2.35f), Online(1.25f), Retrying(1.75f), Stopping(0.75f), Failed(0.32f), Degraded(0.65f);
    companion object {
        fun of(state: ConnectionState) = when (state) {
            ConnectionState.Disconnected -> Idle
            ConnectionState.Connecting -> Starting
            ConnectionState.Reconnecting -> Retrying
            ConnectionState.Disconnecting -> Stopping
            is ConnectionState.Connected -> if (state.isDegraded) Degraded else Online
            is ConnectionState.Error, is ConnectionState.Failed -> Failed
        }
    }
}


/** The frame clock only invalidates the draw phase. Paths and brushes are cached across frames. */
@Composable
internal fun PolarisSky(phase: Phase, running: Boolean, modifier: Modifier = Modifier, scenery: Scenery = Scenery.FLOW) {
    if (scenery == Scenery.PLAIN) return
    val c = LocalNebulaColors.current
    val time = remember { mutableFloatStateOf(1.35f) }
    val speed = animateFloatAsState(phase.rate, tween(if (running) 650 else 0, easing = FastOutSlowInEasing), label = "flow")
    val pull = animateFloatAsState(
        if (phase == Phase.Starting || phase == Phase.Retrying) 1f else 0f,
        tween(if (running) 600 else 0),
        label = "pull"
    )
    val pulse = remember { Animatable(1f) }
    var prior by remember { mutableStateOf(phase) }
    LaunchedEffect(phase, running) {
        val success = running && phase == Phase.Online && prior != Phase.Online
        prior = phase
        pulse.snapTo(if (success) 0f else 1f)
        if (success) pulse.animateTo(1f, tween(960, easing = FastOutSlowInEasing))
    }
    val currentPhase by rememberUpdatedState(phase)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var lastDraw = 0L
        val cycle = 2f * PI.toFloat() * 12f
        while (true) withFrameNanos { frame ->
            if (lastDraw == 0L) {
                lastDraw = frame
                return@withFrameNanos
            }
            val elapsed = frame - lastDraw
            // Adaptive frame-pacing avoids redundant 120Hz full-screen redraws on LTPO OLED displays
            // while keeping motion speed identical (30fps calm idle, 45fps online, 60fps active transitions).
            val minStepNs = when {
                pulse.value < 1f || currentPhase == Phase.Starting || currentPhase == Phase.Retrying -> 16_000_000L
                currentPhase == Phase.Online -> 22_000_000L
                else -> 33_000_000L
            }
            if (elapsed >= minStepNs) {
                val dt = elapsed.coerceIn(0L, 100_000_000L)
                time.floatValue = (time.floatValue + dt * 0.00000000145f * speed.value) % cycle
                lastDraw = frame
            }
        }
    }
    val hue = when (phase) {
        Phase.Failed -> c.statusError
        Phase.Degraded -> c.statusWarning
        Phase.Online -> c.connConnected
        else -> c.primary
    }
    Box(modifier.drawWithCache {
        val w = size.width
        val h = minOf(size.height, w * 2.25f)
        val r = w * 0.80f
        val center = Offset(w * 0.5f, h * 0.39f)
        val halo = Brush.radialGradient(listOf(hue.copy(0.32f), c.accent.copy(0.12f), Color.Transparent), center, r)
        val amoledHalo = Brush.radialGradient(listOf(hue.copy(0.18f), c.accent.copy(0.05f), Color.Transparent), center, r * 0.65f)
        val band = Brush.horizontalGradient(listOf(c.accent.copy(0.18f), hue.copy(0.62f), c.accent.copy(0.55f), hue.copy(0.16f)))
        val bandGlow = Brush.horizontalGradient(listOf(Color.Transparent, hue.copy(0.24f), c.accent.copy(0.22f), Color.Transparent))
        val silkBand = Brush.horizontalGradient(listOf(c.accent.copy(0.28f), hue.copy(0.46f), c.accent.copy(0.34f)))
        val path = Path()
        val coreStroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
        val glowStroke = Stroke(5.5.dp.toPx(), cap = StrokeCap.Round)
        val silkStroke = Stroke(20.dp.toPx(), cap = StrokeCap.Round)
        val silkCrest = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round)
        val ripplePrimary = Stroke(2.4.dp.toPx())
        val rippleEcho = Stroke(1.2.dp.toPx())
        val matrixHead = 2.4.dp.toPx()
        val matrixTailStep = 11.dp.toPx()
        val matrixGlyphWidth = 1.6.dp.toPx()
        val grain = List(if (w < 480f) 110 else 640) { Offset(((it * 127 + 13) % 751) / 751f * w, ((it * it * 31 + 7) % 757) / 757f * h) }
        val midHue = lerp(hue, c.accent, 0.5f)
        val clouds = listOf(hue, c.accent, midHue, lerp(hue, Color.White, if (c.isDark) 0.22f else 0.08f)).map { color ->
            Brush.radialGradient(listOf(color.copy(0.56f), color.copy(0.16f), Color.Transparent), Offset.Zero, r * 0.92f)
        }
        val curtain = Brush.verticalGradient(listOf(Color.Transparent, hue.copy(0.42f), c.accent.copy(0.24f), Color.Transparent), 0f, h)
        val curtainCross = Brush.linearGradient(
            listOf(Color.Transparent, c.accent.copy(0.26f), hue.copy(0.32f), Color.Transparent),
            Offset(0f, h * 0.15f),
            Offset(w, h * 0.85f)
        )
        onDrawBehind {
            if (w <= 0f || h <= 0f) return@onDrawBehind
            val t = time.floatValue
            val wave = sin(t)
            val energy = speed.value
            val converge = pull.value
            val brightness = (0.44f + energy * 0.28f + 0.09f * sin(2.5f * t)).coerceIn(0.25f, 1f)
            if (c.isAmoled) {
                if (energy > 0.7f) {
                    drawCircle(amoledHalo, r * 0.65f, center, alpha = (brightness * 0.75f).coerceIn(0f, 1f))
                }
            } else {
                drawCircle(halo, r, center, alpha = brightness)
                drawPoints(grain, PointMode.Points, c.textPrimary.copy(0.022f), 1.2f)
            }
            val level = center.y + h * 0.03f * wave
            when (scenery) {
                Scenery.GRADIENT -> {
                    translate(top = h * 0.18f * wave) { drawRect(curtain, size = size, alpha = brightness) }
                    translate(left = w * 0.10f * cos(t * 0.8f), top = -h * 0.14f * cos(t * 0.9f)) {
                        drawRect(curtainCross, size = size, alpha = brightness * 0.85f)
                    }
                    // Smooth rising ambient bokeh orbs
                    val u = t / (2f * PI.toFloat())
                    for (i in 0 until minOf(22, grain.size)) {
                        val bx = (grain[i].x + sin(t * 0.75f + i) * w * 0.06f + w) % w
                        val by = (grain[i].y - u * h * (0.28f + (i % 3) * 0.14f) + h * 4f) % h
                        val rad = (3.5f + (i % 4) * 2.5f).dp.toPx()
                        val col = if (i % 2 == 0) hue else c.accent
                        val aOrb = (brightness * (0.18f + 0.14f * sin(t * 1.6f + i))).coerceIn(0f, 1f)
                        drawCircle(col.copy(alpha = aOrb), rad, Offset(bx, by))
                    }
                }
                Scenery.GLOW -> {
                    val pulseScale = 0.88f + 0.14f * sin(t * 1.6f) - converge * 0.12f
                    translate(center.x + cos(t * 0.85f) * w * 0.10f, center.y + sin(t * 1.05f) * h * 0.08f) {
                        drawCircle(clouds[0], r * pulseScale, Offset.Zero, alpha = brightness)
                    }
                    translate(center.x - cos(t * 0.65f) * w * 0.16f, center.y - sin(t * 0.75f) * h * 0.12f) {
                        drawCircle(clouds[1], r * 0.80f, Offset.Zero, alpha = brightness * 0.76f)
                    }
                    // Continuous gentle expanding aura rings
                    for (k in 0..2) {
                        val rp = ((t * 0.22f + k * 0.333f) % 1f)
                        val rAlpha = (sin(rp * PI.toFloat()) * brightness * 0.30f).coerceIn(0f, 1f)
                        drawCircle(hue.copy(alpha = rAlpha), w * (0.18f + rp * 0.56f), center, style = rippleEcho)
                    }
                }
                Scenery.MESH -> {
                    repeat(4) { i ->
                        val a = t * (0.65f + i * 0.14f) + i * 1.57f
                        val spread = 1f - converge * 0.35f
                        translate(
                            center.x + cos(a) * w * 0.36f * spread,
                            center.y + sin(a * 1.4f + i) * h * 0.24f * spread
                        ) {
                            drawCircle(clouds[i], r * (0.78f + 0.12f * sin(t + i)), Offset.Zero, alpha = brightness * 0.88f)
                        }
                    }
                    // Floating luminous stardust across the mesh
                    val u = t / (2f * PI.toFloat())
                    for (i in 0 until minOf(28, grain.size)) {
                        val px = (grain[i].x + u * w * (0.18f + (i % 3) * 0.10f)) % w
                        val py = (grain[i].y + sin(t * 1.1f + i) * h * 0.04f + h) % h
                        val aDot = (brightness * (0.30f + 0.40f * (0.5f + 0.5f * sin(t * 2f + i)))).coerceIn(0f, 1f)
                        drawCircle(if (i % 2 == 0) Color.White else hue, (1.2f + (i % 3) * 0.7f).dp.toPx(), Offset(px, py), alpha = aDot)
                    }
                }
                Scenery.SPACE -> {
                    val count = minOf(96, grain.size)
                    for (i in 0 until count) {
                        val depth = 0.45f + (i % 4) * 0.25f
                        val driftX = (grain[i].x + t * w * 0.018f * depth + sin(t * 0.6f + i) * w * 0.02f) % w
                        val driftY = (grain[i].y + cos(t * 0.5f + i * 1.3f) * h * 0.025f + h) % h
                        val basePoint = Offset(if (driftX < 0f) driftX + w else driftX, driftY)
                        val point = if (converge > 0.01f) lerpOffset(basePoint, center, converge * 0.18f * depth) else basePoint
                        val twinkle = (0.35f + 0.65f * (0.5f + 0.5f * sin(t * (2.2f + (i % 3)) + i * 1.7f))) * brightness
                        val radius = (0.85f + (i % 3) * 0.65f).dp.toPx()
                        val starColor = when {
                            i % 7 == 0 -> hue
                            i % 5 == 0 -> c.accent
                            else -> c.textPrimary
                        }
                        if (i % 9 == 0) {
                            drawCircle(starColor.copy(alpha = (twinkle * 0.28f).coerceIn(0f, 1f)), radius * 3.1f, point)
                        }
                        drawCircle(starColor, radius, point, alpha = twinkle.coerceIn(0f, 1f))
                    }
                    // Subtle periodic shooting star across the upper sky
                    val meteorPhase = (t * 0.38f) % 1f
                    if (meteorPhase < 0.28f) {
                        val p = meteorPhase / 0.28f
                        val mx = w * (0.12f + p * 0.78f)
                        val my = h * (0.09f + p * 0.26f)
                        val tail = Offset(mx - w * 0.13f, my - h * 0.045f)
                        val head = Offset(mx, my)
                        val mAlpha = sin(p * PI.toFloat()) * brightness * 0.9f
                        drawLine(
                            Brush.linearGradient(listOf(Color.Transparent, hue.copy(mAlpha), Color.White.copy(mAlpha)), tail, head),
                            tail,
                            head,
                            2.dp.toPx(),
                            StrokeCap.Round
                        )
                        drawCircle(Color.White.copy(mAlpha), 2.2.dp.toPx(), head)
                    }
                }
                Scenery.SAKURA -> {
                    val count = minOf(56, grain.size)
                    val u = t / (2f * PI.toFloat())
                    for (i in 0 until count) {
                        val depth = 0.65f + (i % 3) * 0.35f
                        val x = (grain[i].x + u * w * 0.38f * depth + sin(t * 1.4f + i) * w * 0.07f) % w
                        val y = (grain[i].y + u * h * (0.65f + (i % 3) * 0.32f)) % h
                        val point = Offset(if (x < 0f) x + w else x, y)
                        val b = (brightness * (0.62f + 0.38f * sin(i + t * 2.4f))).coerceIn(0f, 1f)
                        val petal = (2.4f + (i % 3) * 1.2f).dp.toPx()
                        // 3D tumble illusion by oscillating apparent petal width
                        val tumble = 0.42f + 0.58f * abs(cos(t * 1.8f + i * 0.9f))
                        val tint = if (i % 3 == 0) Color(0xFFFFC5DF) else Color(0xFFFF88BE)
                        rotate(i * 47f + t * 62f * (if (i % 2 == 0) 1f else -1f), point) {
                            drawOval(tint, point - Offset(petal * 1.5f * tumble, petal * 0.8f), androidx.compose.ui.geometry.Size(petal * 3.0f * tumble, petal * 1.6f), alpha = b)
                            drawOval(Color.White.copy(alpha = b * 0.42f), point - Offset(petal * 0.7f * tumble, petal * 0.35f), androidx.compose.ui.geometry.Size(petal * 1.3f * tumble, petal * 0.65f))
                        }
                    }
                }
                Scenery.SNOW -> {
                    val count = minOf(84, grain.size)
                    val u = t / (2f * PI.toFloat())
                    for (i in 0 until count) {
                        val layer = i % 3
                        val speedY = 0.38f + layer * 0.26f
                        val x = (grain[i].x + sin(t * (0.85f + layer * 0.2f) + i) * w * 0.055f + w) % w
                        val y = (grain[i].y + u * h * speedY) % h
                        val point = Offset(x, y)
                        val flake = (1.1f + layer * 0.95f).dp.toPx()
                        val b = (brightness * (0.42f + layer * 0.24f)).coerceIn(0f, 1f)
                        val color = if (i % 5 == 0) lerp(Color.White, c.accent, 0.35f) else c.textPrimary
                        if (layer == 2) drawCircle(color.copy(alpha = b * 0.22f), flake * 2.2f, point)
                        drawCircle(color, flake, point, alpha = b)
                    }
                }
                Scenery.MATRIX -> {
                    val cols = minOf(40, grain.size)
                    val u = t / (2f * PI.toFloat())
                    for (i in 0 until cols) {
                        val x = ((i + 0.5f) / cols) * w
                        val colSpeed = 0.75f + (i % 4) * 0.32f
                        val y = (grain[i].y + u * h * colSpeed) % (h + matrixTailStep * 8f)
                        val headColor = lerp(hue, Color.White, 0.58f)
                        drawCircle(headColor.copy(alpha = (brightness * 0.92f).coerceIn(0f, 1f)), matrixHead, Offset(x, y))
                        for (j in 1..8) {
                            val py = y - j * matrixTailStep
                            if (py < -matrixTailStep || py > h) continue
                            val fade = (1f - j / 9f) * brightness * 0.85f
                            val p = Offset(x, py)
                            val col = (if (j <= 2) hue else lerp(hue, c.accent, 0.35f)).copy(alpha = fade.coerceIn(0f, 1f))
                            if ((i + j + (t * 4f).toInt()) % 3 == 0) {
                                drawCircle(col, 2.2.dp.toPx(), p, style = coreStroke)
                            } else {
                                drawLine(col, p - Offset(0f, 3.dp.toPx()), p + Offset(0f, 3.5.dp.toPx()), matrixGlyphWidth, StrokeCap.Round)
                            }
                        }
                    }
                }
                Scenery.PLAIN -> Unit
                Scenery.FLOW, Scenery.SILK -> {
                    val count = if (scenery == Scenery.SILK) 9 else 14
                    val half = (count - 1) / 2f
                    val squeeze = 1f - converge * 0.42f
                    for (i in 0 until count) {
                        val offsetIndex = i - half
                        val phaseShift = t + offsetIndex * 0.16f
                        val d = offsetIndex * h * (if (scenery == Scenery.SILK) 0.022f else 0.015f) * squeeze
                        val y = level + d
                        path.reset()
                        path.moveTo(-w * 0.04f, y + h * 0.085f * cos(phaseShift))
                        path.cubicTo(
                            w * 0.24f, level - d * 0.9f + h * 0.19f * sin(phaseShift),
                            w * 0.36f, center.y + d * 0.35f * cos(phaseShift * 0.8f),
                            w * 0.52f, center.y + d * 0.22f
                        )
                        path.cubicTo(
                            w * 0.72f, center.y - d * 0.85f,
                            w * 0.84f, level - h * 0.19f * cos(phaseShift * 1.1f),
                            w * 1.04f, y + h * 0.09f * sin(phaseShift + 1.1f)
                        )
                        val ribbonFade = (1f - abs(offsetIndex) / (half + 1.6f)).coerceIn(0.28f, 1f)
                        if (scenery == Scenery.SILK) {
                            drawPath(path, silkBand, alpha = (brightness * 0.34f * ribbonFade).coerceIn(0f, 1f), style = silkStroke)
                            drawPath(path, band, alpha = (brightness * 0.55f * ribbonFade).coerceIn(0f, 1f), style = silkCrest)
                        } else {
                            if (i % 2 == 0) {
                                drawPath(path, bandGlow, alpha = (brightness * 0.52f * ribbonFade).coerceIn(0f, 1f), style = glowStroke)
                            }
                            drawPath(path, band, alpha = (brightness * 0.86f * ribbonFade).coerceIn(0f, 1f), style = coreStroke)
                        }
                    }
                    // Smoothly gliding luminous energy particles traveling across the flow streams
                    val u = t / (2f * PI.toFloat())
                    for (i in 0 until 24) {
                        val px = ((u * (0.45f + (i % 4) * 0.22f) + i * 0.173f) % 1.12f - 0.06f) * w
                        val lane = ((i % 9) - 4f) * h * 0.022f * squeeze
                        val py = center.y + lane + sin(px / w * 6.283f + t + i * 0.5f) * h * 0.075f
                        val pCol = if (i % 3 == 0) Color.White else if (i % 2 == 0) hue else c.accent
                        val pAlpha = (brightness * (0.45f + 0.45f * sin(px / w * PI.toFloat()).coerceAtLeast(0f))).coerceIn(0f, 1f)
                        val pRad = (1.4f + (i % 3) * 0.75f).dp.toPx()
                        drawCircle(pCol.copy(alpha = pAlpha * 0.32f), pRad * 2.8f, Offset(px, py))
                        drawCircle(pCol, pRad, Offset(px, py), alpha = pAlpha)
                    }
                }
            }
            if (pulse.value < 1f) {
                val p = pulse.value
                drawCircle(hue.copy(((1f - p) * 0.62f).coerceIn(0f, 1f)), w * (0.18f + p * 0.68f), center, style = ripplePrimary)
                val echo = (p - 0.14f).coerceIn(0f, 1f)
                if (echo > 0f) {
                    drawCircle(c.accent.copy(((1f - echo) * 0.38f).coerceIn(0f, 1f)), w * (0.16f + echo * 0.56f), center, style = rippleEcho)
                }
            }
        }
    })
}

@Composable
internal fun TimerStatus(seconds: Long, status: String, phase: Phase, quiet: Boolean, compact: Boolean,
    timer: Boolean = true, badge: Boolean = true, onlineColor: Color = LocalNebulaColors.current.connConnected) {
    val c = LocalNebulaColors.current
    val type = LocalNebulaTypography.current
    val shade = when (phase) {
        Phase.Online -> onlineColor
        Phase.Failed -> c.statusError
        Phase.Idle -> c.textSecondary
        else -> c.statusWarning
    }
    val pill = shade.copy(0.12f).compositeOver(c.surface)
    val ink = Polaris.ink(pill, shade)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (timer) BoxWithConstraints {
            val font = minOf(if (compact) 36f else 48f, maxWidth.value / (4.85f * LocalDensity.current.fontScale))
            Text(Polaris.time(seconds), color = Polaris.ink(c.background, c.textPrimary),
                style = type.displayLarge.copy(fontSize = font.sp, lineHeight = (font * 1.18f).sp,
                    fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum"),
                maxLines = 1, softWrap = false)
        }
        if (timer && badge) Spacer(Modifier.height(Polaris.unit))
        if (badge) Row(Modifier.clip(CircleShape).background(pill)
            .border(with(LocalDensity.current) { 1f.toDp() }, shade.copy(0.28f), CircleShape)
            .then(if (quiet) Modifier else Modifier.animateContentSize(spring(stiffness = 460f)))
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val syncing = !quiet && (phase == Phase.Starting || phase == Phase.Retrying || phase == Phase.Stopping)
            val spinAngle = if (syncing) rememberInfiniteTransition(label = "pillSync").animateFloat(
                0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "pillSpin"
            ) else null
            Icon(when(phase) {
                Phase.Online -> Icons.Default.VerifiedUser
                Phase.Idle -> Icons.Default.PowerSettingsNew
                Phase.Degraded, Phase.Failed -> Icons.Default.WarningAmber
                else -> Icons.Default.Sync
            }, null, tint = ink, modifier = Modifier.size(16.dp).graphicsLayer {
                rotationZ = spinAngle?.value ?: 0f
            })
            Spacer(Modifier.width(6.dp))
            Text(status, style = type.labelMedium, color = ink)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ServerDock(name: String, protocol: String, flag: String?, ping: Long?, favorite: Boolean,
    busy: Boolean, unit: String, change: String, test: String, star: String,
    open: () -> Unit, measure: () -> Unit, toggle: () -> Unit, quiet: Boolean = false) {
    val card = remember { MutableInteractionSource() }
    val starButton = remember { MutableInteractionSource() }
    val c = LocalNebulaColors.current
    val t = LocalNebulaTypography.current
    val bg = c.surface
    val ink = Polaris.ink(bg, c.primary)
    val border = BorderStroke(with(LocalDensity.current) { 1f.toDp() },
        Brush.verticalGradient(listOf(c.textPrimary.copy(0.40f), c.borderSubtle)))
    val alpha by animateFloatAsState(if (busy) 0.5f else 1f, label = "ping")
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Polaris.unit)) {
        Row(Modifier.weight(1f).fillMaxHeight().heightIn(min = 72.dp).pressScale(card, quiet).clip(Polaris.panel)
            .background(bg).border(border, Polaris.panel)
            .combinedClickable(interactionSource = card, indication = LocalIndication.current, role = Role.Button, onClickLabel = change, onLongClickLabel = test,
                onClick = open, onLongClick = if (busy) null else measure)
            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (flag != null && LocalDensity.current.fontScale < 1.25f) {
                Text(flag, color = Polaris.ink(bg, c.textPrimary), fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = t.titleSmall, fontWeight = FontWeight.Bold,
                    color = Polaris.ink(bg, c.textPrimary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(protocol, style = t.labelSmall, color = Polaris.ink(bg, c.textSecondary),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (ping != null || busy) {
                        val tone = when {
                            ping == null || ping < 0 -> c.statusError
                            ping < 120 -> c.statusOk
                            ping < 250 -> c.statusWarning
                            else -> c.statusError
                        }
                        Text("  ·  " + (ping?.takeIf { it >= 0 }?.let { "$it $unit" } ?: "—"),
                            style = t.labelSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1, color = Polaris.ink(bg, tone).copy(alpha))
                    }
                }
            }
            Icon(Icons.Default.KeyboardArrowUp, null, tint = ink)
        }
        Box(Modifier.width(72.dp).fillMaxHeight().pressScale(starButton, quiet).clip(Polaris.panel).background(bg).border(border, Polaris.panel)
            .clickable(interactionSource = starButton, indication = LocalIndication.current, role = Role.Button, onClick = toggle), contentAlignment = Alignment.Center) {
            Icon(if (favorite) Icons.Default.Star else Icons.Default.StarBorder, star,
                tint = if (favorite) Polaris.ink(bg, c.statusWarning) else ink, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun Modifier.pressScale(source: MutableInteractionSource, quiet: Boolean): Modifier {
    if (quiet) return this
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.97f else 1f, spring(0.82f, 600f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
internal fun RateSummary(stats: TrafficStats, title: String, down: String, up: String, expanded: Boolean, toggle: () -> Unit) {
    val c = LocalNebulaColors.current
    val t = LocalNebulaTypography.current
    val rx = remember(stats.downloadSpeedBps) { NebulaFormatters.formatSpeed(stats.downloadSpeedBps) }
    val tx = remember(stats.uploadSpeedBps) { NebulaFormatters.formatSpeed(stats.uploadSpeedBps) }
    Row(Modifier.fillMaxWidth().clip(Polaris.panel).background(c.surface)
        .clickable(role = Role.Button, onClickLabel = title, onClick = toggle)
        .heightIn(min = Polaris.target).padding(horizontal = Polaris.gutter),
        verticalAlignment = Alignment.CenterVertically) {
        if (expanded) Text(title, color = c.textPrimary, style = t.titleSmall, modifier = Modifier.weight(1f))
        else {
            val style = t.labelLarge.copy(fontFeatureSettings = "tnum")
            Icon(Icons.Default.ArrowDownward, down, tint = Polaris.ink(c.surface, c.chartDownload), modifier = Modifier.size(18.dp))
            Text(rx, style = style, color = c.textPrimary, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Icon(Icons.Default.ArrowUpward, up, tint = Polaris.ink(c.surface, c.chartUpload), modifier = Modifier.size(18.dp))
            Text(tx, style = style, color = c.textPrimary, modifier = Modifier.weight(1f).padding(start = 4.dp))
        }
        Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = c.textSecondary)
    }
}
