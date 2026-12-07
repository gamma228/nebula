package app.nebula.vpn.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.vpn.ui.theme.NebulaTheme
import java.util.Locale

/**
 * Lightweight standalone Sparkline allocating Paths once via remember to guarantee zero per-frame GC churn.
 */
@Composable
fun NebulaSparkline(
    samples: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fillUnderCurve: Boolean = true
) {
    val linePath = remember { Path() }
    val fillPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val w = size.width
        val h = size.height
        val count = samples.size
        if (count < 2 || w <= 0f || h <= 0f) return@Canvas

        val maxVal = samples.maxOrNull()?.coerceAtLeast(1024L)?.toFloat() ?: 1024f
        val paddedMax = maxVal * 1.1f

        linePath.reset()
        fillPath.reset()

        val stepX = w / (count - 1).coerceAtLeast(1)
        var prevX = 0f
        var prevY = h - ((samples.first().toFloat() / paddedMax) * h)

        linePath.moveTo(prevX, prevY)
        if (fillUnderCurve) {
            fillPath.moveTo(prevX, h)
            fillPath.lineTo(prevX, prevY)
        }

        for (i in 1 until count) {
            val x = i * stepX
            val y = (h - ((samples[i].toFloat() / paddedMax) * h)).coerceIn(2f, h - 2f)
            val cx = (prevX + x) / 2f
            linePath.cubicTo(cx, prevY, cx, y, x, y)
            if (fillUnderCurve) {
                fillPath.cubicTo(cx, prevY, cx, y, x, y)
            }
            prevX = x
            prevY = y
        }

        if (fillUnderCurve) {
            fillPath.lineTo(prevX, h)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
                )
            )
        }

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun NebulaTrafficChart(
    downloadHistory: List<Long>,
    uploadHistory: List<Long>,
    modifier: Modifier = Modifier,
    isDegraded: Boolean = false
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    val peak = maxOf(
        downloadHistory.maxOrNull() ?: 0L,
        uploadHistory.maxOrNull() ?: 0L,
        1024L
    )

    // Pre-allocated Path objects to avoid per-frame allocations inside Canvas
    val dlPath = remember { Path() }
    val dlFillPath = remember { Path() }
    val ulPath = remember { Path() }

    val dlColor = if (isDegraded) colors.statusWarning else colors.chartDownload
    val ulColor = if (isDegraded) colors.textMuted else colors.chartUpload

    NebulaSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isDegraded) "30s LIVE · STALLED" else "30s LIVE",
                    style = typography.labelSmall,
                    color = if (isDegraded) colors.statusWarning else colors.textMuted
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dlColor)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "DL",
                        style = typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(ulColor)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "UL",
                        style = typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Peak ${formatChartSpeed(peak)}",
                        style = typography.telemetryMono,
                        color = colors.textMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.sm))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(spacing.chartHeight * 0.65f)
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val gridColor = colors.borderSubtle.copy(alpha = 0.45f)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                for (i in 1..2) {
                    val y = h * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f,
                        pathEffect = dashEffect
                    )
                }

                val count = maxOf(downloadHistory.size, uploadHistory.size).coerceAtLeast(2)
                val maxSamples = count.coerceIn(2, 30)
                val xStep = w / (maxSamples - 1).coerceAtLeast(1)

                if (downloadHistory.isNotEmpty()) {
                    dlPath.reset()
                    dlFillPath.reset()
                    var prevX = 0f
                    var prevY = h
                    downloadHistory.forEachIndexed { idx, value ->
                        val offsetIdx = (maxSamples - downloadHistory.size).coerceAtLeast(0) + idx
                        val x = offsetIdx * xStep
                        val normY = (value.toFloat() / peak.toFloat()).coerceIn(0f, 1f)
                        val y = (h - normY * (h - 4f)).coerceIn(2f, h - 2f)
                        if (idx == 0) {
                            dlPath.moveTo(x, y)
                            dlFillPath.moveTo(x, h)
                            dlFillPath.lineTo(x, y)
                        } else {
                            val cx = (prevX + x) / 2f
                            dlPath.cubicTo(cx, prevY, cx, y, x, y)
                            dlFillPath.cubicTo(cx, prevY, cx, y, x, y)
                        }
                        prevX = x
                        prevY = y
                    }
                    dlFillPath.lineTo(prevX, h)
                    dlFillPath.close()

                    drawPath(
                        path = dlFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(dlColor.copy(alpha = if (isDegraded) 0.12f else 0.28f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = dlPath,
                        color = dlColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (uploadHistory.isNotEmpty() && count >= 2) {
                    ulPath.reset()
                    var prevX = 0f
                    var prevY = h
                    uploadHistory.forEachIndexed { idx, value ->
                        val offsetIdx = (maxSamples - uploadHistory.size).coerceAtLeast(0) + idx
                        val x = offsetIdx * xStep
                        val normY = (value.toFloat() / peak.toFloat()).coerceIn(0f, 1f)
                        val y = (h - normY * (h - 4f)).coerceIn(2f, h - 2f)
                        if (idx == 0) {
                            ulPath.moveTo(x, y)
                        } else {
                            val cx = (prevX + x) / 2f
                            ulPath.cubicTo(cx, prevY, cx, y, x, y)
                        }
                        prevX = x
                        prevY = y
                    }
                    drawPath(
                        path = ulPath,
                        color = ulColor,
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

private fun formatChartSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    if (kb < 1000) return String.format(Locale.US, "%.1f KB/s", kb)
    return String.format(Locale.US, "%.1f MB/s", kb / 1024.0)
}
