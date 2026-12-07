package app.nebula.vpn.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nebula.vpn.R
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import app.nebula.vpn.ui.components.DemoModeControlDialog
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaConnectControl
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaStatusHeader
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.components.NebulaTrafficChart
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
    val rawOrder = themeConfig.homeModuleOrder.map { if (it == "QUICK_NODES") "QUICK_ACTIONS" else it }.distinct()
    val moduleOrder = if ("CONNECT_CONTROL" in rawOrder) rawOrder else listOf("CONNECT_CONTROL") + rawOrder
    val visibleModules = moduleOrder.filter { it == "CONNECT_CONTROL" || themeConfig.isHomeModuleVisible(it) }

    val renderModule: @Composable (String) -> Unit = { moduleKey ->
        val sizeTier = themeConfig.homeModuleSizes[moduleKey] ?: "NORMAL"
        when (moduleKey) {
            "CONNECT_CONTROL" -> HeroConnectionModule(
                connectionState = connectionState,
                selectedProfile = selectedProfile,
                hasServers = allProfiles.isNotEmpty(),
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
                onAddServer = onNavigateToServers
            )

            "TELEMETRY_HEADER" -> TelemetryModule(
                trafficStats = trafficStats,
                durationSeconds = durationSeconds,
                pingMs = selectedProfile?.lastPingMs,
                sizeTier = sizeTier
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HomeTopBrandHeader(
                connectionState = connectionState,
                isDemoMode = isDemoMode,
                onDemoBadgeClick = { showDemoDialog = true }
            )

            Spacer(modifier = Modifier.height(spacing.sm))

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

            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }
}

@Composable
private fun HomeTopBrandHeader(
    connectionState: ConnectionState,
    isDemoMode: Boolean,
    onDemoBadgeClick: () -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    val connected = connectionState as? ConnectionState.Connected
    val isDegraded = connected?.isDegraded == true
    val (statusText, statusIcon, statusBg, statusFg) = when (connectionState) {
        is ConnectionState.Connected -> if (isDegraded) {
            QuadStatus(
                stringResource(R.string.state_connected_degraded),
                Icons.Default.WarningAmber,
                colors.statusWarningContainer,
                colors.statusWarning
            )
        } else {
            QuadStatus(
                stringResource(R.string.state_connected),
                Icons.Default.Shield,
                colors.statusOkContainer,
                colors.statusOk
            )
        }

        is ConnectionState.Connecting, is ConnectionState.Reconnecting -> QuadStatus(
            stringResource(R.string.state_connecting),
            Icons.Default.Sync,
            colors.statusWarningContainer,
            colors.statusWarning
        )

        is ConnectionState.Error, is ConnectionState.Failed -> QuadStatus(
            stringResource(R.string.state_error_short),
            Icons.Default.ErrorOutline,
            colors.statusErrorContainer,
            colors.statusError
        )

        else -> QuadStatus(
            stringResource(R.string.state_disconnected),
            Icons.Default.Shield,
            colors.surfaceElevated,
            colors.textMuted
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = spacing.xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Text(
                text = "NEBULA",
                style = typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.4.sp
                ),
                color = colors.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            if (isDemoMode) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(onClick = onDemoBadgeClick),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.chip)
                            .background(colors.statusWarningContainer)
                            .border(1.dp, colors.statusWarning.copy(alpha = 0.5f), shapes.chip)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.demo_mode_badge),
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.statusWarning,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(shapes.chip)
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "CORE",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(shapes.chip)
                .background(statusBg)
                .border(1.dp, statusFg.copy(alpha = 0.35f), shapes.chip)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = spacing.xs, vertical = 6.dp)
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = statusFg,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = statusText,
                style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = statusFg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class QuadStatus(
    val text: String,
    val icon: ImageVector,
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color
)

@Composable
private fun HeroConnectionModule(
    connectionState: ConnectionState,
    selectedProfile: ProxyProfile?,
    hasServers: Boolean,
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
    val proto = selectedProfile?.protocol?.name ?: "SING-BOX"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (sizeTier != "COMPACT") {
            Spacer(modifier = Modifier.height(spacing.xs))
        }

        NebulaConnectControl(
            state = connectionState,
            onClick = onConnectClick
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        val subLabel = when {
            errorMessage != null -> stringResource(R.string.home_hero_error)
            connected != null && isDegraded -> stringResource(R.string.home_hero_degraded, proto)
            connected != null -> stringResource(R.string.home_hero_connected, proto)
            isConnecting -> stringResource(R.string.home_hero_connecting)
            else -> stringResource(R.string.home_hero_ready)
        }
        val subColor = when {
            errorMessage != null -> colors.statusError
            connected != null && isDegraded -> colors.statusWarning
            connected != null -> colors.primary
            isConnecting -> colors.statusWarning
            else -> colors.textMuted
        }
        Text(
            text = subLabel,
            style = typography.labelMedium.copy(
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = subColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(spacing.sm))
            NebulaBanner(
                title = stringResource(R.string.home_hero_error),
                subtitle = errorMessage,
                tone = NebulaBannerTone.ERROR,
                actionText = stringResource(R.string.home_error_check_doctor),
                onActionClick = onOpenDoctor
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            NebulaSecondaryButton(
                text = stringResource(R.string.home_error_retry),
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (!hasServers && connected == null && !isConnecting) {
            Spacer(modifier = Modifier.height(spacing.sm))
            NebulaColumnCard(
                accentHighlight = colors.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.home_empty_hero_title),
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_empty_hero_desc),
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                NebulaPrimaryButton(
                    text = stringResource(R.string.home_empty_add_action),
                    leadingIcon = Icons.Default.Add,
                    onClick = onAddServer,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TelemetryModule(
    trafficStats: TrafficStats,
    durationSeconds: Long,
    pingMs: Long?,
    sizeTier: String
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        NebulaStatusHeader(
            downloadBps = trafficStats.downloadSpeedBps,
            uploadBps = trafficStats.uploadSpeedBps,
            durationSeconds = durationSeconds,
            pingMs = pingMs
        )

        if (sizeTier == "LARGE" || trafficStats.totalDownloadBytes + trafficStats.totalUploadBytes > 0L) {
            NebulaColumnCard(
                contentPaddingHorizontal = spacing.md,
                contentPaddingVertical = spacing.xs,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_total_traffic),
                        style = typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        modifier = Modifier.padding(end = spacing.sm)
                    )
                    Text(
                        text = "↓ ${NebulaFormatters.formatBytes(trafficStats.totalDownloadBytes)} · ↑ ${NebulaFormatters.formatBytes(trafficStats.totalUploadBytes)}",
                        style = typography.labelSmall.tnum().copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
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
                    text = stringResource(R.string.home_traffic_chart_title).uppercase(),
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
            NebulaTrafficChart(
                downloadHistory = downloadHistory,
                uploadHistory = uploadHistory,
                isDegraded = connected?.isDegraded == true,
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
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val flag = NebulaFormatters.getCountryFlag(profile?.name ?: "")

    NebulaColumnCard(
        onClick = onClick,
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
                        .size(spacing.iconContainerSize)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(shapes.borderWidth, colors.borderSubtle, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = flag, style = typography.titleSmall)
                }

                Spacer(modifier = Modifier.width(spacing.sm))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_active_node).uppercase(),
                        style = typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = profile?.name ?: stringResource(R.string.home_no_server_selected),
                        style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (profile != null) {
                            Box(
                                modifier = Modifier
                                    .clip(shapes.chip)
                                    .background(colors.primaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = profile.protocol.name,
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }
                            if (sizeTier != "COMPACT") {
                                Text(
                                    text = "${profile.server}:${profile.port}",
                                    style = typography.bodySmall.tnum(),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.home_tap_to_change),
                                style = typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val ping = profile?.lastPingMs
                val pingColor = when {
                    ping == null -> colors.textMuted
                    ping < 0 -> colors.statusError
                    ping < 120 -> colors.statusOk
                    ping < 250 -> colors.statusWarning
                    else -> colors.statusError
                }
                if (ping != null) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.chip)
                            .background(pingColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (ping >= 0) "$ping ms" else "--",
                            style = typography.labelSmall.tnum().copy(fontWeight = FontWeight.Bold),
                            color = pingColor
                        )
                    }
                }
                if (profile != null) {
                    if (isTestingPing) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        NebulaIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.home_ping_now),
                            onClick = onPing,
                            tint = colors.primary
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = stringResource(R.string.home_change_server),
                    tint = colors.textMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SubscriptionModule(
    subscription: SubscriptionEntity?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onManage: () -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_section_subscription).uppercase(),
            style = typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = spacing.xxs, vertical = 2.dp)
        )
        Spacer(modifier = Modifier.height(spacing.xs))

        if (subscription == null) {
            NebulaColumnCard(
                onClick = onManage,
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
                                .size(spacing.iconContainerSize)
                                .clip(shapes.chip)
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Column {
                            Text(
                                text = stringResource(R.string.home_add_subscription),
                                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.home_add_subscription_desc),
                                style = typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else {
            val usedBytes = (subscription.uploadBytes ?: 0L) + (subscription.downloadBytes ?: 0L)
            val totalBytes = subscription.totalBytes ?: 0L
            val expireMs = (subscription.expireEpochSeconds ?: 0L) * 1000L
            val nowMs = System.currentTimeMillis()
            val isExpired = expireMs in 1L until nowMs
            val daysLeft = if (expireMs > 0L) {
                ((expireMs - nowMs) / (1000L * 60L * 60L * 24L)).toInt().coerceAtLeast(0)
            } else -1
            val progress = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

            NebulaColumnCard(
                onClick = onManage,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = subscription.title.ifBlank { stringResource(R.string.home_section_subscription) },
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val statusColor = if (isExpired) colors.statusError else colors.statusOk
                        val expiryText = when {
                            isExpired -> stringResource(R.string.home_subscription_expired)
                            daysLeft >= 0 -> "${stringResource(R.string.home_subscription_active)} · ${stringResource(R.string.servers_days_remaining, daysLeft)}"
                            else -> "${stringResource(R.string.home_subscription_active)} · ${stringResource(R.string.servers_permanent)}"
                        }
                        Text(
                            text = expiryText,
                            style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor
                        )
                    }

                    if (isRefreshing) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        NebulaIconButton(
                            icon = Icons.Default.Sync,
                            contentDescription = stringResource(R.string.home_action_subscriptions),
                            onClick = onRefresh,
                            tint = colors.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (totalBytes > 0L) {
                            "${NebulaFormatters.formatBytes(usedBytes)} / ${NebulaFormatters.formatBytes(totalBytes)}"
                        } else {
                            "${NebulaFormatters.formatBytes(usedBytes)} / ${stringResource(R.string.servers_unlimited)}"
                        },
                        style = typography.bodySmall.tnum(),
                        color = colors.textSecondary
                    )
                    if (expireMs > 0L) {
                        Text(
                            text = NebulaFormatters.formatShortDate(expireMs),
                            style = typography.bodySmall.tnum(),
                            color = colors.textMuted
                        )
                    }
                }

                if (totalBytes > 0L) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (progress > 0.88f) colors.statusWarning else colors.primary,
                        trackColor = colors.surfaceElevated,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(shapes.chip)
                    )
                }
            }
        }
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
            text = stringResource(R.string.home_quick_actions).uppercase(),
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
