package app.nebula.vpn.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.state.NavScreen
import app.nebula.vpn.desktop.theme.LocalDesktopSurfaceTokens

private fun formatCompactSpeed(bps: Long): String {
    return when {
        bps >= 1024L * 1024L -> String.format("%.1f MB/s", bps / (1024.0 * 1024.0))
        bps >= 1024L -> String.format("%.0f KB/s", bps / 1024.0)
        else -> "$bps B/s"
    }
}

@Composable
fun Sidebar(state: DesktopAppState) {
    val connState by state.connectionState.collectAsState()
    val stats by state.trafficStats.collectAsState()
    val selectedProfile by state.selectedProfile.collectAsState()
    val profiles by state.profiles.collectAsState()
    val rules by state.rules.collectAsState()
    val activeConns by state.activeConnectionsFlow.collectAsState()
    val lang = state.currentLanguage
    val tokens = LocalDesktopSurfaceTokens.current

    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(240.dp)
                .fillMaxHeight()
                .background(tokens.sidebarBackground)
                .padding(vertical = 18.dp, horizontal = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                // Brand Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column {
                            Text(
                                text = DesktopStrings.get("app_name", lang),
                                fontSize = 15.sp,
                                maxLines = 1,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Desktop  ${DesktopAppState.APP_VERSION}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = { state.isMiniMode = true },
                            modifier = Modifier.size(28.dp).pointerHoverIcon(PointerIcon.Hand)
                        ) {
                            Icon(
                                Icons.Default.CloseFullscreen,
                                contentDescription = DesktopStrings.get("tray_mini_mode", lang),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                state.isAlwaysOnTop = !state.isAlwaysOnTop
                                state.persistSettings(reloadTunnel = false)
                            },
                            modifier = Modifier.size(28.dp).pointerHoverIcon(PointerIcon.Hand)
                        ) {
                            Icon(
                                Icons.Default.PushPin,
                                contentDescription = DesktopStrings.get("always_on_top", lang),
                                tint = if (state.isAlwaysOnTop) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Navigation Items with live count badges & smooth hover
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NavItem(
                        title = DesktopStrings.get("nav_home", lang),
                        icon = Icons.Default.Security,
                        isSelected = state.currentScreen == NavScreen.HOME,
                        onClick = { state.currentScreen = NavScreen.HOME }
                    )
                    NavItem(
                        title = DesktopStrings.get("nav_servers", lang),
                        icon = Icons.Default.Dns,
                        badge = profiles.size.takeIf { it > 0 }?.toString(),
                        isSelected = state.currentScreen == NavScreen.SERVERS,
                        onClick = { state.currentScreen = NavScreen.SERVERS }
                    )
                    NavItem(
                        title = DesktopStrings.get("nav_routing", lang),
                        icon = Icons.AutoMirrored.Filled.AltRoute,
                        badge = rules.count { it.isEnabled }.takeIf { it > 0 }?.toString(),
                        isSelected = state.currentScreen == NavScreen.ROUTING,
                        onClick = { state.currentScreen = NavScreen.ROUTING }
                    )
                    NavItem(
                        title = DesktopStrings.get("nav_tools", lang),
                        icon = Icons.Default.Build,
                        badge = activeConns.size.takeIf { it > 0 && connState.isConnected }?.toString(),
                        isSelected = state.currentScreen == NavScreen.TOOLS,
                        onClick = { state.currentScreen = NavScreen.TOOLS }
                    )
                    NavItem(
                        title = DesktopStrings.get("nav_settings", lang),
                        icon = Icons.Default.Settings,
                        isSelected = state.currentScreen == NavScreen.SETTINGS,
                        onClick = { state.currentScreen = NavScreen.SETTINGS }
                    )
                }
            }

            // Bottom Live Status + Speed + Quick Toggle Card
            val (statusText, statusColor) = when (connState) {
                is ConnectionState.Connected -> DesktopStrings.get("status_connected", lang) to tokens.success
                is ConnectionState.Connecting -> DesktopStrings.get("status_connecting", lang) to tokens.warning
                is ConnectionState.Disconnecting -> DesktopStrings.get("status_disconnecting", lang) to tokens.warning
                is ConnectionState.Failed -> DesktopStrings.get("status_failed", lang) to MaterialTheme.colorScheme.error
                else -> DesktopStrings.get("status_disconnected", lang) to MaterialTheme.colorScheme.onSurfaceVariant
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
                    .border(
                        1.dp,
                        if (connState.isConnected) tokens.success.copy(alpha = 0.35f) else tokens.cardBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text(
                                text = statusText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedProfile?.name ?: DesktopStrings.get("no_server_selected", lang),
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (connState.isConnected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(1.dp, tokens.cardBorder, CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { state.toggleConnect() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (connState.isConnected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (connState.isConnected) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "↓ ${formatCompactSpeed(stats.downloadSpeedBps)}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "↑ ${formatCompactSpeed(stats.uploadSpeedBps)}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // Crisp 1dp hairline separator
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(tokens.cardBorder)
        )
    }
}

@Composable
private fun NavItem(
    title: String,
    icon: ImageVector,
    badge: String? = null,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val targetBg = when {
        isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
        isHovered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        else -> Color.Transparent
    }
    val bg by animateColorAsState(targetBg, animationSpec = tween(120))
    val iconColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
            )
            Spacer(Modifier.width(9.dp))
            Icon(
                icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
