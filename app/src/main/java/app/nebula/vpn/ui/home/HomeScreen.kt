package app.nebula.vpn.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nebula.vpn.R
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import app.nebula.vpn.ui.components.DemoModeControlDialog
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.components.NebulaConnectControl
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.appearance.Face
import app.nebula.vpn.ui.appearance.buttonLibrary
import app.nebula.vpn.ui.appearance.StudioControl
import app.nebula.vpn.ui.theme.LocalAmbientAnimationsActive
import app.nebula.vpn.ui.theme.LocalReduceMotion
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaTheme

private fun androidx.compose.ui.text.TextStyle.tnum() = copy(fontFeatureSettings = "tnum")

private fun ConnectionState.errorMessageOrNull(): String? = when (this) {
    is ConnectionState.Error -> message
    is ConnectionState.Failed -> reason
    else -> null
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    servers: app.nebula.vpn.ui.servers.ServersViewModel,
    pauseBackdrop: androidx.compose.runtime.MutableState<Boolean>,
    rules: List<app.nebula.vpn.core.model.RoutingRule>,
    onAppearance: () -> Unit,
    onNavigateToServers: () -> Unit,
    onRequestConnect: () -> Unit = {},
    onNavigateToRouting: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToDoctor: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onHomeScreenVisible()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> viewModel.onHomeScreenVisible()
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> viewModel.onHomeScreenHidden()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onHomeScreenHidden()
        }
    }

    val connectionState by viewModel.connectionState.collectAsState()
    val trafficStats by viewModel.trafficStats.collectAsState()
    val downloadHistory by viewModel.downloadHistory.collectAsState()
    val uploadHistory by viewModel.uploadHistory.collectAsState()
    val selectedProfile by viewModel.selectedProfile.collectAsState()
    val activeSub by viewModel.activeSubscription.collectAsState()
    val isRefreshingSub by viewModel.isRefreshingSubscription.collectAsState()
    val isTestingPing by viewModel.isTestingActivePing.collectAsState()
    val durationSeconds by viewModel.connectionDurationSeconds.collectAsState()
    val allProfiles by viewModel.allProfiles.collectAsState()
    val subscriptionCount by viewModel.subscriptionCount.collectAsState()
    val routingMode by viewModel.routingMode.collectAsState()
    val isDemoMode by viewModel.isDemoMode.collectAsState()
    val demoScenario by viewModel.demoScenario.collectAsState()
    val demoConnectionPreset by viewModel.demoConnectionPreset.collectAsState()
    var showDemoDialog by remember { mutableStateOf(false) }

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

    val themeConfig = LocalThemeConfig.current
    val spacing = NebulaTheme.spacing
    var sheet by remember { mutableStateOf(false) }
    val paused = sheet || showDemoDialog
    DisposableEffect(paused) {
        pauseBackdrop.value = paused
        onDispose { pauseBackdrop.value = false }
    }
    val phase = Phase.of(connectionState)
    val quiet = LocalReduceMotion.current || !LocalAmbientAnimationsActive.current || paused
    val current = remember(selectedProfile, allProfiles) {
        selectedProfile?.let { active -> allProfiles.firstOrNull { it.id == active.id } ?: active }
    }
    val dock = current != null && themeConfig.isHomeModuleVisible("SERVER_CARD") &&
        themeConfig.homeModuleOrder.contains("SERVER_CARD")
    val shortScreen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 730
    if (sheet) ServerPicker(allProfiles, servers.subscriptions.collectAsState().value, current?.id, { sheet = false },
        { servers.selectProfile(it); sheet = false }, servers::toggleFavorite,
        { sheet = false; onNavigateToServers() })
    val rawOrder = themeConfig.homeModuleOrder.map { if (it == "QUICK_NODES") "QUICK_ACTIONS" else it }.distinct()
    val moduleOrder = if ("CONNECT_CONTROL" in rawOrder) rawOrder else listOf("CONNECT_CONTROL") + rawOrder
    val visible = moduleOrder.filter { it == "CONNECT_CONTROL" || themeConfig.isHomeModuleVisible(it) }
    val joinedChart = visible.zipWithNext().any { it.first == "TELEMETRY_HEADER" && it.second == "BANDWIDTH_CHART" }
    val visibleModules = visible.filterNot {
        (it == "SERVER_CARD" && dock) || (it == "BANDWIDTH_CHART" && (joinedChart || connectionState !is ConnectionState.Connected)) ||
            (allProfiles.isEmpty() && !connectionState.isConnected && it in listOf("SERVER_CARD", "TELEMETRY_HEADER")) ||
            (it == "SUBSCRIPTION_CARD" && allProfiles.isEmpty() && activeSub == null)
    }

    val renderModule: @Composable (String) -> Unit = { moduleKey ->
        val sizeTier = themeConfig.homeModuleSizes[moduleKey] ?: "NORMAL"
        when (moduleKey) {
            "CONNECT_CONTROL" -> HeroConnectionModule(
                connectionState = connectionState,
                selectedProfile = selectedProfile,
                hasServers = allProfiles.isNotEmpty() && current != null,
                quiet = quiet, seconds = durationSeconds, phase = phase,
                shortScreen = shortScreen,
                sizeTier = sizeTier,
                onConnectClick = {
                    if (connectionState is ConnectionState.Connected ||
                        connectionState is ConnectionState.Connecting ||
                        connectionState is ConnectionState.Reconnecting
                    ) {
                        viewModel.toggleConnection()
                    } else {
                        onRequestConnect()
                    }
                },
                onOpenDoctor = onNavigateToDoctor,
                onRetry = onRequestConnect,
                onAddServer = if (allProfiles.isEmpty()) onNavigateToServers else { { sheet = true } }
            )

            "TELEMETRY_HEADER" -> TelemetryModule(
                trafficStats = trafficStats,
                quiet = quiet,
                sizeTier = sizeTier, connectionState = connectionState,
                downloadHistory = downloadHistory, uploadHistory = uploadHistory,
                joinedChart = joinedChart, chartTier = themeConfig.homeModuleSizes["BANDWIDTH_CHART"]
            )

            "BANDWIDTH_CHART" -> BandwidthChartModule(
                connectionState = connectionState,
                trafficStats = trafficStats,
                downloadHistory = downloadHistory,
                uploadHistory = uploadHistory,
                sizeTier = sizeTier
            )

            "SERVER_CARD" -> ActiveServerCard(
                profile = selectedProfile,
                isTestingPing = isTestingPing,
                sizeTier = sizeTier,
                onClick = onNavigateToServers,
                onPing = { viewModel.pingActiveServer() }
            )

            "SUBSCRIPTION_CARD" -> SubscriptionModule(
                subscription = activeSub,
                isRefreshing = isRefreshingSub,
                onRefresh = { viewModel.refreshActiveSubscription() },
                onManage = onNavigateToServers
            )

            "QUICK_ACTIONS" -> QuickActionsModule(
                serverCount = allProfiles.size,
                subscriptionCount = subscriptionCount,
                routingMode = routingMode,
                sizeTier = sizeTier,
                onNavigateToServers = onNavigateToServers,
                onNavigateToRouting = onNavigateToRouting,
                onNavigateToEngine = onNavigateToSettings,
                onNavigateToSubscriptions = onNavigateToServers
            )

            "IP_INFO" -> TunnelInfoModule(
                profile = selectedProfile,
                routingMode = routingMode,
                connectionState = connectionState,
                durationSeconds = durationSeconds
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        val useTwoColumn = maxWidth >= 680.dp
        Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PolarisHeader(isDemoMode, { showDemoDialog = true }, onAppearance)
            Spacer(Modifier.height(8.dp))
            if (useTwoColumn) {
                val primaryKeys = setOf("CONNECT_CONTROL", "SERVER_CARD", "IP_INFO")
                val leftModules = visibleModules.filter { it in primaryKeys }
                val rightModules = visibleModules.filter { it !in primaryKeys }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        leftModules.forEach { renderModule(it) }
                    }
                    if (rightModules.isNotEmpty()) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            rightModules.forEach { renderModule(it) }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    visibleModules.forEach { renderModule(it) }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
        val dockedProfile = if (dock) current else null
        if (dockedProfile != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                val quick = themeConfig.isHomeModuleVisible("QUICK_ACTIONS")
                val selectors = themeConfig.homeModuleVisibility["SELECTORS"] ?: quick
                val folders = themeConfig.homeModuleVisibility["FOLDERS"] ?: quick
                if (selectors || folders) {
                    RuleLinks(rules.count { it.isEnabled }, onNavigateToRouting, { sheet = true }, selectors, folders)
                }
                val flag = remember(dockedProfile.name) { NebulaFormatters.getCountryFlag(dockedProfile.name) }
                ServerDock(dockedProfile.name.removePrefix(flag).trim().ifBlank { dockedProfile.name },
                    dockedProfile.protocol.name + if (dockedProfile.tls.realityPublicKey.isNotEmpty()) " · Reality" else if (dockedProfile.tls.enabled) " · TLS" else "",
                    flag, dockedProfile.lastPingMs, dockedProfile.isFavorite, isTestingPing,
                    stringResource(R.string.phone_ms), stringResource(R.string.home_change_server),
                    stringResource(R.string.home_ping_now),
                    stringResource(if (dockedProfile.isFavorite) R.string.phone_fav_remove else R.string.phone_fav_add),
                    open = { sheet = true }, measure = viewModel::pingActiveServer,
                    toggle = { servers.toggleFavorite(dockedProfile.id) }, quiet = quiet)
            }
        }
        }
    }
}

@Composable
private fun HeroConnectionModule(
    connectionState: ConnectionState,
    selectedProfile: ProxyProfile?,
    hasServers: Boolean,
    quiet: Boolean, seconds: Long, phase: Phase, shortScreen: Boolean,
    sizeTier: String,
    onConnectClick: () -> Unit,
    onOpenDoctor: () -> Unit,
    onRetry: () -> Unit,
    onAddServer: () -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    val connected = connectionState as? ConnectionState.Connected
    val isDegraded = connected?.isDegraded == true
    val isConnecting = connectionState is ConnectionState.Connecting || connectionState is ConnectionState.Reconnecting
    val errorMessage = connectionState.errorMessageOrNull()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val compact = shortScreen || sizeTier == "COMPACT"
        val status = when (phase) {
            Phase.Idle -> R.string.state_disconnected
            Phase.Online -> R.string.state_connected
            Phase.Retrying -> R.string.polaris_retrying
            Phase.Starting -> R.string.state_connecting
            Phase.Degraded -> R.string.state_connected_degraded
            Phase.Stopping -> R.string.state_disconnecting
            Phase.Failed -> R.string.state_error_short
        }
        val config = LocalThemeConfig.current
        TimerStatus(seconds, stringResource(status), phase, quiet, compact,
            config.homeModuleVisibility["TIMER"] != false, config.homeModuleVisibility["STATUS"] != false,
            config.connectedStatusHex?.let { app.nebula.vpn.ui.theme.parseColor(it, colors.connConnected) } ?: colors.connConnected)
        Spacer(Modifier.height(8.dp))

        val needsServer = !hasServers && connected == null && !isConnecting &&
            connectionState !is ConnectionState.Disconnecting
        val haptic = LocalHapticFeedback.current
        var lastPhase by remember { mutableStateOf(phase) }
        androidx.compose.runtime.LaunchedEffect(phase) {
            if (phase != lastPhase && config.hapticFeedbackEnabled && !quiet) {
                when (phase) {
                    Phase.Online -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    Phase.Idle, Phase.Failed, Phase.Degraded -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    else -> Unit
                }
            }
            lastPhase = phase
        }
        val action = when {
            connectionState is ConnectionState.Disconnecting -> R.string.state_disconnecting
            needsServer -> R.string.phone_add_server
            isConnecting -> R.string.common_cancel
            connected != null -> R.string.action_disconnect
            errorMessage != null -> R.string.home_error_retry
            else -> R.string.action_connect
        }
        val press = if (needsServer) onAddServer else if (errorMessage != null) onRetry else onConnectClick
        val button = buttonLibrary().active
        val actionIcon = when {
                needsServer -> Icons.Default.Add
                isConnecting -> Icons.Default.Close
                errorMessage != null -> Icons.Default.Refresh
                isDegraded -> Icons.Default.WarningAmber
                connected != null -> Icons.Default.VerifiedUser
                else -> Icons.Default.PowerSettingsNew
            }
        val onPress = {
            if (config.hapticFeedbackEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            press()
        }
        if (button.face != Face.THEME) {
            StudioControl(button, connectionState, stringResource(action), actionIcon, quiet, compact, onPress)
        } else if (config.connectControlStyle == ConnectControlStyle.CLASSIC_ORB &&
            config.direction == app.nebula.vpn.core.model.DesignDirection.AURORA_GLASS) {
            OrbitControl(connectionState, stringResource(action), actionIcon, onPress = onPress, quiet = quiet,
                compact = compact, scale = config.connectControlScale,
                intensity = config.connectControlGlowIntensity, animationSpeed = config.connectAnimationSpeed)
        } else {
            NebulaConnectControl(state = connectionState, onClick = press, actionLabel = stringResource(action))
        }
        if (phase == Phase.Idle && !needsServer && !shortScreen) {
            Text(stringResource(R.string.home_hero_ready), color = colors.textSecondary, style = typography.bodySmall)
        }
        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(spacing.sm))
            NebulaBanner(
                title = stringResource(R.string.home_hero_error),
                subtitle = errorMessage,
                tone = NebulaBannerTone.ERROR,
                actionText = stringResource(R.string.home_error_check_doctor),
                onActionClick = onOpenDoctor
            )
        } else if (needsServer) {
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(stringResource(R.string.home_empty_hero_title), style = typography.titleMedium,
                color = colors.textPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.home_empty_hero_desc), style = typography.bodyMedium,
                color = colors.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(0.92f))
        }
    }
}

@Composable
private fun TelemetryModule(
    trafficStats: TrafficStats, quiet: Boolean, sizeTier: String, connectionState: ConnectionState,
    downloadHistory: List<Long>, uploadHistory: List<Long>, joinedChart: Boolean, chartTier: String?
) {
    val connected = connectionState as? ConnectionState.Connected
    val height = when (chartTier) {
        "COMPACT" -> 52.dp
        "LARGE" -> 118.dp
        else -> 76.dp
    }
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(sizeTier == "LARGE") }
    Column(verticalArrangement = Arrangement.spacedBy(Polaris.unit)) {
        RateSummary(trafficStats, stringResource(R.string.phone_traffic), stringResource(R.string.phone_down),
            stringResource(R.string.phone_up), expanded) { expanded = !expanded }
        androidx.compose.animation.AnimatedVisibility(expanded,
            enter = if (quiet) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(),
            exit = if (quiet) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically()) {
            PhoneTraffic(
                trafficStats, 0L, stringResource(R.string.phone_traffic),
                stringResource(R.string.phone_down), stringResource(R.string.phone_up),
                stringResource(R.string.home_total_traffic), NebulaTheme.shapes.card,
                compact = sizeTier == "COMPACT", showTotals = connected != null || sizeTier == "LARGE",
                chart = if (joinedChart && connected != null) {
                    { PhoneChart(downloadHistory, uploadHistory, connected.isDegraded, Modifier.height(height)) }
                } else null
            )
        }
    }
}

@Composable
private fun BandwidthChartModule(
    connectionState: ConnectionState,
    trafficStats: TrafficStats,
    downloadHistory: List<Long>,
    uploadHistory: List<Long>,
    sizeTier: String
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val connected = connectionState as? ConnectionState.Connected
    val chartHeight = when (sizeTier) {
        "COMPACT" -> 88.dp
        "LARGE" -> 148.dp
        else -> 114.dp
    }

    AnimatedVisibility(visible = connected != null) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xxs, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_traffic_chart_title),
                    style = typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = spacing.sm)
                )
                Text(
                    text = NebulaFormatters.formatBytes(
                        trafficStats.totalDownloadBytes + trafficStats.totalUploadBytes
                    ),
                    style = typography.labelSmall.tnum().copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.height(spacing.xxs))
            PhoneChart(
                download = downloadHistory,
                upload = uploadHistory,
                degraded = connected?.isDegraded == true,
                modifier = Modifier.height(chartHeight)
            )
        }
    }
}

@Composable
private fun ActiveServerCard(
    profile: ProxyProfile?,
    isTestingPing: Boolean,
    sizeTier: String,
    onClick: () -> Unit,
    onPing: () -> Unit
) {
    val name = profile?.name ?: stringResource(R.string.home_no_server_selected)
    val flag = remember(name) { NebulaFormatters.getCountryFlag(name) }
    val clean = remember(name, flag) { name.removePrefix(flag).trimStart().ifBlank { name } }
    PhoneServer(clean, profile?.protocol?.name, flag, profile?.lastPingMs, isTestingPing,
        stringResource(R.string.home_change_server), stringResource(R.string.home_ping_now),
        stringResource(R.string.phone_ms), NebulaTheme.shapes.card, sizeTier == "COMPACT", onClick, onPing)
}

@Composable
private fun SubscriptionModule(
    subscription: SubscriptionEntity?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onManage: () -> Unit
) {
    val colors = NebulaTheme.colors
    if (subscription == null) {
        androidx.compose.material3.TextButton(onClick = onManage) {
            Text(stringResource(R.string.home_add_subscription), color = colors.primary)
        }
    } else {
        CompactPlan(subscription, isRefreshing, onRefresh, onManage)
    }
}

@Composable
private fun QuickActionsModule(
    serverCount: Int,
    subscriptionCount: Int,
    routingMode: AppRoutingMode,
    sizeTier: String,
    onNavigateToServers: () -> Unit,
    onNavigateToRouting: () -> Unit,
    onNavigateToEngine: () -> Unit,
    onNavigateToSubscriptions: () -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    val routingLabel = when (routingMode) {
        AppRoutingMode.GLOBAL -> stringResource(R.string.app_mode_global)
        AppRoutingMode.BYPASS_APPS -> stringResource(R.string.app_mode_bypass)
        AppRoutingMode.FORWARD_APPS -> stringResource(R.string.app_mode_forward)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_quick_actions),
            style = typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = spacing.xxs, vertical = 2.dp)
        )
        Spacer(modifier = Modifier.height(spacing.xs))

        val isCompact = sizeTier == "COMPACT"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            QuickActionTile(
                icon = Icons.Default.Dns,
                title = stringResource(R.string.home_action_select_server),
                subtitle = if (isCompact) null else stringResource(R.string.home_all_nodes, serverCount),
                onClick = onNavigateToServers,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.AutoMirrored.Filled.AltRoute,
                title = stringResource(R.string.home_action_routing),
                subtitle = if (isCompact) null else routingLabel,
                onClick = onNavigateToRouting,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            QuickActionTile(
                icon = Icons.Default.SettingsInputComponent,
                title = stringResource(R.string.home_action_engine),
                subtitle = if (isCompact) null else "sing-box",
                onClick = onNavigateToEngine,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Default.CloudQueue,
                title = stringResource(R.string.home_action_subscriptions),
                subtitle = if (isCompact) null else "$subscriptionCount",
                onClick = onNavigateToSubscriptions,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    NebulaColumnCard(
        onClick = onClick,
        contentPaddingHorizontal = spacing.sm,
        contentPaddingVertical = spacing.sm,
        modifier = modifier.defaultMinSize(minHeight = 56.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(shapes.chip)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(spacing.xs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TunnelInfoModule(
    profile: ProxyProfile?,
    routingMode: AppRoutingMode,
    connectionState: ConnectionState,
    durationSeconds: Long
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val routingLabel = when (routingMode) {
        AppRoutingMode.GLOBAL -> stringResource(R.string.app_mode_global)
        AppRoutingMode.BYPASS_APPS -> stringResource(R.string.app_mode_bypass)
        AppRoutingMode.FORWARD_APPS -> stringResource(R.string.app_mode_forward)
    }

    NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Icon(
                imageVector = Icons.Default.Public,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.home_ip_info_title),
                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        TunnelInfoRow(
            label = stringResource(R.string.home_ip_endpoint),
            value = profile?.let { "${it.server}:${it.port}" } ?: "--"
        )
        TunnelInfoRow(
            label = stringResource(R.string.home_ip_transport),
            value = profile?.protocol?.name ?: "--"
        )
        TunnelInfoRow(
            label = stringResource(R.string.home_ip_routing_mode),
            value = if (connectionState is ConnectionState.Connected) {
                "$routingLabel · ${NebulaFormatters.formatDuration(durationSeconds)}"
            } else {
                routingLabel
            }
        )
    }
}

@Composable
private fun TunnelInfoRow(label: String, value: String) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = typography.bodySmall,
            color = colors.textMuted
        )
        Text(
            text = value,
            style = typography.bodySmall.tnum().copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}
