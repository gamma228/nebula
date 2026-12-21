package app.nebula.vpn.desktop.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import app.nebula.vpn.core.windows.ProtectionState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import app.nebula.vpn.desktop.ui.components.NebulaCard
import app.nebula.vpn.desktop.ui.components.TrafficChart

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: DesktopAppState,
    connState: ConnectionState = state.connectionState.collectAsState().value,
    protection: ProtectionState = state.controller.protectionState.collectAsState().value
) {
    val stats by state.trafficStats.collectAsState()
    val speedHistory by state.speedHistoryFlow.collectAsState()
    val selectedProfile by state.selectedProfile.collectAsState()
    val subscriptions by state.subscriptions.collectAsState()
    val lang = state.currentLanguage
    val tokens = LocalDesktopSurfaceTokens.current
    val scrollState = rememberScrollState()

    val blocked = protection != ProtectionState.OFF && connState is ConnectionState.Failed
    val fixedServer = state.connectionMode == "TUN" && state.killSwitchEnabled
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

    val isStopping = connState is ConnectionState.Disconnecting
    val hasServer = selectedProfile != null
    val status = if (protection == ProtectionState.ERROR) "status_failed" else when (connState) {
        is ConnectionState.Connected -> "status_connected"
        is ConnectionState.Connecting, is ConnectionState.Reconnecting -> "status_connecting"
        is ConnectionState.Disconnecting -> "status_disconnecting"
        is ConnectionState.Error, is ConnectionState.Failed -> if (blocked) "guard_interrupted" else "status_failed"
        else -> "status_disconnected"
    }
    val statusTint = when (connState) {
        is ConnectionState.Connected -> tokens.success
        is ConnectionState.Connecting, is ConnectionState.Disconnecting -> tokens.warning
        is ConnectionState.Failed, is ConnectionState.Error -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val action = when {
        isConnected -> "btn_disconnect"
        isConnecting -> "btn_cancel"
        isStopping -> "status_disconnecting"
        !hasServer -> "select_node"
        else -> "btn_connect"
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 630.dp
        val large = maxHeight >= 700.dp && maxWidth >= 740.dp
        val gap = if (large) 18.dp else 14.dp
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState)
                .padding(if (large) 26.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Text(DesktopStrings.get("connection_title", lang), fontSize = 25.sp,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        DesktopStrings.get(if (state.connectionMode == "TUN") "tun_scope" else "proxy_scope", lang),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(13.dp)).background(tokens.cardBackground)
                        .border(1.dp, tokens.cardBorder, RoundedCornerShape(13.dp)).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ModePill(DesktopStrings.get("mode_proxy_short", lang), state.connectionMode == "SYSTEM_PROXY") {
                        state.selectConnectionMode("SYSTEM_PROXY")
                    }
                    ModePill(DesktopStrings.get("mode_tun_short", lang), state.connectionMode == "TUN") {
                        state.selectConnectionMode("TUN")
                    }
                }
            }

            if (blocked) {
                val tint = MaterialTheme.colorScheme.error
                FlowRow(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                        .background(tint.copy(alpha = 0.1f)).padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.weight(1f).align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, null, tint = tint, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(DesktopStrings.get(if (protection == ProtectionState.ERROR) "guard_error" else "guard_locked", lang),
                            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    OutlinedButton(onClick = state::disconnect) {
                        Text(DesktopStrings.get("guard_restore", lang))
                    }
                }
            }

            // Automatic Startup Network Recovery Notice
            if (state.startupRepairNotice != null) {
                NebulaCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    containerColor = tokens.success.copy(alpha = 0.14f),
                    borderColor = tokens.success.copy(alpha = 0.45f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = DesktopStrings.get("startup_repair_banner", lang),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { state.startupRepairNotice = null }, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = DesktopStrings.get("close_notice", lang),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Dismissible Error Banner with 1-Click Emergency Network Repair
            val error = state.lastError
            if (!error.isNullOrBlank() && !blocked) {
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
                            text = error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.controller.systemProxy.hasPendingRestore() && !isConnected) OutlinedButton(
                                onClick = { state.runEmergencyNetworkRepair() },
                                enabled = !state.isRepairingNetwork,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(DesktopStrings.get("repair_network_btn", lang), fontSize = 11.5.sp)
                            }
                            IconButton(onClick = { state.lastError = null }, modifier = Modifier.size(28.dp)) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = DesktopStrings.get("close_notice", lang),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            val controls: @Composable (Modifier) -> Unit = { modifier ->
                NebulaCard(modifier = modifier, contentPadding = if (large) 22.dp else 16.dp, cornerRadius = 22.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            DesktopStrings.get(status, lang),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = statusTint, fontWeight = FontWeight.SemiBold, fontSize = 19.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            if (isConnected || !blocked) formatUptime(uptimeSec) else "TUN", fontSize = 14.sp,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(if (large) 8.dp else 4.dp))
                        Box(Modifier.fillMaxWidth().signalContours(MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary), contentAlignment = Alignment.Center) {
                            ConnectionDial(
                                label = DesktopStrings.get(action, lang), connected = isConnected,
                                busy = isConnecting || isStopping, addServer = !hasServer && !isConnected,
                                enabled = !isStopping && !state.isRepairingNetwork,
                                large = large, onClick = state::toggleConnect
                            )
                        }
                        Spacer(Modifier.height(if (large) 14.dp else 8.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(tokens.cardBorder))
                        Spacer(Modifier.height(12.dp))
                        if (fixedServer) {
                            val key = when (protection) {
                                ProtectionState.OFF -> "guard_ready"
                                ProtectionState.ACTIVE -> "guard_active"
                                ProtectionState.LOCKED -> "guard_active"
                                ProtectionState.ERROR -> "guard_error"
                            }
                            val tint = if (protection == ProtectionState.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Shield, null, tint = tint, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(7.dp))
                                Text(DesktopStrings.get(key, lang), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tint)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(DesktopStrings.get("guard_single", lang), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { state.settingsTabIndex = 1; state.currentScreen = NavScreen.SETTINGS }) {
                                Text(DesktopStrings.get("settings_killswitch", lang), fontSize = 13.sp)
                            }
                        } else {
                            Text(DesktopStrings.get("strategy_title", lang), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(tokens.elevatedCardBackground).padding(4.dp)
                            ) {
                                AutoSelectMode.entries.forEach { strategy ->
                                    val key = when (strategy) {
                                        AutoSelectMode.SINGLE -> "strategy_single"
                                        AutoSelectMode.URL_TEST -> "strategy_auto"
                                        AutoSelectMode.FALLBACK -> "strategy_failover"
                                    }
                                    ModePill(DesktopStrings.get(key, lang), state.autoSelectMode == strategy, small = true) {
                                        state.autoSelectMode = strategy
                                        state.persistSettings(reloadTunnel = true)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = state::selectFastestProfile, enabled = hasServer && !state.isPingTestingAll) {
                                Icon(Icons.Default.Bolt, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(DesktopStrings.get(if (state.isPingTestingAll) "testing_ping" else "fastest_node", lang),
                                    fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            val details: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
                    NebulaCard(
                        modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp,
                        onClick = { state.currentScreen = NavScreen.SERVERS }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), Alignment.Center) {
                                Icon(Icons.Default.Dns, null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                val node = selectedProfile
                                val group = subscriptions.firstOrNull { it.id == node?.subscriptionId }?.name
                                Text(node?.name ?: DesktopStrings.get("no_server_selected", lang),
                                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                Text(if (node == null) DesktopStrings.get("select_server", lang) else
                                    listOfNotNull(node.protocol.name, node.lastPingMs?.takeIf { it > 0 }?.let { "$it ms" },
                                        group?.takeIf { it.isNotBlank() } ?: node.server).joinToString("   ·   "),
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            selectedProfile?.let { node ->
                                IconButton(onClick = { state.testSinglePing(node) }) {
                                    Icon(Icons.Default.NetworkCheck, DesktopStrings.get("ping", lang),
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                            }
                            Icon(Icons.Default.KeyboardArrowRight, DesktopStrings.get("change_server", lang),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // Real-Time Speed Chart
                    TrafficChart(
                        samples = speedHistory,
                        currentDownBps = stats.downloadSpeedBps,
                        currentUpBps = stats.uploadSpeedBps,
                        title = DesktopStrings.get("live_speed_graph", lang),
                        peakLabel = DesktopStrings.get("peak_speed", lang),
                        downLabel = DesktopStrings.get("speed_down", lang),
                        upLabel = DesktopStrings.get("speed_up", lang),
                        totalDown = DesktopStrings.get("total_down", lang) + "  " + formatBytes(stats.totalDownloadBytes),
                        totalUp = DesktopStrings.get("total_up", lang) + "  " + formatBytes(stats.totalUploadBytes),
                        idleText = DesktopStrings.get(if (isConnected) "traffic_wait" else "traffic_idle", lang),
                        large = large
                    )

                    NebulaCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Public, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(23.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                                val info = state.exitIpInfo?.takeIf { !blocked && it.viaTunnel == isConnected }
                                Text(when {
                                    info == null -> DesktopStrings.get("exit_ip_title", lang)
                                    info.error != null -> DesktopStrings.get("ip_failed", lang)
                                    else -> info.ip
                                }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                val route = DesktopStrings.get(if (protection == ProtectionState.ERROR) "status_failed" else if (blocked) "guard_ip_wait" else if (info?.viaTunnel ?: isConnected) "exit_ip_hint" else "ip_direct", lang)
                                Text(listOfNotNull(route, info?.countryCode?.takeIf { it.isNotBlank() },
                                    info?.city?.takeIf { it.isNotBlank() },
                                    info?.http204Ms?.let { "$it ms" }).joinToString(" · "),
                                    fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(
                                onClick = state::checkExitIpAndLeaks,
                                enabled = !blocked && !state.isCheckingExitIp && !isConnecting && !isStopping,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(DesktopStrings.get(if (state.isCheckingExitIp) "exit_ip_checking" else "exit_ip_check", lang),
                                    fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (compact) {
                controls(Modifier.fillMaxWidth())
                details(Modifier.fillMaxWidth())
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    controls(Modifier.weight(0.425f))
                    details(Modifier.weight(0.575f))
                }
            }
        }
    }
}

@Composable
private fun ConnectionDial(
    label: String, connected: Boolean, busy: Boolean, addServer: Boolean, enabled: Boolean,
    large: Boolean, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accent by animateColorAsState(if (connected) LocalDesktopSurfaceTokens.current.success else colors.primary, tween(280))
    val sweep = animateFloatAsState(if (connected) 174f else 105f, tween(540))
    val interactions = remember { MutableInteractionSource() }
    val hover by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(when { pressed -> 0.95f; hover && enabled -> 1.035f; else -> 1f }, tween(160))
    val ring = colors.onSurfaceVariant
    val rotation = if (busy) rememberInfiniteTransition().animateFloat(
        0f, 360f, infiniteRepeatable(tween(1900, easing = LinearEasing))
    ) else null
    Box(Modifier.size(if (large) 252.dp else 218.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = if (connected) 0.36f else 0.20f),
                Color.Transparent), radius = r))
            repeat(72) { tick ->
                rotate(tick * 5f) {
                    val major = tick % 6 == 0
                    drawLine(ring.copy(alpha = if (major) 0.55f else 0.22f),
                        Offset(center.x, center.y - r * 0.95f),
                        Offset(center.x, center.y - r * (if (major) 0.88f else 0.915f)),
                        if (major) 1.6.dp.toPx() else 1.dp.toPx(), StrokeCap.Round)
                }
            }
            val radius = r * 0.81f
            if (hover || connected) {
                drawCircle(accent.copy(alpha = 0.09f), radius, style = Stroke(12.dp.toPx()))
            }
            drawCircle(accent.copy(alpha = 0.19f), radius, style = Stroke(1.5.dp.toPx()))
            rotate(rotation?.value ?: 0f) {
                repeat(2) { arc ->
                    val start = 205f + arc * 180f
                    drawArc(if (arc == 0) accent else colors.secondary, start, sweep.value, false,
                        topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2),
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxSize(0.72f).graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }.clip(CircleShape)
                .background(Brush.linearGradient(listOf(if (connected) colors.primary else colors.surfaceVariant,
                    if (connected) colors.primary else colors.surface)))
                .border(1.dp, accent.copy(alpha = 0.36f), CircleShape)
                .pointerHoverIcon(PointerIcon.Hand).hoverable(interactions)
                .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Icon(if (addServer) Icons.Default.Add else Icons.Default.PowerSettingsNew, null,
                tint = if (connected) colors.onPrimary else accent, modifier = Modifier.size(46.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center,
                color = if (connected) colors.onPrimary else colors.onSurface,
                modifier = Modifier.fillMaxWidth(0.83f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ModePill(
    title: String,
    isSelected: Boolean,
    small: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(animateColorAsState(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, tween(200)).value)
            .semantics { selected = isSelected }.pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (small) 9.dp else 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun Modifier.signalContours(primary: Color, secondary: Color) = drawWithCache {
    val w = size.width
    val h = size.height
    val paths = List(25) { i ->
        val t = i / 24f
        Path().apply {
            moveTo(0f, h * (0.32f + t * 0.30f))
            cubicTo(w * 0.16f, h * (0.05f + t * 0.65f), w * 0.26f, h * (0.77f - t * 0.18f), w * 0.5f, h * 0.51f)
            cubicTo(w * 0.76f, h * (0.21f + t * 0.24f), w * 0.78f, h * (0.86f - t * 0.57f), w, h * (0.68f - t * 0.24f))
        }
    }
    val brush = Brush.horizontalGradient(listOf(Color.Transparent, primary.copy(0.32f),
        Color.Transparent, secondary.copy(0.38f), Color.Transparent))
    val stroke = Stroke(0.85.dp.toPx())
    onDrawBehind { paths.forEach { drawPath(it, brush, style = stroke) } }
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
