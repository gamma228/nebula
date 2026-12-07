package app.nebula.vpn.desktop.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.state.NavScreen
import app.nebula.vpn.desktop.theme.LocalDesktopSurfaceTokens
import app.nebula.vpn.desktop.ui.components.NebulaBadge
import app.nebula.vpn.desktop.ui.components.NebulaCard
import app.nebula.vpn.desktop.ui.components.NebulaChoiceChip
import app.nebula.vpn.desktop.ui.components.TrafficChart

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(state: DesktopAppState) {
    val connState by state.connectionState.collectAsState()
    val stats by state.trafficStats.collectAsState()
    val selectedProfile by state.selectedProfile.collectAsState()
    val lang = state.currentLanguage
    val tokens = LocalDesktopSurfaceTokens.current
    val scrollState = rememberScrollState()

    val isConnected = connState.isConnected
    val isConnecting = connState is ConnectionState.Connecting

    var uptimeSec by remember { mutableStateOf(0L) }
    LaunchedEffect(isConnected, state.connectedSinceEpochMs) {
        if (!isConnected || state.connectedSinceEpochMs == null) {
            uptimeSec = 0L
        } else {
            while (true) {
                val since = state.connectedSinceEpochMs ?: break
                uptimeSec = ((System.currentTimeMillis() - since) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition()
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isConnected || isConnecting) 1.08f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500),
            repeatMode = RepeatMode.Reverse
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = DesktopStrings.get("nav_home", lang),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NebulaBadge(
                        text = if (state.connectionMode == "TUN") {
                            DesktopStrings.get("mode_tun_short", lang)
                        } else {
                            DesktopStrings.get("mode_proxy_short", lang)
                        },
                        tint = MaterialTheme.colorScheme.primary
                    )
                    NebulaBadge(
                        text = when (state.autoSelectMode) {
                            AutoSelectMode.SINGLE -> DesktopStrings.get("strategy_single", lang)
                            AutoSelectMode.URL_TEST -> DesktopStrings.get("strategy_auto", lang)
                            AutoSelectMode.FALLBACK -> DesktopStrings.get("strategy_failover", lang)
                        },
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    if (state.blockQuic) {
                        NebulaBadge(text = "No-QUIC", tint = tokens.warning)
                    }
                    if (state.fragmentEnabled) {
                        NebulaBadge(text = "TLS Frag", tint = tokens.success)
                    }
                }
            }

            // Quick Mode Selector
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.cardBackground)
                    .border(1.dp, tokens.cardBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModePill(
                    title = DesktopStrings.get("mode_proxy_short", lang),
                    isSelected = state.connectionMode == "SYSTEM_PROXY",
                    onClick = {
                        state.connectionMode = "SYSTEM_PROXY"
                        state.persistSettings(reloadTunnel = true)
                    }
                )
                ModePill(
                    title = DesktopStrings.get("mode_tun_short", lang),
                    isSelected = state.connectionMode == "TUN",
                    onClick = {
                        state.connectionMode = "TUN"
                        state.persistSettings(reloadTunnel = true)
                    }
                )
            }
        }

        // Dismissible Error Banner
        if (!state.lastError.isNullOrBlank()) {
            NebulaCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 12.dp,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                contentPadding = 12.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.lastError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { state.lastError = null }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Main 2-Column Desktop Dashboard
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left Hero Column: Connect Reactor + Node Strategy
            NebulaCard(
                modifier = Modifier.weight(0.42f),
                cornerRadius = 20.dp,
                contentPadding = 22.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val statusLabel = when (connState) {
                        is ConnectionState.Connected -> DesktopStrings.get("status_connected", lang)
                        is ConnectionState.Connecting -> DesktopStrings.get("status_connecting", lang)
                        is ConnectionState.Disconnecting -> DesktopStrings.get("status_disconnecting", lang)
                        is ConnectionState.Failed -> DesktopStrings.get("status_failed", lang)
                        else -> DesktopStrings.get("status_disconnected", lang)
                    }
                    val statusTint = when (connState) {
                        is ConnectionState.Connected -> tokens.success
                        is ConnectionState.Connecting, is ConnectionState.Disconnecting -> tokens.warning
                        is ConnectionState.Failed -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = statusLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusTint
                        )
                        if (isConnected) {
                            NebulaBadge(text = formatUptime(uptimeSec), tint = tokens.success)
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Reactor Connect Button
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(196.dp)) {
                        if (isConnected || isConnecting) {
                            Box(
                                modifier = Modifier
                                    .size(192.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                (if (isConnected) MaterialTheme.colorScheme.primary else tokens.warning).copy(alpha = 0.34f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(154.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 2.dp,
                                    color = if (isConnected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else tokens.cardBorder,
                                    shape = CircleShape
                                )
                                .padding(7.dp)
                        ) {
                            val buttonBrush = when {
                                isConnected -> Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                )
                                isConnecting -> Brush.linearGradient(
                                    listOf(tokens.warning, tokens.warning.copy(alpha = 0.8f))
                                )
                                else -> Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                                    )
                                )
                            }
                            val fgColor = if (isConnected) MaterialTheme.colorScheme.onPrimary
                            else if (isConnecting) Color(0xFF1A1200)
                            else MaterialTheme.colorScheme.onSurface

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(buttonBrush)
                                    .clickable { state.toggleConnect() },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.PowerSettingsNew,
                                        contentDescription = null,
                                        tint = fgColor,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = when {
                                            isConnected -> DesktopStrings.get("btn_disconnect", lang)
                                            isConnecting -> "..."
                                            else -> DesktopStrings.get("btn_connect", lang)
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fgColor,
                                        letterSpacing = 0.6.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Auto-Select Strategy Picker
                    Text(
                        text = DesktopStrings.get("strategy_title", lang),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        NebulaChoiceChip(
                            label = DesktopStrings.get("strategy_single", lang),
                            isSelected = state.autoSelectMode == AutoSelectMode.SINGLE,
                            onClick = {
                                state.autoSelectMode = AutoSelectMode.SINGLE
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                        NebulaChoiceChip(
                            label = DesktopStrings.get("strategy_auto", lang),
                            isSelected = state.autoSelectMode == AutoSelectMode.URL_TEST,
                            onClick = {
                                state.autoSelectMode = AutoSelectMode.URL_TEST
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                        NebulaChoiceChip(
                            label = DesktopStrings.get("strategy_failover", lang),
                            isSelected = state.autoSelectMode == AutoSelectMode.FALLBACK,
                            onClick = {
                                state.autoSelectMode = AutoSelectMode.FALLBACK
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = { state.selectFastestProfile() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(DesktopStrings.get("fastest_node", lang), fontSize = 12.5.sp)
                    }
                }
            }

            // Right Column: Active Server + Traffic Chart + 2x2 Telemetry Grid
            Column(
                modifier = Modifier.weight(0.58f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Active Server Card
                NebulaCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedProfile?.name ?: DesktopStrings.get("no_server_selected", lang),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    selectedProfile?.let { prof ->
                                        NebulaBadge(text = prof.protocol.name, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(
                                        text = if (selectedProfile != null) {
                                            val p = selectedProfile!!.lastPingMs
                                            val pingSuffix = if (p != null && p > 0L) " • ${p} ms" else ""
                                            "${selectedProfile!!.server}:${selectedProfile!!.port}$pingSuffix"
                                        } else {
                                            DesktopStrings.get("select_server", lang)
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (selectedProfile != null) {
                                OutlinedButton(
                                    onClick = { state.testSinglePing(selectedProfile!!) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        Icons.Default.NetworkCheck,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(DesktopStrings.get("ping", lang), fontSize = 12.sp)
                                }
                            }
                            Button(
                                onClick = { state.currentScreen = NavScreen.SERVERS },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = DesktopStrings.get("change_server", lang),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Real-Time Speed Chart
                TrafficChart(
                    samples = state.speedHistory,
                    currentDownBps = stats.downloadSpeedBps,
                    currentUpBps = stats.uploadSpeedBps,
                    title = DesktopStrings.get("live_speed_graph", lang),
                    peakLabel = DesktopStrings.get("peak_speed", lang)
                )

                // 2x2 Traffic Metrics Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrafficCard(
                        modifier = Modifier.weight(1f),
                        title = DesktopStrings.get("speed_down", lang),
                        value = formatSpeed(stats.downloadSpeedBps),
                        icon = Icons.Default.ArrowDownward,
                        iconTint = MaterialTheme.colorScheme.primary
                    )
                    TrafficCard(
                        modifier = Modifier.weight(1f),
                        title = DesktopStrings.get("speed_up", lang),
                        value = formatSpeed(stats.uploadSpeedBps),
                        icon = Icons.Default.ArrowUpward,
                        iconTint = MaterialTheme.colorScheme.secondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrafficCard(
                        modifier = Modifier.weight(1f),
                        title = DesktopStrings.get("total_down", lang),
                        value = formatBytes(stats.totalDownloadBytes),
                        icon = Icons.Default.ArrowDownward,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TrafficCard(
                        modifier = Modifier.weight(1f),
                        title = DesktopStrings.get("total_up", lang),
                        value = formatBytes(stats.totalUploadBytes),
                        icon = Icons.Default.ArrowUpward,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Live Exit IP & Tunnel Check Card
                NebulaCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 14.dp,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                val info = state.exitIpInfo
                                if (info == null) {
                                    Text(
                                        text = DesktopStrings.get("exit_ip_title", lang),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = DesktopStrings.get("exit_ip_hint", lang),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text(
                                            text = info.ip,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (info.countryCode.isNotBlank()) {
                                            NebulaBadge(text = info.countryCode, tint = MaterialTheme.colorScheme.primary)
                                        }
                                        info.http204Ms?.let { ms ->
                                            NebulaBadge(text = "204: ${ms}ms", tint = tokens.success)
                                        }
                                    }
                                    val geoLine = listOf(info.country, info.city, info.isp)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                        .ifBlank { info.error ?: "" }
                                    if (geoLine.isNotBlank()) {
                                        Text(
                                            text = geoLine,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { state.checkExitIpAndLeaks() },
                            enabled = !state.isCheckingExitIp,
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            if (state.isCheckingExitIp) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("exit_ip_checking", lang), fontSize = 12.sp)
                            } else {
                                Text(DesktopStrings.get("exit_ip_check", lang), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TrafficCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    icon: ImageVector,
    iconTint: Color
) {
    NebulaCard(
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = 14.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = value,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1024 * 1024 -> String.format("%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        bytesPerSec >= 1024 -> String.format("%.1f KB/s", bytesPerSec / 1024.0)
        else -> "$bytesPerSec B/s"
    }
}

private fun formatUptime(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return String.format("%02d:%02d:%02d", h, m, s)
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
