package app.nebula.vpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import app.nebula.vpn.ui.theme.LocalAmbientAnimationsActive
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.nebulaTween
import java.util.Locale

enum class NebulaConnectionVisualState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DEGRADED,
    ERROR
}

@Composable
fun NebulaStatusPill(
    state: NebulaConnectionVisualState,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current

    val targetTint = when (state) {
        NebulaConnectionVisualState.DISCONNECTED -> colors.connDisconnected
        NebulaConnectionVisualState.CONNECTING -> colors.connConnecting
        NebulaConnectionVisualState.CONNECTED -> colors.connConnected
        NebulaConnectionVisualState.DEGRADED -> colors.connDegraded
        NebulaConnectionVisualState.ERROR -> colors.connError
    }

    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = nebulaTween(motion.durationSelection, reduceMotion),
        label = "statusPillTint"
    )

    Row(
        modifier = modifier
            .clip(shapes.pill)
            .background(tint.copy(alpha = if (colors.isDark) 0.16f else 0.12f))
            .border(1.dp, tint.copy(alpha = 0.45f), shapes.pill)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Speed Widget: Fixed 4-column tabular telemetry strip (DOWN / UP / TIME / PING)
 * keeping horizontal positions completely stable regardless of speed or empty ping.
 */
@Composable
fun NebulaStatusHeader(
    downloadBps: Long,
    uploadBps: Long,
    durationSeconds: Long,
    pingMs: Long? = null,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current || motion.isOff
    val ambientActive = LocalAmbientAnimationsActive.current
    val smoothNumbers = !reduceMotion && ambientActive

    val animatedDownloadBps by animateFloatAsState(
        targetValue = downloadBps.toFloat(),
        animationSpec = nebulaTween(motion.durationCard, !smoothNumbers),
        label = "dlSpeedAnim"
    )
    val animatedUploadBps by animateFloatAsState(
        targetValue = uploadBps.toFloat(),
        animationSpec = nebulaTween(motion.durationCard, !smoothNumbers),
        label = "ulSpeedAnim"
    )

    val targetPingColor = when {
        pingMs == null || pingMs <= 0 -> colors.textMuted
        pingMs < 150 -> colors.statusOk
        pingMs < 400 -> colors.statusWarning
        else -> colors.statusError
    }
    val pingColor by animateColorAsState(
        targetValue = targetPingColor,
        animationSpec = nebulaTween(motion.durationSelection, reduceMotion),
        label = "pingTintAnim"
    )

    NebulaSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        contentPaddingHorizontal = spacing.xs,
        contentPaddingVertical = spacing.sm
    ) {
        val totalFontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale *
            NebulaTheme.typography.fontScale
        if (totalFontScale >= 1.25f) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryCell(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.ArrowDownward,
                        iconTint = colors.chartDownload,
                        label = "DOWN",
                        value = formatSpeed(if (smoothNumbers) animatedDownloadBps.toLong() else downloadBps),
                        valueColor = colors.textPrimary
                    )
                    TelemetryDivider()
                    TelemetryCell(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.ArrowUpward,
                        iconTint = colors.chartUpload,
                        label = "UP",
                        value = formatSpeed(if (smoothNumbers) animatedUploadBps.toLong() else uploadBps),
                        valueColor = colors.textPrimary
                    )
                }
                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.borderSubtle
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryCell(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Timer,
                        iconTint = colors.accent,
                        label = "TIME",
                        value = formatDuration(durationSeconds),
                        valueColor = colors.textPrimary
                    )
                    TelemetryDivider()
                    TelemetryCell(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.NetworkCheck,
                        iconTint = pingColor,
                        label = "PING",
                        value = if (pingMs != null && pingMs > 0) "${pingMs}ms" else "--",
                        valueColor = pingColor
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryCell(
                    modifier = Modifier.weight(1.08f),
                    icon = Icons.Rounded.ArrowDownward,
                    iconTint = colors.chartDownload,
                    label = "DOWN",
                    value = formatSpeed(if (smoothNumbers) animatedDownloadBps.toLong() else downloadBps),
                    valueColor = colors.textPrimary
                )

                TelemetryDivider()

                TelemetryCell(
                    modifier = Modifier.weight(1.08f),
                    icon = Icons.Rounded.ArrowUpward,
                    iconTint = colors.chartUpload,
                    label = "UP",
                    value = formatSpeed(if (smoothNumbers) animatedUploadBps.toLong() else uploadBps),
                    valueColor = colors.textPrimary
                )

                TelemetryDivider()

                TelemetryCell(
                    modifier = Modifier.weight(1.02f),
                    icon = Icons.Rounded.Timer,
                    iconTint = colors.accent,
                    label = "TIME",
                    value = formatDuration(durationSeconds),
                    valueColor = colors.textPrimary
                )

                TelemetryDivider()

                TelemetryCell(
                    modifier = Modifier.weight(0.82f),
                    icon = Icons.Rounded.NetworkCheck,
                    iconTint = pingColor,
                    label = "PING",
                    value = if (pingMs != null && pingMs > 0) "${pingMs}ms" else "--",
                    valueColor = pingColor
                )
            }
        }
    }
}

@Composable
private fun TelemetryDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(28.dp)
            .background(NebulaTheme.colors.borderSubtle)
    )
}

@Composable
private fun TelemetryCell(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                style = typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = typography.telemetryValue.copy(fontSize = 14.sp),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Traffic Widget showing total session transfer & optional subscription quota progress.
 */
@Composable
fun NebulaTrafficWidget(
    downloadedBytes: Long,
    uploadedBytes: Long,
    modifier: Modifier = Modifier,
    quotaUsedBytes: Long? = null,
    quotaTotalBytes: Long? = null,
    quotaLabel: String? = null
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val spacing = NebulaTheme.spacing
    val motion = NebulaTheme.motion
    val reduceMotion = LocalReduceMotion.current || motion.isOff
    val ambientActive = LocalAmbientAnimationsActive.current
    val smoothMetrics = !reduceMotion && ambientActive

    val animatedRx by animateFloatAsState(
        targetValue = downloadedBytes.toFloat(),
        animationSpec = nebulaTween(motion.durationCard, !smoothMetrics),
        label = "sessionRxAnim"
    )
    val animatedTx by animateFloatAsState(
        targetValue = uploadedBytes.toFloat(),
        animationSpec = nebulaTween(motion.durationCard, !smoothMetrics),
        label = "sessionTxAnim"
    )

    NebulaSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "SESSION RX", style = typography.labelSmall, color = colors.textMuted)
                    Text(
                        text = formatBytes(if (smoothMetrics) animatedRx.toLong() else downloadedBytes),
                        style = typography.telemetryValue,
                        color = colors.chartDownload
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(text = "SESSION TX", style = typography.labelSmall, color = colors.textMuted)
                    Text(
                        text = formatBytes(if (smoothMetrics) animatedTx.toLong() else uploadedBytes),
                        style = typography.telemetryValue,
                        color = colors.chartUpload
                    )
                }
            }

            if (quotaTotalBytes != null && quotaTotalBytes > 0 && quotaUsedBytes != null) {
                val targetFrac = (quotaUsedBytes.toFloat() / quotaTotalBytes.toFloat()).coerceIn(0f, 1f)
                val animatedFrac by animateFloatAsState(
                    targetValue = targetFrac,
                    animationSpec = motion.gentleSpring(),
                    label = "quotaFracAnim"
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                LinearProgressIndicator(
                    progress = { animatedFrac },
                    color = if (targetFrac > 0.9f) colors.statusWarning else colors.primary,
                    trackColor = colors.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                if (!quotaLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = quotaLabel,
                        style = typography.telemetryMono,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0) return "0 KB/s"
    val kb = bytesPerSec / 1024.0
    if (kb < 100) return String.format(Locale.US, "%.1f KB/s", kb)
    if (kb < 1000) return String.format(Locale.US, "%.0f KB/s", kb)
    val mb = kb / 1024.0
    return if (mb < 100) String.format(Locale.US, "%.1f MB/s", mb) else String.format(Locale.US, "%.0f MB/s", mb)
}

private fun formatDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
