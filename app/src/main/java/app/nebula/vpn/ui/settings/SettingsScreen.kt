package app.nebula.vpn.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebula.vpn.BuildConfig
import app.nebula.vpn.R
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.ui.components.DemoModeControlDialog
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaConfirmationDialog
import app.nebula.vpn.ui.components.NebulaContentDialog
import app.nebula.vpn.ui.components.NebulaEmptyState
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaListRow
import app.nebula.vpn.ui.components.NebulaModalSheet
import app.nebula.vpn.ui.components.NebulaSectionHeader
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.components.NebulaSwitch
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToRouting: () -> Unit,
    onNavigateToAppearance: () -> Unit,
    onNavigateToDoctor: () -> Unit,
    onNavigateToTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val killSwitch by viewModel.killSwitchEnabled.collectAsState()
    val fakeDns by viewModel.fakeDnsEnabled.collectAsState()
    val bypassLan by viewModel.bypassLanEnabled.collectAsState()
    val bootAutostart by viewModel.bootAutostartEnabled.collectAsState()
    val remoteDns by viewModel.remoteDnsUrl.collectAsState()
    val ipv6Enabled by viewModel.ipv6Enabled.collectAsState()
    val blockQuic by viewModel.blockQuic.collectAsState()
    val routingMode by viewModel.routingMode.collectAsState()
    val activeTheme by viewModel.activeTheme.collectAsState()
    val biometricLock by viewModel.biometricLockEnabled.collectAsState()
    val flagSecure by viewModel.flagSecureEnabled.collectAsState()
    val currentLang by viewModel.currentLanguageCode.collectAsState()
    val pingMode by viewModel.pingMode.collectAsState()
    val protectWearable by viewModel.protectWearable.collectAsState()
    val allowBypass by viewModel.allowBypass.collectAsState()
    val bindUnderlyingNetworks by viewModel.bindUnderlyingNetworks.collectAsState()
    val isMetered by viewModel.isMetered.collectAsState()
    val lanSharingEnabled by viewModel.lanSharingEnabled.collectAsState()
    val lanSharingPort by viewModel.lanSharingPort.collectAsState()
    val lanSharingPassword by viewModel.lanSharingPassword.collectAsState()
    val ipv6Mode by viewModel.ipv6Mode.collectAsState()
    val autoSelectMode by viewModel.autoSelectMode.collectAsState()
    val tlsFragmentEnabled by viewModel.tlsFragmentEnabled.collectAsState()
    val clashApiEnabled by viewModel.clashApiEnabled.collectAsState()
    val subAutoUpdateHours by viewModel.subscriptionAutoUpdateHours.collectAsState()
    val isDemoMode by viewModel.isDemoMode.collectAsState()
    val demoScenario by viewModel.demoScenario.collectAsState()
    val demoConnectionPreset by viewModel.demoConnectionPreset.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showPanicDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showConnectionSheet by remember { mutableStateOf(false) }
    var showPingModeSheet by remember { mutableStateOf(false) }
    var showTunnelDialog by remember { mutableStateOf(false) }
    var showCompatibilitySheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showDemoDialog by remember { mutableStateOf(false) }
    var aboutTapCount by remember { mutableIntStateOf(0) }
    var lastAboutTapMs by remember { mutableLongStateOf(0L) }

    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    if (showDemoDialog) {
        DemoModeControlDialog(
            scenario = demoScenario,
            connectionPreset = demoConnectionPreset,
            onSelectScenario = { viewModel.setDemoScenario(it) },
            onSelectConnection = { viewModel.setDemoConnectionPreset(it) },
            onExitDemo = { viewModel.exitDemoMode() },
            onDismiss = { showDemoDialog = false }
        )
    }

    if (showPanicDialog) {
        NebulaConfirmationDialog(
            title = stringResource(R.string.panic_wipe),
            message = stringResource(R.string.panic_wipe_confirm),
            confirmText = stringResource(R.string.panic_wipe),
            cancelText = stringResource(R.string.common_cancel),
            isDestructive = true,
            onConfirm = {
                viewModel.panicWipe()
                showPanicDialog = false
            },
            onDismiss = { showPanicDialog = false }
        )
    }

    if (showLanguageDialog) {
        NebulaModalSheet(
            title = stringResource(R.string.language_title),
            onDismiss = { showLanguageDialog = false }
        ) {
            val langs = listOf(
                "en" to "English (Default)",
                "ru" to "Русский",
                "uk" to "Українська",
                "zh-CN" to "简体中文",
                "de" to "Deutsch"
            )
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                langs.forEach { (code, label) ->
                    val isSelected = currentLang == code || (code == "zh-CN" && currentLang == "zh")
                    NebulaColumnCard(
                        selected = isSelected,
                        onClick = {
                            viewModel.changeLanguage(code)
                            showLanguageDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = colors.textPrimary
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectionSheet) {
        NebulaModalSheet(
            title = stringResource(R.string.settings_connection_title),
            onDismiss = { showConnectionSheet = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                SheetToggleRow(
                    title = stringResource(R.string.settings_autostart_title),
                    subtitle = stringResource(R.string.settings_autostart_desc),
                    checked = bootAutostart,
                    onCheckedChange = { viewModel.setBootAutostart(it) }
                )
                SheetToggleRow(
                    title = stringResource(R.string.settings_bypass_lan_title),
                    subtitle = stringResource(R.string.settings_bypass_lan_desc),
                    checked = bypassLan,
                    onCheckedChange = { viewModel.setBypassLan(it) }
                )
                SheetToggleRow(
                    title = stringResource(R.string.settings_killswitch_title),
                    subtitle = stringResource(R.string.settings_killswitch_desc),
                    checked = killSwitch,
                    onCheckedChange = { viewModel.setKillSwitch(it) }
                )
            }
        }
    }

    if (showPingModeSheet) {
        NebulaModalSheet(
            title = stringResource(R.string.settings_ping_method_title),
            onDismiss = { showPingModeSheet = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                NebulaColumnCard(
                    selected = pingMode == "TCP",
                    onClick = {
                        viewModel.setPingMode("TCP")
                        showPingModeSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.settings_ping_tcp_title),
                        style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_ping_tcp_desc),
                        style = typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                NebulaColumnCard(
                    selected = pingMode == "HTTP",
                    onClick = {
                        viewModel.setPingMode("HTTP")
                        showPingModeSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.settings_ping_http_title),
                        style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_ping_http_desc),
                        style = typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }

    if (showTunnelDialog) {
        var tempDns by remember(remoteDns) { mutableStateOf(remoteDns) }
        NebulaContentDialog(
            title = stringResource(R.string.settings_tunnel_dns_title),
            confirmText = stringResource(R.string.settings_save),
            cancelText = stringResource(R.string.common_cancel),
            onConfirm = {
                viewModel.setRemoteDns(tempDns.trim())
                showTunnelDialog = false
            },
            onDismiss = { showTunnelDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                SheetToggleRow(
                    title = stringResource(R.string.settings_fake_dns_title),
                    subtitle = stringResource(R.string.settings_fake_dns_desc),
                    checked = fakeDns,
                    onCheckedChange = { viewModel.setFakeDns(it) }
                )
                Text(
                    text = stringResource(R.string.settings_remote_dns_title),
                    style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                OutlinedTextField(
                    value = tempDns,
                    onValueChange = { tempDns = it },
                    singleLine = true,
                    shape = shapes.md,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    listOf(
                        "Cloudflare" to "https://1.1.1.1/dns-query",
                        "Google" to "https://dns.google/dns-query",
                        "AdGuard" to "https://dns.adguard-dns.com/dns-query"
                    ).forEach { (name, url) ->
                        NebulaFilterChip(
                            text = name,
                            isSelected = tempDns == url,
                            onClick = { tempDns = url }
                        )
                    }
                }
            }
        }
    }

    if (showCompatibilitySheet) {
        var tempLanPort by remember(lanSharingPort) { mutableStateOf(lanSharingPort.toString()) }
        var tempLanPassword by remember(lanSharingPassword) { mutableStateOf(lanSharingPassword) }

        NebulaModalSheet(
            title = stringResource(R.string.settings_compatibility_title),
            onDismiss = { showCompatibilitySheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                SheetToggleRow(
                    title = stringResource(R.string.settings_wearable_protect_title),
                    subtitle = stringResource(R.string.settings_wearable_protect_desc),
                    checked = protectWearable,
                    onCheckedChange = { viewModel.setProtectWearable(it) }
                )
                SheetToggleRow(
                    title = stringResource(R.string.settings_quic_policy_title),
                    subtitle = stringResource(R.string.settings_quic_policy_desc),
                    checked = blockQuic,
                    onCheckedChange = { viewModel.setBlockQuic(it) }
                )

                Text(
                    text = stringResource(R.string.settings_ipv6_mode_title),
                    style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.settings_ipv6_mode_desc),
                    style = typography.bodySmall,
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    listOf(
                        "OFF" to R.string.settings_ipv6_off,
                        "ON" to R.string.settings_ipv6_on,
                        "FOLLOW_NETWORK" to R.string.settings_ipv6_follow
                    ).forEach { (mode, strRes) ->
                        NebulaFilterChip(
                            text = stringResource(strRes),
                            isSelected = ipv6Mode == mode,
                            onClick = { viewModel.setIpv6Mode(mode) }
                        )
                    }
                }

                SheetToggleRow(
                    title = stringResource(R.string.settings_vpn_bypass_title),
                    subtitle = stringResource(R.string.settings_vpn_bypass_desc),
                    checked = allowBypass,
                    onCheckedChange = { viewModel.setAllowBypass(it) }
                )
                SheetToggleRow(
                    title = stringResource(R.string.settings_vpn_bind_networks_title),
                    subtitle = stringResource(R.string.settings_vpn_bind_networks_desc),
                    checked = bindUnderlyingNetworks,
                    onCheckedChange = { viewModel.setBindUnderlyingNetworks(it) }
                )
                SheetToggleRow(
                    title = stringResource(R.string.settings_vpn_metered_title),
                    subtitle = stringResource(R.string.settings_vpn_metered_desc),
                    checked = isMetered,
                    onCheckedChange = { viewModel.setIsMetered(it) }
                )

                NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                    SheetToggleRow(
                        title = stringResource(R.string.settings_lan_sharing_title),
                        subtitle = stringResource(R.string.settings_lan_sharing_desc),
                        checked = lanSharingEnabled,
                        onCheckedChange = { viewModel.setLanSharingEnabled(it) }
                    )
                    if (lanSharingEnabled) {
                        Spacer(modifier = Modifier.height(spacing.xs))
                        NebulaBanner(
                            title = stringResource(R.string.settings_lan_sharing_warning),
                            tone = NebulaBannerTone.WARNING
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            OutlinedTextField(
                                value = tempLanPort,
                                onValueChange = {
                                    tempLanPort = it
                                    it.toIntOrNull()?.let { p ->
                                        if (p in 1024..65535) viewModel.setLanSharingPort(p)
                                    }
                                },
                                label = { Text(stringResource(R.string.settings_lan_sharing_port)) },
                                singleLine = true,
                                shape = shapes.md,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = tempLanPassword,
                                onValueChange = {
                                    tempLanPassword = it
                                    viewModel.setLanSharingPassword(it)
                                },
                                label = { Text(stringResource(R.string.settings_lan_sharing_password)) },
                                singleLine = true,
                                shape = shapes.md,
                                modifier = Modifier.weight(1.4f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAboutDialog) {
        val enabledMsg = stringResource(R.string.demo_mode_enabled_toast)
        val disabledMsg = stringResource(R.string.demo_mode_disabled_toast)
        NebulaContentDialog(
            title = stringResource(R.string.about_title),
            confirmText = stringResource(R.string.settings_close),
            cancelText = stringResource(R.string.common_cancel),
            onConfirm = { showAboutDialog = false },
            onDismiss = { showAboutDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    text = stringResource(
                        R.string.settings_version_build,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    ),
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable {
                            val now = System.currentTimeMillis()
                            aboutTapCount = if (now - lastAboutTapMs > 3000L) 1 else aboutTapCount + 1
                            lastAboutTapMs = now
                            if (aboutTapCount >= 7) {
                                aboutTapCount = 0
                                val nowEnabled = viewModel.toggleDemoMode()
                                showAboutDialog = false
                                scope.launch {
                                    snackbarHostState.showSnackbar(if (nowEnabled) enabledMsg else disabledMsg)
                                }
                                if (nowEnabled) showDemoDialog = true
                            } else if (aboutTapCount >= 4) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.settings_demo_taps_left, 7 - aboutTapCount)
                                    )
                                }
                            }
                        }
                )
                Text(
                    text = stringResource(R.string.settings_core_label),
                    style = typography.bodySmall,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.settings_about_protocols),
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
                Text(
                    text = stringResource(R.string.settings_about_privacy),
                    style = typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.statusOk
                )
                Text(
                    text = stringResource(R.string.settings_theme_reset_hint),
                    style = typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }

    val themeNameLabel = when (activeTheme.presetId) {
        "aurora_glass" -> "Aurora Glass"
        "clean_mono" -> "Clean Mono"
        "soft_material" -> "Soft Material"
        "emerald_cyber" -> "Cyber Emerald"
        "oled_crimson" -> stringResource(R.string.preset_oled_crimson)
        "cyber_violet" -> stringResource(R.string.preset_cyber_violet)
        "monochrome" -> stringResource(R.string.preset_monochrome)
        else -> activeTheme.name.ifBlank { stringResource(R.string.custom_theme) }
    }

    val routingValueLabel = when (routingMode) {
        AppRoutingMode.GLOBAL -> stringResource(R.string.mode_global)
        AppRoutingMode.BYPASS_APPS -> stringResource(R.string.mode_bypass)
        AppRoutingMode.FORWARD_APPS -> stringResource(R.string.mode_forward)
    }

    val languageValueLabel = when (currentLang) {
        "ru" -> "Русский"
        "uk" -> "Українська"
        "zh-CN", "zh" -> "简体中文"
        "de" -> "Deutsch"
        else -> "English"
    }

    val resetToastText = stringResource(R.string.theme_reset_toast)

    // Resolved labels for instant live filtering
    val titleAppearance = stringResource(R.string.appearance_title)
    val titleRouting = stringResource(R.string.routing_apps)
    val titleKillSwitch = stringResource(R.string.kill_switch)
    val titlePing = stringResource(R.string.settings_ping_method_title)
    val titleDns = stringResource(R.string.dns_title)
    val titleQuic = stringResource(R.string.settings_block_quic_title)
    val titleIpv6 = stringResource(R.string.settings_ipv6_title)
    val titleCompat = stringResource(R.string.settings_compatibility_title)
    val titleDoctor = stringResource(R.string.doctor_title)
    val titleLogs = stringResource(R.string.logs_title)
    val titleBiometric = stringResource(R.string.biometric_lock)
    val titleFlagSecure = stringResource(R.string.flag_secure)
    val titlePanic = stringResource(R.string.panic_wipe)
    val titleLang = stringResource(R.string.language_title)
    val titleAbout = stringResource(R.string.about_title)
    val titleUpdates = stringResource(R.string.update_check_title)
    val updateState by app.nebula.vpn.ui.update.AndroidAppUpdater.state.collectAsState()
    val upToDateToast = stringResource(R.string.update_up_to_date_toast)

    LaunchedEffect(updateState.isUpToDateChecked, updateState.errorMessage) {
        when {
            updateState.isUpToDateChecked -> {
                app.nebula.vpn.ui.update.AndroidAppUpdater.consumeUpToDateNotice()
                snackbarHostState.showSnackbar(upToDateToast)
            }
            !updateState.errorMessage.isNullOrBlank() && !updateState.showDialog -> {
                val msg = updateState.errorMessage!!
                app.nebula.vpn.ui.update.AndroidAppUpdater.consumeErrorMessage()
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    fun matches(vararg haystacks: String): Boolean {
        val q = searchQuery.trim()
        if (q.isEmpty()) return true
        return haystacks.any { it.contains(q, ignoreCase = true) }
    }

    val showAppearanceGroup = matches(titleAppearance, themeNameLabel, "theme", "design", "Design Lab")
    val showConnectionGroup = matches(
        titleRouting, routingValueLabel, titleKillSwitch, titlePing, titleDns,
        titleQuic, titleIpv6, titleCompat, "sing-box", "DNS", "QUIC", "IPv6", "Wear OS"
    )
    val showDiagnosticsGroup = matches(titleDoctor, titleLogs, "Doctor", "Logs", "Demo")
    val showSystemGroup = matches(
        titleBiometric, titleFlagSecure, titlePanic, titleLang, languageValueLabel,
        titleUpdates, titleAbout, "Privacy", "About", "Update", "Обновление"
    )

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data -> NebulaSnackbar(data) }
        },
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                contentPadding = PaddingValues(
                    start = spacing.md,
                    end = spacing.md,
                    top = spacing.xs,
                    bottom = 32.dp
                ),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
            ) {
                item(key = "settings_header_search") {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = typography.displayMedium.copy(fontWeight = FontWeight.Black),
                            color = colors.textPrimary
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(stringResource(R.string.settings_search_hint), color = colors.textMuted)
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    NebulaIconButton(
                                        icon = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.common_cancel),
                                        onClick = { searchQuery = "" }
                                    )
                                }
                            },
                            singleLine = true,
                            shape = shapes.md,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.borderSubtle,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (!showAppearanceGroup && !showConnectionGroup && !showDiagnosticsGroup && !showSystemGroup) {
                    item(key = "settings_no_results") {
                        NebulaEmptyState(
                            title = stringResource(R.string.settings_title),
                            description = stringResource(R.string.settings_no_matches, searchQuery),
                            buttonText = stringResource(R.string.common_cancel),
                            onButtonClick = { searchQuery = "" },
                            modifier = Modifier.fillMaxWidth().padding(top = spacing.lg)
                        )
                    }
                }

                // 1. Design & Appearance Section (prominent Hub card with live swatch preview)
                if (showAppearanceGroup) {
                    item(key = "sec_appearance") {
                        NebulaSectionHeader(title = stringResource(R.string.settings_group_appearance))
                        Spacer(modifier = Modifier.height(spacing.xs))
                        NebulaColumnCard(
                            accentHighlight = colors.primary,
                            onClick = onNavigateToAppearance,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(shapes.chip)
                                            .background(colors.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Palette,
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(spacing.sm))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = titleAppearance,
                                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "$themeNameLabel · ${activeTheme.surfaceStyle.name}",
                                            style = typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(colors.primary, colors.accent, colors.surfaceElevated).forEach { swatch ->
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                                .border(1.dp, colors.borderSubtle, CircleShape)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Connection & sing-box Engine Section
                if (showConnectionGroup) {
                    item(key = "sec_connection") {
                        NebulaSectionHeader(title = stringResource(R.string.settings_group_connection))
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (matches(titleRouting, routingValueLabel)) {
                                SettingsNavRow(
                                    icon = Icons.Default.Apps,
                                    title = titleRouting,
                                    trailingText = routingValueLabel,
                                    onClick = onNavigateToRouting
                                )
                            }
                            if (matches(titleKillSwitch, "autostart", "LAN")) {
                                SettingsNavRow(
                                    icon = Icons.Default.FlashOn,
                                    title = titleKillSwitch,
                                    trailingText = if (killSwitch) "ON" else "OFF",
                                    onClick = { showConnectionSheet = true }
                                )
                            }
                            if (matches(titlePing, pingMode)) {
                                SettingsNavRow(
                                    icon = Icons.Default.Speed,
                                    title = titlePing,
                                    trailingText = if (pingMode == "HTTP") "HTTP 204" else "TCP",
                                    onClick = { showPingModeSheet = true }
                                )
                            }
                            if (matches(titleDns, remoteDns, "Fake-DNS")) {
                                SettingsNavRow(
                                    icon = Icons.Default.Dns,
                                    title = titleDns,
                                    trailingText = if (fakeDns) "Fake-DNS" else "DoH",
                                    onClick = { showTunnelDialog = true }
                                )
                            }
                            if (matches(titleQuic, "QUIC", "UDP")) {
                                NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                                    SheetToggleRow(
                                        title = titleQuic,
                                        subtitle = stringResource(R.string.settings_block_quic_desc),
                                        checked = blockQuic,
                                        onCheckedChange = { viewModel.setBlockQuic(it) }
                                    )
                                }
                            }
                            if (matches(titleIpv6, "IPv6")) {
                                NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                                    SheetToggleRow(
                                        title = titleIpv6,
                                        subtitle = stringResource(R.string.settings_ipv6_desc),
                                        checked = ipv6Enabled,
                                        onCheckedChange = { viewModel.setIpv6Enabled(it) }
                                    )
                                }
                            }
                            if (matches(titleCompat, "Wear OS", "Galaxy Watch")) {
                                SettingsNavRow(
                                    icon = Icons.Default.Devices,
                                    title = titleCompat,
                                    trailingText = if (protectWearable) {
                                        stringResource(R.string.settings_compat_protected)
                                    } else {
                                        stringResource(R.string.settings_compat_standard)
                                    },
                                    onClick = { showCompatibilitySheet = true }
                                )
                            }
                            val strategyLabel = when (autoSelectMode) {
                                "URL_TEST" -> stringResource(R.string.settings_node_strategy_urltest)
                                "FALLBACK" -> stringResource(R.string.settings_node_strategy_fallback)
                                else -> stringResource(R.string.settings_node_strategy_single)
                            }
                            if (matches(stringResource(R.string.settings_node_strategy), strategyLabel, "URL-Test", "Failover")) {
                                SettingsNavRow(
                                    icon = Icons.Default.Speed,
                                    title = stringResource(R.string.settings_node_strategy),
                                    trailingText = strategyLabel,
                                    onClick = {
                                        val next = when (autoSelectMode) {
                                            "SINGLE" -> "URL_TEST"
                                            "URL_TEST" -> "FALLBACK"
                                            else -> "SINGLE"
                                        }
                                        viewModel.setAutoSelectMode(next)
                                    }
                                )
                            }
                            if (matches(stringResource(R.string.settings_tls_fragment), "DPI", "Fragment")) {
                                NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                                    SheetToggleRow(
                                        title = stringResource(R.string.settings_tls_fragment),
                                        subtitle = stringResource(R.string.settings_tls_fragment_desc),
                                        checked = tlsFragmentEnabled,
                                        onCheckedChange = { viewModel.setTlsFragmentEnabled(it) }
                                    )
                                }
                            }
                            if (matches(stringResource(R.string.settings_clash_api), "Clash", "Connections")) {
                                NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                                    SheetToggleRow(
                                        title = stringResource(R.string.settings_clash_api),
                                        subtitle = stringResource(R.string.settings_clash_api_desc),
                                        checked = clashApiEnabled,
                                        onCheckedChange = { viewModel.setClashApiEnabled(it) }
                                    )
                                }
                            }
                            val subUpdateLabel = if (subAutoUpdateHours <= 0) {
                                stringResource(R.string.settings_sub_auto_update_off)
                            } else {
                                stringResource(R.string.settings_sub_auto_update_hours, subAutoUpdateHours)
                            }
                            if (matches(stringResource(R.string.settings_sub_auto_update), subUpdateLabel, "Subscription")) {
                                SettingsNavRow(
                                    icon = Icons.Default.Dns,
                                    title = stringResource(R.string.settings_sub_auto_update),
                                    trailingText = subUpdateLabel,
                                    onClick = {
                                        val nextHours = when (subAutoUpdateHours) {
                                            0 -> 6
                                            6 -> 12
                                            12 -> 24
                                            24 -> 48
                                            else -> 0
                                        }
                                        viewModel.setSubscriptionAutoUpdateHours(nextHours)
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. Diagnostics & Tools Section
                if (showDiagnosticsGroup) {
                    item(key = "sec_diagnostics") {
                        NebulaSectionHeader(title = stringResource(R.string.settings_group_diagnostics))
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (matches(titleDoctor, "Doctor")) {
                                SettingsNavRow(
                                    icon = Icons.Default.MedicalServices,
                                    title = titleDoctor,
                                    trailingText = stringResource(R.string.fix_issue),
                                    onClick = onNavigateToDoctor
                                )
                            }
                            if (matches(titleLogs, "Logs", "Tools")) {
                                SettingsNavRow(
                                    icon = Icons.Default.Build,
                                    title = titleLogs,
                                    trailingText = stringResource(R.string.tools_tab_logs),
                                    onClick = onNavigateToTools
                                )
                            }
                            if (isDemoMode && matches("Demo")) {
                                SettingsNavRow(
                                    icon = Icons.Default.Shield,
                                    title = stringResource(R.string.demo_mode_title),
                                    trailingText = "${demoScenario.name} · ${demoConnectionPreset.name}",
                                    onClick = { showDemoDialog = true }
                                )
                            }
                        }
                    }
                }

                // 4. Security, Language & About Section
                if (showSystemGroup) {
                    item(key = "sec_system") {
                        NebulaSectionHeader(title = stringResource(R.string.settings_group_system))
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (matches(titleBiometric, "PIN")) {
                                NebulaListRow(
                                    title = titleBiometric,
                                    subtitle = stringResource(R.string.settings_biometric_desc),
                                    leadingIcon = Icons.Default.Fingerprint,
                                    trailingContent = {
                                        NebulaSwitch(
                                            checked = biometricLock,
                                            onCheckedChange = { viewModel.setBiometricLock(it) }
                                        )
                                    },
                                    onClick = { viewModel.setBiometricLock(!biometricLock) }
                                )
                            }
                            if (matches(titleFlagSecure, "FLAG_SECURE")) {
                                NebulaListRow(
                                    title = titleFlagSecure,
                                    subtitle = stringResource(R.string.settings_flag_secure_desc),
                                    leadingIcon = Icons.Default.Security,
                                    trailingContent = {
                                        NebulaSwitch(
                                            checked = flagSecure,
                                            onCheckedChange = { viewModel.setFlagSecure(it) }
                                        )
                                    },
                                    onClick = { viewModel.setFlagSecure(!flagSecure) }
                                )
                            }
                            if (matches(titleLang, languageValueLabel)) {
                                SettingsNavRow(
                                    icon = Icons.Default.Language,
                                    title = titleLang,
                                    trailingText = languageValueLabel,
                                    onClick = { showLanguageDialog = true }
                                )
                            }
                            if (matches(titlePanic, "Wipe")) {
                                NebulaListRow(
                                    title = titlePanic,
                                    subtitle = stringResource(R.string.panic_wipe_confirm),
                                    leadingIcon = Icons.Default.DeleteForever,
                                    leadingTint = colors.statusError,
                                    titleColor = colors.statusError,
                                    showChevron = true,
                                    onClick = { showPanicDialog = true }
                                )
                            }
                            if (matches(titleUpdates, "Update", "Обновление")) {
                                val available = updateState.availableUpdate
                                val updateTrailing = when {
                                    updateState.isChecking -> stringResource(R.string.update_checking)
                                    updateState.isDownloading -> stringResource(R.string.update_downloading_pct, (updateState.downloadProgress * 100).toInt())
                                    available != null -> stringResource(R.string.update_available_badge, available.version)
                                    else -> "v${BuildConfig.VERSION_NAME}"
                                }
                                SettingsNavRow(
                                    icon = Icons.Default.SystemUpdate,
                                    title = titleUpdates,
                                    trailingText = updateTrailing,
                                    onClick = {
                                        app.nebula.vpn.ui.update.AndroidAppUpdater.checkForUpdates(userInitiated = true)
                                    }
                                )
                            }
                            if (matches(titleAbout, "About", BuildConfig.VERSION_NAME)) {
                                NebulaListRow(
                                    title = titleAbout,
                                    trailingText = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    leadingIcon = Icons.Default.Info,
                                    showChevron = true,
                                    modifier = Modifier.combinedClickable(
                                        onClick = { showAboutDialog = true },
                                        onLongClick = {
                                            viewModel.resetThemeToDefault()
                                            scope.launch {
                                                snackbarHostState.showSnackbar(resetToastText)
                                            }
                                        }
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    trailingText: String,
    onClick: () -> Unit
) {
    NebulaListRow(
        title = title,
        leadingIcon = icon,
        trailingText = trailingText,
        showChevron = true,
        onClick = onClick
    )
}

@Composable
private fun SheetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = typography.bodySmall,
                color = colors.textSecondary
            )
        }
        NebulaSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
