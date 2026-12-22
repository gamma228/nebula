package app.nebula.vpn.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import app.nebula.vpn.core.windows.ProtectionState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.core.proxy.ProbeMethod
import app.nebula.vpn.desktop.i18n.AppLanguage
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.theme.DesktopThemePreset
import app.nebula.vpn.desktop.theme.LocalDesktopSurfaceTokens
import app.nebula.vpn.desktop.theme.parseHexColor
import app.nebula.vpn.desktop.ui.components.FullCustomColorPicker
import app.nebula.vpn.desktop.ui.components.NebulaBadge
import app.nebula.vpn.desktop.ui.components.NebulaCard
import app.nebula.vpn.desktop.ui.components.NebulaChoiceChip
import app.nebula.vpn.desktop.ui.components.NebulaSectionTitle
import app.nebula.vpn.desktop.ui.components.NebulaSegmentedTabs
import app.nebula.vpn.desktop.ui.components.NebulaTextField
import app.nebula.vpn.desktop.ui.components.NebulaToggleRow
import app.nebula.vpn.desktop.ui.components.ThemeGalleryDialog
import java.awt.Desktop
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: DesktopAppState) {
    val lang = state.currentLanguage
    val protection by state.controller.protectionState.collectAsState()
    val fixedServer = state.connectionMode == "TUN" && state.killSwitchEnabled
    val tokens = LocalDesktopSurfaceTokens.current
    val scrollState = rememberScrollState()

    var showThemeGallery by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(state.currentThemePreset == DesktopThemePreset.CUSTOM) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Buffered text inputs so editing DNS/MTU/Ports never restarts the tunnel per keystroke
    var dnsInput by remember(state.remoteDnsUrl) { mutableStateOf(state.remoteDnsUrl) }
    var mtuInput by remember(state.tunMtu) { mutableStateOf(state.tunMtu.toString()) }
    var mixedPortInput by remember(state.mixedInboundPort) { mutableStateOf(state.mixedInboundPort.toString()) }
    var clashPortInput by remember(state.clashApiPort) { mutableStateOf(state.clashApiPort.toString()) }
    var lanPortInput by remember(state.lanSharingPort) { mutableStateOf(state.lanSharingPort.toString()) }
    var lanPasswordInput by remember(state.lanSharingPassword) { mutableStateOf(state.lanSharingPassword) }
    val localLanIp = remember { state.detectLocalLanIp() }
    var backupPassword by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Status Feedback
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = DesktopStrings.get("nav_settings", lang),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (statusBanner != null) {
                NebulaBadge(text = statusBanner!!,
                    tint = if (statusBanner == DesktopStrings.get("ports_invalid", lang)) MaterialTheme.colorScheme.error else tokens.success,
                    backgroundAlpha = 0.18f)
            }
        }

        // Categorized Tabs (Clean, Fast, No Endless Wall of Controls)
        NebulaSegmentedTabs(
            tabs = listOf(
                DesktopStrings.get("tab_appearance", lang),
                DesktopStrings.get("tab_tunnel", lang),
                DesktopStrings.get("tab_system", lang),
                DesktopStrings.get("tab_backup", lang)
            ),
            selectedIndex = state.settingsTabIndex,
            onSelect = { state.settingsTabIndex = it },
            modifier = Modifier.fillMaxWidth()
        )

        // Tab Body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (state.settingsTabIndex) {
                // =========================================================
                // TAB 0: APPEARANCE & CUSTOMIZATION
                // =========================================================
                0 -> {
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_theme", lang),
                            icon = Icons.Default.Palette,
                            trailing = {
                                OutlinedButton(
                                    onClick = { showThemeGallery = true },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(DesktopStrings.get("open_theme_gallery", lang), fontSize = 12.sp)
                                }
                            }
                        )

                        Spacer(Modifier.height(14.dp))

                        // Theme Mode: Dark / OLED / Light / System
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NebulaChoiceChip(
                                label = DesktopStrings.get("theme_dark", lang),
                                isSelected = state.currentThemeMode == ThemeMode.DARK,
                                onClick = {
                                    state.currentThemeMode = ThemeMode.DARK
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("theme_oled", lang),
                                isSelected = state.currentThemeMode == ThemeMode.AMOLED,
                                onClick = {
                                    state.currentThemeMode = ThemeMode.AMOLED
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("theme_light", lang),
                                isSelected = state.currentThemeMode == ThemeMode.LIGHT,
                                onClick = {
                                    state.currentThemeMode = ThemeMode.LIGHT
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("theme_system", lang),
                                isSelected = state.currentThemeMode == ThemeMode.SYSTEM,
                                onClick = {
                                    state.currentThemeMode = ThemeMode.SYSTEM
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = tokens.cardBorder)
                        Spacer(Modifier.height(14.dp))

                        // Surface Style: Glass / Solid / Outlined
                        Text(
                            text = DesktopStrings.get("surface_style", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NebulaChoiceChip(
                                label = DesktopStrings.get("surface_glass", lang),
                                isSelected = state.surfaceStyle == SurfaceStyle.GLASS,
                                onClick = {
                                    state.surfaceStyle = SurfaceStyle.GLASS
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("surface_solid", lang),
                                isSelected = state.surfaceStyle == SurfaceStyle.SOLID,
                                onClick = {
                                    state.surfaceStyle = SurfaceStyle.SOLID
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("surface_outlined", lang),
                                isSelected = state.surfaceStyle == SurfaceStyle.OUTLINED,
                                onClick = {
                                    state.surfaceStyle = SurfaceStyle.OUTLINED
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = tokens.cardBorder)
                        Spacer(Modifier.height(14.dp))

                        // Color Presets (FlowRow — wraps cleanly, never clips!)
                        Text(
                            text = DesktopStrings.get("theme_preset", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DesktopThemePreset.entries.forEach { preset ->
                                val isSelected = state.currentThemePreset == preset
                                val dotColor = if (preset == DesktopThemePreset.CUSTOM) {
                                    parseHexColor(state.customAccentHex)
                                } else {
                                    parseHexColor(preset.primaryHex)
                                }
                                NebulaChoiceChip(
                                    label = DesktopStrings.get(preset.displayNameKey, lang),
                                    isSelected = isSelected,
                                    leadingDotColor = dotColor,
                                    onClick = {
                                        state.setThemePreset(preset)
                                        showColorPicker = preset == DesktopThemePreset.CUSTOM
                                    }
                                )
                            }
                        }

                        if (showColorPicker || state.currentThemePreset == DesktopThemePreset.CUSTOM) {
                            Spacer(Modifier.height(14.dp))
                            FullCustomColorPicker(
                                currentHex = state.customAccentHex,
                                onColorChanged = { hex -> state.setCustomAccent(hex) },
                                language = lang
                            )
                        }
                    }

                    // Wallpaper Card
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_wallpaper", lang),
                            icon = Icons.Default.Image
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val chooser = JFileChooser().apply {
                                        dialogTitle = DesktopStrings.get("settings_pick_wallpaper", lang)
                                        fileFilter = FileNameExtensionFilter(
                                            "Image files (*.png, *.jpg, *.jpeg, *.webp)",
                                            "png", "jpg", "jpeg", "webp"
                                        )
                                    }
                                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                        state.setWallpaper(chooser.selectedFile.absolutePath)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("settings_pick_wallpaper", lang), fontSize = 12.5.sp)
                            }

                            if (state.backgroundImagePath != null) {
                                OutlinedButton(
                                    onClick = { state.setWallpaper(null) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(DesktopStrings.get("settings_clear_wallpaper", lang), fontSize = 12.5.sp)
                                }
                            }
                        }

                        if (state.backgroundImagePath != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "${DesktopStrings.get("settings_wallpaper_dim", lang)}: ${(state.backgroundDimAlpha * 100).toInt()}%",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = state.backgroundDimAlpha,
                                onValueChange = { state.setWallpaperDim(it) },
                                valueRange = 0.05f..0.90f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // =========================================================
                // TAB 1: TUNNEL, ANTI-DPI, DNS & PORTS
                // =========================================================
                1 -> {
                    // Mode, Auto-Select Strategy, Ping Probe
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_connection_mode", lang),
                            subtitle = DesktopStrings.get("mode_tun_hint", lang),
                            icon = Icons.Default.Tune
                        )
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NebulaChoiceChip(
                                label = DesktopStrings.get("mode_system_proxy", lang),
                                isSelected = state.connectionMode == "SYSTEM_PROXY",
                                onClick = {
                                    state.selectConnectionMode("SYSTEM_PROXY")
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("mode_tun", lang),
                                isSelected = state.connectionMode == "TUN",
                                onClick = {
                                    state.selectConnectionMode("TUN")
                                }
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = tokens.cardBorder)
                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = DesktopStrings.get(if (fixedServer) "guard_single" else "strategy_title", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        if (!fixedServer) FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        HorizontalDivider(color = tokens.cardBorder)
                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = DesktopStrings.get("probe_method", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NebulaChoiceChip(
                                label = DesktopStrings.get("probe_tcp", lang),
                                isSelected = state.probeMethod == ProbeMethod.TCP_HANDSHAKE,
                                onClick = {
                                    state.probeMethod = ProbeMethod.TCP_HANDSHAKE
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("probe_tls", lang),
                                isSelected = state.probeMethod == ProbeMethod.TLS_HANDSHAKE,
                                onClick = {
                                    state.probeMethod = ProbeMethod.TLS_HANDSHAKE
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                            NebulaChoiceChip(
                                label = DesktopStrings.get("probe_http", lang),
                                isSelected = state.probeMethod == ProbeMethod.HTTP_GET,
                                onClick = {
                                    state.probeMethod = ProbeMethod.HTTP_GET
                                    state.persistSettings(reloadTunnel = false)
                                }
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = tokens.cardBorder)
                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = DesktopStrings.get("settings_sub_sync", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to DesktopStrings.get("sub_sync_off", lang), 6 to "6h", 12 to "12h", 24 to "24h")
                                .forEach { (hours, label) ->
                                    NebulaChoiceChip(
                                        label = label,
                                        isSelected = state.autoUpdateSubscriptionHours == hours,
                                        onClick = {
                                            state.autoUpdateSubscriptionHours = hours
                                            state.persistSettings(reloadTunnel = false)
                                        }
                                    )
                                }
                        }
                    }

                    // Anti-Censorship & Anti-DPI
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_anticensorship", lang),
                            icon = Icons.Default.Security
                        )
                        Spacer(Modifier.height(10.dp))

                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_block_quic", lang),
                            subtitle = DesktopStrings.get("settings_block_quic_sub", lang),
                            checked = state.blockQuic,
                            onCheckedChange = {
                                state.blockQuic = it
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_fragment", lang),
                            subtitle = DesktopStrings.get("settings_fragment_sub", lang),
                            checked = state.fragmentEnabled,
                            onCheckedChange = {
                                state.fragmentEnabled = it
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_fakedns", lang),
                            subtitle = DesktopStrings.get("settings_fakedns_sub", lang),
                            checked = state.fakeDnsEnabled,
                            onCheckedChange = {
                                state.fakeDnsEnabled = it
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_disable_ipv6", lang),
                            subtitle = DesktopStrings.get("settings_disable_ipv6_sub", lang),
                            checked = state.disableIpv6,
                            onCheckedChange = {
                                state.disableIpv6 = it
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_killswitch", lang),
                            subtitle = DesktopStrings.get("settings_killswitch_sub", lang) +
                                if (protection != ProtectionState.OFF) " " + DesktopStrings.get("guard_disconnect", lang) else "",
                            checked = state.killSwitchEnabled && state.connectionMode == "TUN",
                            enabled = state.connectionMode == "TUN" && protection == ProtectionState.OFF,
                            onCheckedChange = {
                                state.killSwitchEnabled = it
                                state.persistSettings(reloadTunnel = true)
                            }
                        )
                    }

                    // Network Safety & Emergency Recovery Card
                    NebulaCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("network_safety_title", lang),
                            subtitle = DesktopStrings.get("network_safety_sub", lang),
                            icon = Icons.Default.Build,
                            trailing = {
                                NebulaBadge(
                                    text = DesktopStrings.get(
                                        if (state.isRunningAsAdmin) "admin_badge_ok" else "admin_badge_user",
                                        lang
                                    ),
                                    tint = if (state.isRunningAsAdmin) tokens.success else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    state.runEmergencyNetworkRepair { report ->
                                        statusBanner = if (report.allSucceeded) {
                                            DesktopStrings.get("repair_network_ok", lang)
                                        } else {
                                            DesktopStrings.get("repair_network_warn", lang)
                                        }
                                    }
                                },
                                enabled = !state.isRepairingNetwork,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("repair_network_btn", lang), fontSize = 12.sp)
                            }
                            if (!state.isRunningAsAdmin) {
                                OutlinedButton(
                                    onClick = { state.openProxySettings() },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(DesktopStrings.get("repair_network_admin_btn", lang), fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Network, DNS & Ports (Explicit Apply Button — no restart per keystroke!)
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_network", lang),
                            icon = Icons.Default.Tune
                        )
                        Spacer(Modifier.height(14.dp))

                        NebulaTextField(
                            value = dnsInput,
                            onValueChange = { dnsInput = it },
                            label = DesktopStrings.get("settings_remote_dns", lang),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NebulaTextField(
                                value = mtuInput,
                                onValueChange = { mtuInput = it.filter { ch -> ch.isDigit() } },
                                label = DesktopStrings.get("settings_mtu", lang),
                                modifier = Modifier.weight(1f)
                            )
                            NebulaTextField(
                                value = mixedPortInput,
                                onValueChange = { mixedPortInput = it.filter { ch -> ch.isDigit() } },
                                label = DesktopStrings.get("settings_mixed_port", lang),
                                modifier = Modifier.weight(1f)
                            )
                            NebulaTextField(
                                value = clashPortInput,
                                onValueChange = { clashPortInput = it.filter { ch -> ch.isDigit() } },
                                label = DesktopStrings.get("settings_clash_port", lang),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = tokens.cardBorder)
                        Spacer(Modifier.height(10.dp))

                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_lan_sharing", lang),
                            subtitle = "${DesktopStrings.get("settings_lan_sharing_sub", lang)} ($localLanIp:${state.lanSharingPort})",
                            checked = state.lanSharingEnabled && !fixedServer,
                            enabled = !fixedServer,
                            onCheckedChange = {
                                state.lanSharingEnabled = it
                                state.persistSettings(reloadTunnel = true)
                            }
                        )

                        if (state.lanSharingEnabled && !fixedServer) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                NebulaTextField(
                                    value = lanPortInput,
                                    onValueChange = { lanPortInput = it.filter { ch -> ch.isDigit() } },
                                    label = DesktopStrings.get("settings_lan_port", lang),
                                    modifier = Modifier.weight(0.38f)
                                )
                                NebulaTextField(
                                    value = lanPasswordInput,
                                    sensitiveFieldLanguage = lang,
                                    onValueChange = { lanPasswordInput = it },
                                    label = DesktopStrings.get("settings_lan_password", lang),
                                    modifier = Modifier.weight(0.62f)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = {
                                    val ports = listOf(mixedPortInput, clashPortInput, lanPortInput)
                                        .take(if (state.lanSharingEnabled && !fixedServer) 3 else 2).map { it.toIntOrNull() }
                                    if (ports.any { it == null || it !in 1024..65535 } || ports.distinct().size != ports.size) {
                                        statusBanner = DesktopStrings.get("ports_invalid", lang)
                                        return@Button
                                    }
                                    state.remoteDnsUrl = dnsInput.trim().ifBlank { "https://1.1.1.1/dns-query" }
                                    state.tunMtu = (mtuInput.toIntOrNull() ?: 1400).coerceIn(1280, 9000)
                                    state.mixedInboundPort = (mixedPortInput.toIntOrNull() ?: 2080).coerceIn(1024, 65535)
                                    state.clashApiPort = (clashPortInput.toIntOrNull() ?: 9090).coerceIn(1024, 65535)
                                    state.lanSharingPort = (lanPortInput.toIntOrNull() ?: 2081).coerceIn(1024, 65535)
                                    state.lanSharingPassword = lanPasswordInput.trim()
                                    state.persistSettings(reloadTunnel = true)
                                    statusBanner = DesktopStrings.get("settings_saved_banner", lang)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("settings_apply_network", lang), fontSize = 12.5.sp)
                            }
                        }
                    }
                }

                // =========================================================
                // TAB 2: SYSTEM, LANGUAGE & WINDOW
                // =========================================================
                2 -> {
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_language", lang),
                            icon = Icons.Default.Language
                        )
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (l in AppLanguage.entries) {
                                NebulaChoiceChip(
                                    label = l.displayName,
                                    isSelected = state.currentLanguage == l,
                                    onClick = {
                                        state.currentLanguage = l
                                        state.persistSettings(reloadTunnel = false)
                                    }
                                )
                            }
                        }
                    }

                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("settings_windows", lang),
                            icon = Icons.Default.Computer
                        )
                        Spacer(Modifier.height(10.dp))

                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_autostart", lang),
                            subtitle = DesktopStrings.get("settings_autostart_sub", lang),
                            checked = state.autostartEnabled,
                            onCheckedChange = { state.updateAutostart(it, state.autostartMinimized) }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_autostart_minimized", lang),
                            subtitle = DesktopStrings.get("settings_autostart_min_sub", lang),
                            checked = state.autostartMinimized,
                            enabled = state.autostartEnabled,
                            onCheckedChange = { state.updateAutostart(state.autostartEnabled, it) }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_close_to_tray", lang),
                            subtitle = DesktopStrings.get("settings_close_to_tray_sub", lang),
                            checked = state.closeToTray,
                            onCheckedChange = {
                                state.closeToTray = it
                                state.persistSettings(reloadTunnel = false)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("always_on_top", lang),
                            subtitle = DesktopStrings.get("always_on_top_sub", lang),
                            checked = state.isAlwaysOnTop,
                            onCheckedChange = {
                                state.isAlwaysOnTop = it
                                state.persistSettings(reloadTunnel = false)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_hotkeys", lang),
                            subtitle = DesktopStrings.get("settings_hotkeys_sub", lang),
                            checked = state.globalHotkeysEnabled,
                            onCheckedChange = {
                                state.globalHotkeysEnabled = it
                                state.persistSettings(reloadTunnel = false)
                            }
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.6f))
                        NebulaToggleRow(
                            title = DesktopStrings.get("settings_autoconnect", lang),
                            subtitle = DesktopStrings.get("settings_autoconnect_sub", lang),
                            checked = state.autoConnectOnLaunch,
                            onCheckedChange = {
                                state.autoConnectOnLaunch = it
                                state.persistSettings(reloadTunnel = false)
                            }
                        )
                    }
                }

                // =========================================================
                // TAB 3: ENCRYPTED BACKUP & ABOUT
                // =========================================================
                3 -> {
                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("backup_title", lang),
                            subtitle = DesktopStrings.get("backup_sub", lang),
                            icon = Icons.Default.Backup
                        )
                        Spacer(Modifier.height(14.dp))

                        NebulaTextField(
                            value = backupPassword,
                            onValueChange = { backupPassword = it },
                            label = DesktopStrings.get("backup_password", lang),
                            sensitiveFieldLanguage = lang,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                enabled = backupPassword.isNotBlank(),
                                onClick = {
                                    val chooser = JFileChooser().apply {
                                        dialogTitle = DesktopStrings.get("backup_export", lang)
                                        selectedFile = File("nebula-${DesktopAppState.APP_VERSION}.nebulabackup")
                                    }
                                    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                        state.exportBackup(chooser.selectedFile, backupPassword) { ok, msg ->
                                            statusBanner = if (ok) "Backup saved: $msg" else msg
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("backup_export", lang), fontSize = 12.5.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    val chooser = JFileChooser().apply {
                                        dialogTitle = DesktopStrings.get("backup_import", lang)
                                        fileFilter = FileNameExtensionFilter("Nebula Backup (*.nebulabackup, *.json)", "nebulabackup", "json")
                                    }
                                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                        state.importBackup(chooser.selectedFile, backupPassword) { ok, msg ->
                                            statusBanner = if (ok) "Restored: $msg" else msg
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("backup_import", lang), fontSize = 12.5.sp)
                            }
                        }
                    }

                    NebulaCard(modifier = Modifier.fillMaxWidth()) {
                        NebulaSectionTitle(
                            title = DesktopStrings.get("about_title", lang),
                            icon = Icons.Default.Info
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Nebula VPN Desktop v${DesktopAppState.APP_VERSION}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "sing-box  •  Windows DPAPI  •  AES-256-GCM",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.workingDir.absolutePath,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                enabled = !state.isCheckingUpdates && !state.isDownloadingUpdate,
                                onClick = { state.checkForUpdates(userInitiated = true) },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                val btnLabel = when {
                                    state.isCheckingUpdates -> DesktopStrings.get("update_checking", lang)
                                    state.availableUpdate != null -> "${DesktopStrings.get("update_action_update", lang)} v${state.availableUpdate!!.version}"
                                    else -> DesktopStrings.get("update_check_btn", lang)
                                }
                                Text(btnLabel, fontSize = 12.5.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        if (Desktop.isDesktopSupported()) {
                                            Desktop.getDesktop().open(state.workingDir)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("about_open_folder", lang), fontSize = 12.5.sp)
                            }
                        }
                        state.updateStatusNotice?.let { notice ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = notice,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        state.updateErrorMessage?.takeIf { !state.showUpdateDialog }?.let { err ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = err,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showThemeGallery) {
        ThemeGalleryDialog(
            currentPresetId = state.currentThemePreset.id,
            language = lang,
            onDismiss = { showThemeGallery = false },
            onApplyTheme = { pack ->
                state.applyThemePack(pack)
                statusBanner = "${pack.name} ✓"
            }
        )
    }
}
