package app.nebula.vpn.ui.appearance

import android.graphics.ImageDecoder
import android.graphics.drawable.*
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.nebula.vpn.core.model.*
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.theme.*
import com.airbnb.lottie.*
import kotlinx.coroutines.*
import kotlin.math.*

@Composable
internal fun StudioControl(design: ButtonDesign, state: ConnectionState, action: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector, quiet: Boolean, compact: Boolean, click: () -> Unit) {
    val c = NebulaTheme.colors
    val t = LocalThemeConfig.current
    if (design.face == Face.AURA) {
        OrbitControl(state, action, icon, click, quiet, compact, design.scale, t.connectControlGlowIntensity, t.connectAnimationSpeed)
        return
    }
    val phase = Phase.of(state)
    val index = when (phase) {
        Phase.Online, Phase.Degraded -> 2
        Phase.Starting, Phase.Retrying, Phase.Stopping -> 1
        else -> 0
    }
    val ink = when (phase) {
        Phase.Failed -> c.statusError
        Phase.Degraded -> c.statusWarning
        Phase.Online -> c.connConnected
        else -> c.primary
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !quiet) .955f else 1f,
        if (quiet) snap() else spring(.7f, 520f), label = "button press")
    val travel = animateFloatAsState(index / 2f, if (quiet) snap() else spring(.64f, 210f), label = "switch")
    val animActive = !quiet && !(design.face == Face.CUSTOM && design.slots.getOrNull(index) != null)
    val angleState = remember { mutableFloatStateOf(0f) }
    val curIndex by rememberUpdatedState(index)
    LaunchedEffect(animActive) {
        if (!animActive) return@LaunchedEffect
        var lastDraw = 0L
        val twoPi = 2f * PI.toFloat()
        while (true) withFrameNanos { frame ->
            if (lastDraw == 0L) {
                lastDraw = frame
                return@withFrameNanos
            }
            val elapsed = frame - lastDraw
            val minStepNs = when (curIndex) {
                1 -> 16_000_000L
                2 -> 22_000_000L
                else -> 33_000_000L
            }
            if (elapsed >= minStepNs) {
                val dtMs = (elapsed / 1_000_000f).coerceAtMost(100f)
                val periodMs = when (curIndex) {
                    1 -> 1300f
                    2 -> 3400f
                    else -> 5600f
                }
                angleState.floatValue = (angleState.floatValue + (dtMs / periodMs) * twoPi) % twoPi
                lastDraw = frame
            }
        }
    }
    val angle: State<Float>? = if (animActive) angleState else null
    Column(Modifier.fillMaxWidth().clip(Polaris.panel).clickable(source, null, role = Role.Button, onClick = click)
        .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val asset = design.slots.getOrNull(index)
        Box(Modifier.size((if (compact) 155 else 188).dp * design.scale)
            .graphicsLayer { scaleX = scale; scaleY = scale }, contentAlignment = Alignment.Center) {
            if (design.face == Face.CUSTOM && asset != null) {
                key(asset) { StickerPlayer(asset, quiet, icon, ink) }
            } else {
                val face = if (design.face == Face.CUSTOM) Face.CLASSIC else design.face
                FaceDrawing(face, ink, { travel.value }, { angle?.value ?: 0f }, index == 1)
                if (face in listOf(Face.CLASSIC, Face.GLASS, Face.MINIMAL, Face.MONOLITH)) {
                    Icon(icon, null, tint = if (face == Face.CLASSIC && index == 2) Polaris.onAccent(ink)
                        else Polaris.ink(c.surface, ink), modifier = Modifier.fillMaxSize(.29f))
                }
            }
        }
        Text(action, style = NebulaTheme.typography.titleMedium, color = c.textPrimary)
    }
}

@Composable
private fun StickerPlayer(id: String, quiet: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, ink: Color) {
    val context = LocalContext.current
    var drawable by remember(id) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(id) {
        drawable = withContext(Dispatchers.IO) {
            runCatching {
                val file = context.assetFile(id)
                when {
                    id.endsWith(".json") -> LottieDrawable().apply {
                        setComposition(requireNotNull(composition(file)))
                        repeatCount = LottieDrawable.INFINITE
                    }
                    Build.VERSION.SDK_INT >= 28 -> ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                        val max = maxOf(info.size.width, info.size.height)
                        if (max > 640) decoder.setTargetSize(maxOf(1, info.size.width * 640 / max), maxOf(1, info.size.height * 640 / max))
                    }.also { if (it is AnimatedImageDrawable) it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE }
                    else -> Drawable.createFromPath(file.path)
                }
            }.getOrNull()
        }
    }
    val image = drawable
    if (image == null) Icon(icon, null, tint = ink, modifier = Modifier.fillMaxSize(.32f))
    else {
        AndroidView(factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            modifier = Modifier.fillMaxSize(), update = { if (it.drawable !== image) it.setImageDrawable(image) },
            onRelease = { it.setImageDrawable(null) })
        DisposableEffect(image, quiet) {
            if (quiet) {
                (image as? AnimatableDrawable)?.stop()
                if (image is LottieDrawable) image.progress = .5f
            } else (image as? AnimatableDrawable)?.start()
            onDispose { (image as? AnimatableDrawable)?.stop() }
        }
    }
}

private typealias AnimatableDrawable = android.graphics.drawable.Animatable

@Composable
internal fun FaceDrawing(face: Face, ink: Color, amount: () -> Float, angle: () -> Float, busy: Boolean = false) {
    val c = NebulaTheme.colors
    Box(Modifier.fillMaxSize().drawWithCache {
        val u = size.minDimension / 200f
        val dark = Color(0xff0d1520)
        val metal = Brush.linearGradient(listOf(Color(0xff728599), Color(0xff182230), Color(0xff3c4c5d)), Offset(0f, 0f), Offset(200f, 200f))
        val specularEdge = Brush.verticalGradient(listOf(Color.White.copy(0.45f), Color.Transparent), 0f, 110f)
        val light = Brush.linearGradient(listOf(Color.White, Color(0xffb4c4d4), Color(0xfff4f8ff)), Offset(56f, 44f), Offset(122f, 162f))
        val glass = Brush.linearGradient(listOf(Color.White.copy(.46f), ink.copy(.22f), c.surface.copy(.78f)), Offset(20f, 8f), Offset(164f, 178f))
        val sweepSheen = Brush.sweepGradient(listOf(ink.copy(0.05f), ink.copy(0.75f), c.accent.copy(0.72f), Color.White.copy(0.45f), ink.copy(0.05f)), Offset(100f, 100f))
        val glow = Brush.radialGradient(listOf(ink.copy(.58f), c.accent.copy(.20f), Color.Transparent), Offset(100f, 100f), 100f)
        val center = Offset(100f, 100f)
        val path = Path()
        val hair = Stroke(1.45f)
        val ring = Stroke(3.2f, cap = StrokeCap.Round)
        val softRing = Stroke(7f, cap = StrokeCap.Round)
        onDrawBehind {
            val a = angle()
            val v = amount().coerceIn(0f, 1f)
            val deg = a * 57.29578f
            val breath = .5f + .5f * cos(a)
            val pulseWave = (a / (2f * PI.toFloat())) % 1f
            withTransform({
                translate((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
                scale(u, u, Offset.Zero)
            }) {
                drawCircle(glow, 96f + breath * 4f, center, alpha = (.22f + .44f * v + .18f * breath).coerceIn(0f, 1f))
                when (face) {
                    Face.SWITCH -> {
                        val knob = Offset(61f + 78f * v, 100f)
                        drawRoundRect(metal, Offset(3f, 47f), Size(194f, 106f), CornerRadius(54f))
                        drawRoundRect(specularEdge, Offset(3f, 47f), Size(194f, 106f), CornerRadius(54f), style = hair)
                        drawRoundRect(dark, Offset(7f, 51f), Size(186f, 98f), CornerRadius(50f))
                        // Glowing filled power track
                        drawRoundRect(ink.copy(.10f + .58f * v), Offset(12f, 56f), Size(176f, 88f), CornerRadius(44f))
                        // Active status LED on left / off ring on right
                        drawCircle(Color.White.copy(0.28f + 0.55f * v), 5f, Offset(36f, 100f))
                        if (v > 0.5f) drawCircle(ink.copy(0.45f + 0.3f * breath), 11f, Offset(36f, 100f))
                        drawCircle(Color.White.copy(0.22f * (1f - v)), 6f, Offset(164f, 100f), style = hair)
                        // Tactile brushed knob
                        drawCircle(Color.Black.copy(.42f), 41f, knob + Offset(0f, 4f))
                        drawCircle(light, 39f, knob)
                        drawCircle(Color.White.copy(.65f), 38f, knob, style = hair)
                        drawCircle(dark.copy(.35f), 31f, knob, style = hair)
                        for (i in -1..1) drawLine(
                            lerp(dark.copy(.56f), ink, v * 0.45f),
                            knob + Offset(i * 6.5f, -9f),
                            knob + Offset(i * 6.5f, 9f),
                            2.2f,
                            StrokeCap.Round
                        )
                    }
                    Face.LEVER -> {
                        drawCircle(metal, 86f, center)
                        drawCircle(specularEdge, 86f, center, style = hair)
                        drawCircle(dark, 81f, center)
                        // Segmented arc gauge
                        for (i in -5..5) {
                            val lit = i <= v * 10f - 5f
                            rotate(i * 12f, center) {
                                if (lit) drawLine(ink.copy(0.32f), Offset(100f, 22f), Offset(100f, 35f), 6f, StrokeCap.Round)
                                drawLine(if (lit) ink else Color.White.copy(0.18f), Offset(100f, 24f), Offset(100f, 34f), 3.2f, StrokeCap.Round)
                            }
                        }
                        val pivot = Offset(100f, 120f)
                        drawCircle(metal, 44f, pivot)
                        drawCircle(Color(0xff080d14), 35f, pivot)
                        drawCircle(ink.copy(0.22f + 0.35f * v), 35f, pivot, style = hair)
                        rotate((v - .5f) * 94f, pivot) {
                            drawRoundRect(light, Offset(89f, 52f), Size(22f, 80f), CornerRadius(11f))
                            drawCircle(Color.Black.copy(.35f), 29f, Offset(100f, 62f) + Offset(0f, 3f))
                            drawCircle(dark, 28f, Offset(100f, 60f))
                            drawCircle(ink, 24f, Offset(100f, 60f))
                            if (v > 0.7f) drawCircle(ink.copy(0.24f * breath), 32f, Offset(100f, 60f))
                            drawCircle(Color.White.copy(.65f), 7.5f, Offset(92f, 52f))
                        }
                    }
                    Face.CRYSTAL -> {
                        val bob = sin(a * 1.0f) * 6.5f
                        val top = Offset(100f, 18f + bob)
                        val bottom = Offset(100f, 182f + bob)
                        val ringCenter = Offset(100f, 102f + bob * 0.4f)

                        // Back half of 3D tilted orbital ring (behind crystal)
                        rotate(-18f, ringCenter) {
                            drawArc(
                                ink.copy(0.26f + 0.24f * v),
                                180f, 180f, false,
                                ringCenter - Offset(84f, 20f),
                                Size(168f, 40f),
                                style = Stroke(1.8f)
                            )
                        }

                        // True 3D rotating octahedral crystal (4 equatorial vertices spinning around Y axis)
                        val rx = 56f
                        val ryTilt = 11f
                        val cy = 100f + bob * 0.65f
                        val vx = FloatArray(4)
                        val vy = FloatArray(4)
                        val vz = FloatArray(4)
                        for (k in 0..3) {
                            val theta = a + k * (PI.toFloat() * 0.5f)
                            vx[k] = 100f + rx * cos(theta)
                            vz[k] = sin(theta)
                            vy[k] = cy + ryTilt * vz[k]
                        }

                        // Sort 4 faces back-to-front by average Z so front facets cleanly occlude rear facets
                        val faceOrder = (0..3).sortedBy { k ->
                            val next = (k + 1) % 4
                            (vz[k] + vz[next]) * 0.5f
                        }

                        for (k in faceOrder) {
                            val next = (k + 1) % 4
                            val midZ = (vz[k] + vz[next]) * 0.5f
                            val midX = ((vx[k] + vx[next]) * 0.5f - 100f) / rx
                            val lightFactor = ((0.55f + 0.30f * midZ - 0.28f * midX)).coerceIn(0.18f, 1f)
                            val baseUpper = lerp(lerp(ink, c.accent, 0.25f), Color.White, lightFactor * 0.36f)
                            val baseLower = lerp(lerp(ink, dark, 0.35f), c.accent, lightFactor * 0.30f)
                            val faceAlpha = (if (midZ >= 0f) 0.72f + 0.24f * v else 0.34f + 0.20f * v).coerceIn(0f, 1f)

                            // Upper triangular facet
                            path.reset()
                            path.moveTo(top.x, top.y)
                            path.lineTo(vx[k], vy[k])
                            path.lineTo(vx[next], vy[next])
                            path.close()
                            drawPath(path, baseUpper, alpha = faceAlpha)
                            if (midZ >= -0.15f) {
                                drawPath(path, Color.White.copy(alpha = 0.30f + 0.35f * lightFactor), style = hair)
                            }

                            // Lower triangular facet
                            path.reset()
                            path.moveTo(bottom.x, bottom.y)
                            path.lineTo(vx[k], vy[k])
                            path.lineTo(vx[next], vy[next])
                            path.close()
                            drawPath(path, baseLower, alpha = (faceAlpha * 0.88f).coerceIn(0f, 1f))
                            if (midZ >= -0.15f) {
                                drawPath(path, Color.White.copy(alpha = 0.22f + 0.26f * lightFactor), style = hair)
                            }
                        }

                        // Glowing inner prismatic core
                        drawCircle(Color.White.copy(0.28f + 0.36f * (0.4f + 0.6f * v) * breath), 16f, Offset(100f, cy))
                        drawCircle(ink.copy(0.32f + 0.28f * breath), 26f, Offset(100f, cy))

                        // Front half of 3D tilted orbital ring + orbiting luminous satellite
                        rotate(-18f, ringCenter) {
                            drawArc(
                                Brush.horizontalGradient(listOf(ink.copy(0.35f), Color.White.copy(0.8f), c.accent.copy(0.65f))),
                                0f, 180f, false,
                                ringCenter - Offset(84f, 20f),
                                Size(168f, 40f),
                                style = Stroke(2.2f, cap = StrokeCap.Round)
                            )
                            val satAngle = a * 1.5f
                            val satPos = ringCenter + Offset(84f * cos(satAngle), 20f * sin(satAngle))
                            drawCircle(ink.copy(0.35f), 8f, satPos)
                            drawCircle(Color.White, 3.2f, satPos)
                        }

                        // Continuously rising luminous energy motes around the crystal
                        repeat(20) { i ->
                            val p = (a / (2f * PI.toFloat()) + i * .193f) % 1f
                            val moteAlpha = ((0.35f + v * 0.65f) * sin(p * PI.toFloat())).coerceIn(0f, 1f)
                            drawCircle(
                                if (i % 3 == 0) Color.White else if (i % 2 == 0) ink else c.accent,
                                1.3f + (i % 3) * 1.15f,
                                Offset(100f + 78f * sin(i * 6.7f + a * 1.2f), 184f - p * 166f),
                                alpha = moteAlpha
                            )
                        }
                    }
                    Face.CAT, Face.ROBOT -> translate(top = sin(a) * 5f) {
                        val cat = face == Face.CAT
                        val shell = if (cat) ink else Color(0xffe6edf6)
                        if (cat) {
                            for (x in listOf(46f, 154f)) {
                                path.reset(); path.moveTo(x, 22f); path.lineTo(x - 24f, 86f); path.lineTo(x + 24f, 86f); path.close()
                                drawPath(path, shell)
                                path.reset(); path.moveTo(x, 38f); path.lineTo(x - 11f, 74f); path.lineTo(x + 11f, 74f); path.close()
                                drawPath(path, dark.copy(0.5f))
                            }
                        } else {
                            drawLine(shell, Offset(100f, 34f), center, 5f)
                            drawCircle(ink.copy(0.32f + 0.35f * breath), 15f, Offset(100f, 29f))
                            drawCircle(ink, 9.5f, Offset(100f, 29f))
                            drawCircle(Color.White.copy(0.8f), 3f, Offset(97f, 26f))
                        }
                        drawRoundRect(shell, Offset(17f, 55f), Size(166f, 116f), CornerRadius(if (cat) 54f else 34f))
                        drawRoundRect(specularEdge, Offset(17f, 55f), Size(166f, 116f), CornerRadius(if (cat) 54f else 34f), style = hair)
                        drawRoundRect(dark, Offset(31f, 72f), Size(138f, 80f), CornerRadius(32f))
                        // Subtle visor reflection
                        drawLine(Color.White.copy(0.14f), Offset(46f, 82f), Offset(92f, 82f), 3f, StrokeCap.Round)
                        // Expressive animated eyes (periodic blink, scanning when busy, happy glow when online)
                        val blink = !busy && sin(a * 0.5f) > 0.97f
                        for (x in listOf(73f, 127f)) {
                            val eye = Offset(x + if (busy) 9f * sin(a * 2f) else 0f, 105f)
                            if (blink) {
                                drawLine(ink, eye - Offset(9f, 0f), eye + Offset(9f, 0f), 4f, StrokeCap.Round)
                            } else if (v > 0.85f && !busy) {
                                drawArc(ink, 195f, 150f, false, eye - Offset(11f, 8f), Size(22f, 18f), style = Stroke(5.5f, cap = StrokeCap.Round))
                            } else {
                                val hEye = 3f + 9f * v
                                drawLine(ink, eye - Offset(0f, hEye), eye + Offset(0f, hEye), 11f, StrokeCap.Round)
                                drawCircle(Color.White.copy(0.7f), 2.5f, eye + Offset(-2.5f, -hEye * 0.45f))
                            }
                        }
                        drawArc(ink, 20f, 140f, false, Offset(88f, 118f), Size(24f, 14f + 4f * v), style = ring)
                    }
                    Face.MONOLITH -> {
                        drawRoundRect(metal, Offset(20f, 20f), Size(160f, 160f), CornerRadius(36f))
                        drawRoundRect(specularEdge, Offset(20f, 20f), Size(160f, 160f), CornerRadius(36f), style = hair)
                        drawRoundRect(c.surface, Offset(24f, 24f), Size(152f, 152f), CornerRadius(32f))
                        val barHalf = 18f + 34f * v
                        if (v > 0.2f) {
                            drawLine(ink.copy(0.28f + 0.22f * breath), Offset(100f - barHalf, 156f), Offset(100f + barHalf, 156f), 10f, StrokeCap.Round)
                        }
                        drawLine(ink, Offset(100f - barHalf, 156f), Offset(100f + barHalf, 156f), 4.2f, StrokeCap.Round)
                    }
                    Face.MINIMAL -> {
                        drawCircle(ink.copy(.22f), 82f, center, style = hair)
                        drawCircle(ink.copy(.78f), 70f, center, style = Stroke(2f))
                        if (v > 0.7f) {
                            drawCircle(ink.copy(((1f - pulseWave) * 0.42f).coerceIn(0f, 1f)), 70f + pulseWave * 24f, center, style = hair)
                        }
                        val orbitPos = center + Offset(82f * cos(a), 82f * sin(a))
                        drawCircle(ink.copy(0.28f), 7f, orbitPos)
                        drawCircle(ink, 3.2f, orbitPos)
                    }
                    Face.GLASS -> {
                        drawCircle(glass, 83f, center)
                        rotate(deg, center) {
                            drawCircle(sweepSheen, 83f, center, alpha = 0.48f + 0.42f * v, style = Stroke(2.4f))
                        }
                        drawCircle(Color.White.copy(.48f), 83f, center, style = hair)
                        drawArc(Color.White.copy(.64f), 205f, 74f, false, Offset(21f, 21f), Size(158f, 158f), style = ring)
                        if (v > 0.7f) {
                            drawCircle(ink.copy(0.14f + 0.08f * breath), 72f, center, style = softRing)
                        }
                    }
                    else -> {
                        if (v > 0.75f) {
                            drawCircle(ink.copy(((1f - pulseWave) * 0.36f).coerceIn(0f, 1f)), 78f + pulseWave * 19f, center, style = hair)
                        }
                        drawCircle(if (face == Face.CLASSIC && v > .75f) ink else c.surface, 74f, center)
                        rotate(deg, center) {
                            drawCircle(sweepSheen, 79f, center, style = ring)
                        }
                        drawCircle(specularEdge, 74f, center, style = hair)
                        if (face == Face.AURA) drawCircle(ink.copy(.45f), 89f, center, style = hair)
                    }
                }
                if (busy) {
                    drawArc(ink, deg, 82f, false, Offset(6f, 6f), Size(188f, 188f), style = ring)
                    drawArc(c.accent.copy(0.75f), -deg * 1.4f + 160f, 54f, false, Offset(12f, 12f), Size(176f, 176f), style = Stroke(2.2f, cap = StrokeCap.Round))
                }
            }
        }
    })
}
