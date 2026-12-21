package app.nebula.vpn.desktop.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

data class SpeedSample(
    val downBps: Long,
    val upBps: Long,
    val timestamp: Long = System.currentTimeMillis()
)

private fun buildSmoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = (prev.x + curr.x) / 2f
        path.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
    }
    return path
}

@Composable
fun TrafficChart(
    samples: List<SpeedSample>,
    currentDownBps: Long,
    currentUpBps: Long,
    title: String,
    peakLabel: String,
    downLabel: String,
    upLabel: String,
    totalDown: String,
    totalUp: String,
    idleText: String,
    large: Boolean,
    modifier: Modifier = Modifier
) {
    val downColor = MaterialTheme.colorScheme.primary
    val upColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val peak = samples.maxOfOrNull { max(it.downBps, it.upBps) } ?: 0L
    val maxSpeed = max(1024L, peak)

    NebulaCard(modifier = modifier.fillMaxWidth(), contentPadding = if (large) 20.dp else 16.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("$peakLabel  ${formatSpeed(peak)}", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Rate(Modifier.weight(1f), "↓  $downLabel", currentDownBps, downColor)
            Rate(Modifier.weight(1f), "↑  $upLabel", currentUpBps, upColor)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(if (large) 144.dp else 105.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize().padding(horizontal = 3.dp)) {
                val width = size.width
                val height = size.height
                if (samples.size < 2 || peak == 0L) return@Canvas
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                drawLine(color = gridColor, start = Offset(0f, 0f), end = Offset(width, 0f), strokeWidth = 1f, pathEffect = dash)
                drawLine(color = gridColor, start = Offset(0f, height / 2f), end = Offset(width, height / 2f), strokeWidth = 1f, pathEffect = dash)
                drawLine(color = gridColor, start = Offset(0f, height), end = Offset(width, height), strokeWidth = 1f)

                val stepX = width / (samples.size - 1)
                val downPoints = samples.mapIndexed { idx, s ->
                    val x = idx * stepX
                    val y = (1f - (s.downBps.toFloat() / maxSpeed.toFloat()).coerceIn(0f, 1f)) * (height - 4f) + 2f
                    Offset(x, y)
                }
                val upPoints = samples.mapIndexed { idx, s ->
                    val x = idx * stepX
                    val y = (1f - (s.upBps.toFloat() / maxSpeed.toFloat()).coerceIn(0f, 1f)) * (height - 4f) + 2f
                    Offset(x, y)
                }

                // Download smooth area + stroke
                val downPath = buildSmoothPath(downPoints)
                val downFill = Path().apply {
                    addPath(downPath)
                    lineTo(width, height)
                    lineTo(0f, height)
                    close()
                }
                drawPath(
                    path = downFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(downColor.copy(alpha = 0.28f), Color.Transparent),
                        startY = 0f,
                        endY = height
                    )
                )
                drawPath(
                    path = downPath,
                    color = downColor,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Upload smooth area + stroke
                val upPath = buildSmoothPath(upPoints)
                val upFill = Path().apply {
                    addPath(upPath)
                    lineTo(width, height)
                    lineTo(0f, height)
                    close()
                }
                drawPath(
                    path = upFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(upColor.copy(alpha = 0.20f), Color.Transparent),
                        startY = 0f,
                        endY = height
                    )
                )
                drawPath(
                    path = upPath,
                    color = upColor,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Glowing live endpoint dot
                val lastDown = downPoints.last()
                drawCircle(color = downColor.copy(alpha = 0.28f), radius = 6.dp.toPx(), center = lastDown)
                drawCircle(color = downColor, radius = 3.dp.toPx(), center = lastDown)
            }
            if (peak == 0L) {
                Box(Modifier.matchParentSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .networkIllustration(downColor, upColor), contentAlignment = Alignment.CenterStart) {
                    Text(idleText, fontSize = 13.sp, lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(0.55f).padding(start = 16.dp, end = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(totalDown, totalUp).forEach {
                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), maxLines = 2)
            }
        }
    }
}

@Composable
private fun Rate(modifier: Modifier, label: String, bytesPerSec: Long, color: Color) {
    Column(modifier) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = color)
        Text(formatSpeed(bytesPerSec), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1024 * 1024 -> String.format("%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        bytesPerSec >= 1024 -> String.format("%.1f KB/s", bytesPerSec / 1024.0)
        else -> "$bytesPerSec B/s"
    }
}

// Decorative wireframe for an empty chart. Never draw fictional traffic samples.
private fun Modifier.networkIllustration(a: Color, b: Color) = drawWithCache {
    val w = size.width
    val h = size.height
    val origin = Offset(w * 0.815f, h * 0.68f)
    val r = minOf(w * 0.25f, h * 0.68f)
    val stroke = Stroke(0.85.dp.toPx())
    val mesh = Brush.linearGradient(listOf(a.copy(0.48f), b.copy(0.24f)), origin - Offset(r,r), origin + Offset(r,r))
    val surface = Brush.linearGradient(listOf(a.copy(0.06f), b.copy(0.025f), b.copy(0.13f)))
    val halo = Brush.radialGradient(listOf(b.copy(0.2f), Color.Transparent), origin, r * 1.65f)
    val landings = listOf(Offset(-0.88f, 0.08f), Offset(-0.32f, -0.65f), Offset(0.58f, -0.48f), Offset(0.28f, 0.28f))
        .map { origin + it * r }
    val lines = listOf(0 to 1, 1 to 2, 0 to 3, 3 to 2).map { (from, to) ->
        val p = landings[from]
        val q = landings[to]
        Path().apply {
            moveTo(p.x, p.y)
            quadraticBezierTo((p.x + q.x) / 2f, minOf(p.y, q.y) - r * 0.5f, q.x, q.y)
        }
    }
    onDrawBehind {
        drawRect(surface)
        drawRect(halo)
        rotate(-22f, origin) {
            drawCircle(mesh, r, origin, style = stroke)
            for (i in 0..5) {
                val x = r * kotlin.math.sin(i * 0.262f).coerceAtLeast(0.002f)
                drawOval(mesh, origin - Offset(x, r), Size(2 * x, 2 * r), style = stroke)
            }
            for (i in -5..5) {
                val y = i * r / 6f
                val x = kotlin.math.sqrt(r * r - y * y)
                drawOval(mesh, origin + Offset(-x, y - x * 0.16f), Size(x * 2f, x * 0.32f), style = stroke)
            }
        }
        lines.forEach { drawPath(it, a.copy(0.78f), style = Stroke(1.2.dp.toPx())) }
        landings.forEach {
            drawCircle(a.copy(alpha = 0.22f), 7.dp.toPx(), it)
            drawCircle(a, 2.8.dp.toPx(), it)
        }
    }
}
