package app.nebula.vpn.ui.phone

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.theme.LocalNebulaColors
import app.nebula.vpn.ui.theme.LocalNebulaTypography

@Composable
private fun Modifier.panel(shape: Shape, emphasize: Boolean = false): Modifier {
    val c = LocalNebulaColors.current
    return fillMaxWidth().clip(shape).background(c.surface)
        .then(if (emphasize) Modifier.background(Brush.horizontalGradient(
            listOf(c.primary.copy(alpha = 0.095f), Color.Transparent))) else Modifier)
        .border(1.dp, if (emphasize) c.primary.copy(0.26f) else c.borderSubtle, shape)
}

@Composable
internal fun PhoneServer(
    name: String, protocol: String?, flag: String?, latencyMs: Long?, testing: Boolean,
    change: String, pingAction: String, millis: String, shape: Shape, compact: Boolean,
    onOpen: () -> Unit, onPing: () -> Unit
) {
    val c = LocalNebulaColors.current
    val t = LocalNebulaTypography.current
    val latencyTint = when {
        latencyMs == null -> c.textSecondary
        latencyMs < 0 -> c.statusError
        latencyMs < 120 -> c.statusOk
        latencyMs < 250 -> c.statusWarning
        else -> c.statusError
    }
    BoxWithConstraints(Modifier.panel(shape, emphasize = true)) {
        val narrow = maxWidth.value < 325f * LocalDensity.current.fontScale * t.fontScale
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (compact) 5.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = change, role = Role.Button, onClick = onOpen)
                .heightIn(min = 54.dp).padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!narrow) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(c.surfaceElevated),
                        contentAlignment = Alignment.Center) {
                        if (flag == null || flag == "🌐") Icon(Icons.Default.Public, null, tint = c.primary)
                        else Text(flag, fontSize = 23.sp, modifier = Modifier.clearAndSetSemantics { })
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(name, style = t.titleSmall, fontWeight = FontWeight.Bold,
                        color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (protocol != null && !narrow) {
                            Text(protocol, style = t.labelSmall, color = c.textSecondary, fontWeight = FontWeight.SemiBold)
                            Text("  ·  ", style = t.labelSmall, color = c.textMuted)
                        }
                        Text(change, style = t.labelMedium, color = c.primary, modifier = Modifier.weight(1f, fill = false),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (protocol != null) {
                Box(Modifier.width(1.dp).height(32.dp).background(c.borderSubtle))
                Row(Modifier.padding(start = 4.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !testing, role = Role.Button, onClickLabel = pingAction, onClick = onPing)
                    .sizeIn(minWidth = 52.dp, minHeight = 52.dp).padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (testing) CircularProgressIndicator(Modifier.size(18.dp), color = c.primary, strokeWidth = 2.dp)
                    else {
                        if (!narrow || latencyMs == null) Icon(Icons.Default.NetworkCheck,
                            if (latencyMs == null) pingAction else null, tint = latencyTint, modifier = Modifier.size(21.dp))
                        if (latencyMs != null) {
                            Text(if (latencyMs >= 0) "$latencyMs $millis" else "—", color = latencyTint,
                                style = t.labelMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PhoneTraffic(
    stats: TrafficStats, duration: Long, title: String, down: String, up: String, total: String,
    shape: Shape, compact: Boolean, showTotals: Boolean, chart: (@Composable () -> Unit)?
) {
    val c = LocalNebulaColors.current
    val t = LocalNebulaTypography.current
    BoxWithConstraints(Modifier.panel(shape).padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 15.dp)) {
        val narrow = maxWidth.value < 246f * LocalDensity.current.fontScale * t.fontScale
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 13.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = t.titleSmall, color = c.textPrimary, modifier = Modifier.weight(1f))
                if (duration > 0) {
                    Icon(Icons.Default.Schedule, null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(NebulaFormatters.formatDuration(duration), style = t.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = c.textSecondary)
                }
            }
            val download: @Composable (Modifier) -> Unit = {
                Metric(it, down, stats.downloadSpeedBps, c.chartDownload, Icons.Default.ArrowDownward, narrow)
            }
            val upload: @Composable (Modifier) -> Unit = {
                Metric(it, up, stats.uploadSpeedBps, c.chartUpload, Icons.Default.ArrowUpward, narrow)
            }
            if (narrow) {
                download(Modifier.fillMaxWidth())
                upload(Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                download(Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(36.dp).background(c.borderSubtle))
                Spacer(Modifier.width(16.dp))
                upload(Modifier.weight(1f))
            }
            chart?.invoke()
            if (showTotals) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.borderSubtle))
                val bytes = "↓ ${NebulaFormatters.formatBytes(stats.totalDownloadBytes)}   ↑ ${NebulaFormatters.formatBytes(stats.totalUploadBytes)}"
                if (narrow) Text("$total  $bytes", style = t.bodySmall, color = c.textSecondary)
                else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(total, style = t.bodySmall, color = c.textSecondary)
                    Text(bytes, style = t.bodySmall.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun Metric(modifier: Modifier, label: String, speed: Long, ink: Color, icon: ImageVector, narrow: Boolean) {
    val c = LocalNebulaColors.current
    val type = LocalNebulaTypography.current
    val value = remember(speed) { NebulaFormatters.formatSpeed(speed) }
    val caption: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = c.textSecondary, style = type.labelMedium)
        }
    }
    val number: @Composable () -> Unit = {
        Text(value, style = (if (narrow) type.titleSmall else type.titleLarge).copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold, color = c.textPrimary)
    }
    val merged = modifier.semantics(mergeDescendants = true) { }
    if (narrow) Row(merged, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { caption() }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { number() }
    } else Column(merged, verticalArrangement = Arrangement.spacedBy(3.dp)) { caption(); number() }
}

internal data class PhoneTab(val id: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

@Composable
internal fun PhoneTabs(
    tabs: List<PhoneTab>, current: String, labels: Boolean, indicator: String, quiet: Boolean,
    modifier: Modifier = Modifier, select: (String) -> Unit
) {
    val c = LocalNebulaColors.current
    val type = LocalNebulaTypography.current
    BoxWithConstraints(modifier.fillMaxWidth().background(c.surface)) {
        val narrow = maxWidth.value / tabs.size.coerceAtLeast(1) < 66 * LocalDensity.current.fontScale * type.fontScale
        val duration = if (quiet) 0 else 210
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { tab ->
                val selected = current == tab.id
                val ink by animateColorAsState(if (selected) c.primary else c.textMuted, tween(duration), label = "tab")
                val progress by animateFloatAsState(if (selected) 1f else 0f, tween(duration), label = "marker")
                val show = labels && (!narrow || selected)
                Column(Modifier.weight(if (narrow && labels) 1f + progress * 0.96f else 1f)
                    .clip(RoundedCornerShape(15.dp)).selectable(selected, role = Role.Tab, onClick = { select(tab.id) })
                    .heightIn(min = if (labels) 56.dp else 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.width(46.dp).height(30.dp).clip(CircleShape)
                        .background(if (indicator == "PILL") c.primary.copy(alpha = 0.17f * progress) else Color.Transparent),
                        contentAlignment = Alignment.Center) {
                        Icon(if (selected) tab.selectedIcon else tab.icon,
                            if (show) null else tab.label, tint = ink, modifier = Modifier.size(22.dp))
                    }
                    if (show) Text(tab.label, color = ink, style = type.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = if (narrow) 2 else 1, overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    if (indicator == "LINE") Box(Modifier.padding(top = 2.dp).width(20.dp).height(2.dp)
                        .background(ink.copy(progress), CircleShape))
                }
            }
        }
    }
}

@Composable
internal fun PhoneChart(download: List<Long>, upload: List<Long>, degraded: Boolean, modifier: Modifier) {
    val c = LocalNebulaColors.current
    val peak = maxOf(1024L, download.maxOrNull() ?: 0L, upload.maxOrNull() ?: 0L)
    val line = remember { Path() }
    val area = remember { Path() }
    Canvas(modifier.fillMaxWidth()) {
        val w = size.width
        val h = size.height
        if (w == 0f || h == 0f) return@Canvas
        for (i in 0..3) {
            val y = i * h / 3f
            drawLine(c.borderSubtle.copy(alpha = 0.30f), Offset(0f, y), Offset(w, y), 0.5.dp.toPx())
        }
        fun trace(samples: List<Long>, ink: Color, fill: Boolean) {
            if (samples.size < 2) return
            val radius = 3.dp.toPx()
            val step = (w - 2 * radius) / samples.lastIndex
            fun y(i: Int) = radius + (1f - samples[i].coerceAtLeast(0L).toFloat() / peak) * (h - 2 * radius)
            line.reset()
            line.moveTo(radius, y(0))
            for (i in 1..samples.lastIndex) {
                val x = radius + i * step
                val mid = x - step / 2f
                line.cubicTo(mid, y(i - 1), mid, y(i), x, y(i))
            }
            if (fill) {
                area.reset()
                area.addPath(line)
                area.lineTo(w - radius, h)
                area.lineTo(radius, h)
                area.close()
                drawPath(area, Brush.verticalGradient(listOf(ink.copy(0.23f), ink.copy(0.015f))))
            }
            drawPath(line, ink, style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(ink, radius, Offset(w - radius, y(samples.lastIndex)))
        }
        trace(download, if (degraded) c.statusWarning else c.chartDownload, true)
        trace(upload, if (degraded) c.textMuted else c.chartUpload, false)
    }
}
