package app.nebula.vpn.ui.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nebula.vpn.R
import app.nebula.vpn.core.clash.ActiveConnection
import app.nebula.vpn.core.diagnostics.AppTrafficSummary
import app.nebula.vpn.core.model.PowerProfile
import app.nebula.vpn.ui.components.NebulaDangerButton
import app.nebula.vpn.ui.components.NebulaEmptyState
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaSegmentedTabs
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.components.NebulaSwitch
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.launch

private enum class LogSeverityFilter { ALL, INFO, WARN, ERROR, DEBUG }

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.startReportTicker()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> viewModel.startReportTicker()
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> viewModel.stopReportTicker()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopReportTicker()
        }
    }

    val logs by viewModel.logs.collectAsState()
    val batteryReport by viewModel.batteryReport.collectAsState()
    val isTrafficRecording by viewModel.isTrafficRecording.collectAsState()
    val trafficRemainingSeconds by viewModel.trafficRemainingSeconds.collectAsState()
    val appTrafficSummaries by viewModel.appTrafficSummaries.collectAsState()
    val isBatchPinging by viewModel.isBatchPinging.collectAsState()
    val activeConnections by viewModel.activeConnections.collectAsState()
    val isVpnConnected by viewModel.isVpnConnected.collectAsState()

    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var logSearch by remember { mutableStateOf("") }
    var connectionSearch by remember { mutableStateOf("") }
    var severityFilter by remember { mutableStateOf(LogSeverityFilter.ALL) }

    val filteredConnections = remember(activeConnections, connectionSearch) {
        if (connectionSearch.isBlank()) activeConnections
        else {
            val q = connectionSearch.trim()
            activeConnections.filter { conn ->
                conn.metadata.displayTarget.contains(q, ignoreCase = true) ||
                    conn.rule.contains(q, ignoreCase = true) ||
                    conn.chains.any { it.contains(q, ignoreCase = true) }
            }
        }
    }

    val filteredLogs = remember(logs, logSearch, severityFilter) {
        logs.filter { line ->
            val matchesQuery = logSearch.isBlank() || line.contains(logSearch.trim(), ignoreCase = true)
            val matchesSeverity = when (severityFilter) {
                LogSeverityFilter.ALL -> true
                LogSeverityFilter.INFO -> line.contains("INFO", ignoreCase = true)
                LogSeverityFilter.WARN -> line.contains("WARN", ignoreCase = true)
                LogSeverityFilter.ERROR -> line.contains("ERROR", ignoreCase = true) ||
                    line.contains("FATAL", ignoreCase = true)
                LogSeverityFilter.DEBUG -> line.contains("DEBUG", ignoreCase = true)
            }
            matchesQuery && matchesSeverity
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data -> NebulaSnackbar(data) }
        },
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(paddingValues)
                .padding(horizontal = spacing.md)
        ) {
            val isTwoPane = maxWidth >= 700.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xs, bottom = spacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.nav_tools),
                        style = typography.displayMedium.copy(fontWeight = FontWeight.Black),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    NebulaPrimaryButton(
                        text = stringResource(R.string.auto_select_fastest),
                        leadingIcon = Icons.Default.Speed,
                        isLoading = isBatchPinging,
                        onClick = { viewModel.batchPingAll() }
                    )
                }

                if (isTwoPane) {
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        ToolsPowerPane(
                            batteryReport = batteryReport,
                            isTrafficRecording = isTrafficRecording,
                            trafficRemainingSeconds = trafficRemainingSeconds,
                            appTrafficSummaries = appTrafficSummaries,
                            onRefreshBattery = { viewModel.refreshBatteryReport() },
                            onSelectPowerProfile = { viewModel.setPowerProfile(it) },
                            onToggleNotificationSpeed = { viewModel.setShowSpeedInNotification(it) },
                            onToggleTrafficCapture = {
                                if (isTrafficRecording) viewModel.stopTrafficCapture()
                                else viewModel.startTrafficCapture(60)
                            },
                            onCopyTrafficReport = {
                                copyText(context, "Nebula Traffic Report", viewModel.exportTrafficCaptureReport())
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.tools_traffic_by_app_copied)
                                    )
                                }
                            },
                            modifier = Modifier.weight(0.48f).fillMaxHeight()
                        )
                        LogsConsolePane(
                            logs = filteredLogs,
                            totalLogCount = logs.size,
                            searchQuery = logSearch,
                            onSearchChange = { logSearch = it },
                            severityFilter = severityFilter,
                            onSeverityChange = { severityFilter = it },
                            onCopyLogs = {
                                copyText(context, "Nebula Logs", filteredLogs.joinToString("\n"))
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.tools_logs_copied))
                                }
                            },
                            onClearLogs = { viewModel.clearLogs() },
                            modifier = Modifier.weight(0.52f).fillMaxHeight()
                        )
                    }
                } else {
                    NebulaSegmentedTabs(
                        tabs = listOf(
                            stringResource(R.string.tools_tab_diagnostics),
                            stringResource(R.string.tools_tab_connections),
                            stringResource(R.string.tools_tab_logs)
                        ),
                        selectedIndex = selectedTab,
                        onTabSelected = { selectedTab = it },
                        badgeCounts = listOf(null, activeConnections.size.takeIf { it > 0 }, logs.size)
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            0 -> ToolsPowerPane(
                                batteryReport = batteryReport,
                                isTrafficRecording = isTrafficRecording,
                                trafficRemainingSeconds = trafficRemainingSeconds,
                                appTrafficSummaries = appTrafficSummaries,
                                onRefreshBattery = { viewModel.refreshBatteryReport() },
                                onSelectPowerProfile = { viewModel.setPowerProfile(it) },
                                onToggleNotificationSpeed = { viewModel.setShowSpeedInNotification(it) },
                                onToggleTrafficCapture = {
                                    if (isTrafficRecording) viewModel.stopTrafficCapture()
                                    else viewModel.startTrafficCapture(60)
                                },
                                onCopyTrafficReport = {
                                    copyText(context, "Nebula Traffic Report", viewModel.exportTrafficCaptureReport())
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.tools_traffic_by_app_copied)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            1 -> ConnectionsInspectorPane(
                                connections = filteredConnections,
                                isVpnConnected = isVpnConnected,
                                searchQuery = connectionSearch,
                                onSearchChange = { connectionSearch = it },
                                onRefresh = { viewModel.refreshConnections() },
                                onCloseConnection = { viewModel.closeConnection(it) },
                                onCloseAll = {
                                    viewModel.closeAllConnections()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.tools_connections_closed_all))
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> LogsConsolePane(
                                logs = filteredLogs,
                                totalLogCount = logs.size,
                                searchQuery = logSearch,
                                onSearchChange = { logSearch = it },
                                severityFilter = severityFilter,
                                onSeverityChange = { severityFilter = it },
                                onCopyLogs = {
                                    copyText(context, "Nebula Logs", filteredLogs.joinToString("\n"))
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.tools_logs_copied))
                                    }
                                },
                                onClearLogs = { viewModel.clearLogs() },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolsPowerPane(
    batteryReport: BatteryReport,
    isTrafficRecording: Boolean,
    trafficRemainingSeconds: Int,
    appTrafficSummaries: List<AppTrafficSummary>,
    onRefreshBattery: () -> Unit,
    onSelectPowerProfile: (PowerProfile) -> Unit,
    onToggleNotificationSpeed: (Boolean) -> Unit,
    onToggleTrafficCapture: () -> Unit,
    onCopyTrafficReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = modifier
    ) {
        // Battery & CPU Telemetry Card
        item(key = "battery_cpu_card") {
            NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text(
                            text = stringResource(R.string.tools_battery_report_title),
                            style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                    NebulaIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.tools_battery_report_title),
                        onClick = onRefreshBattery
                    )
                }

                Spacer(modifier = Modifier.height(spacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    TelemetryStatColumn(
                        label = stringResource(R.string.tools_metric_cpu),
                        value = batteryReport.formattedCpuTime,
                        valueColor = colors.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatColumn(
                        label = stringResource(R.string.tools_metric_uptime),
                        value = batteryReport.formattedUptime,
                        valueColor = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatColumn(
                        label = stringResource(R.string.tools_metric_threads),
                        value = "${batteryReport.liveThreadCount}",
                        valueColor = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(spacing.md))

                Text(
                    text = stringResource(R.string.tools_power_profile_label).uppercase(),
                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    PowerProfile.entries.forEach { profile ->
                        NebulaFilterChip(
                            text = profile.displayName,
                            isSelected = batteryReport.powerProfile == profile,
                            onClick = { onSelectPowerProfile(profile) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = batteryReport.powerProfile.description,
                    style = typography.bodySmall,
                    color = colors.textMuted
                )

                Spacer(modifier = Modifier.height(spacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tools_speed_notif_title),
                            style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.tools_speed_notif_desc),
                            style = typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    NebulaSwitch(
                        checked = batteryReport.showSpeedInNotification,
                        onCheckedChange = onToggleNotificationSpeed
                    )
                }
            }
        }

        // Traffic by App Diagnostics Card
        item(key = "traffic_by_app_card") {
            NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.tools_traffic_by_app_title),
                    style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.tools_traffic_by_app_desc),
                    style = typography.bodySmall,
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(spacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    if (isTrafficRecording) {
                        NebulaDangerButton(
                            text = stringResource(R.string.tools_traffic_by_app_stop, trafficRemainingSeconds),
                            onClick = onToggleTrafficCapture,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        NebulaPrimaryButton(
                            text = stringResource(R.string.tools_traffic_by_app_record),
                            onClick = onToggleTrafficCapture,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (appTrafficSummaries.isNotEmpty()) {
                        NebulaSecondaryButton(
                            text = stringResource(R.string.tools_traffic_by_app_copy),
                            leadingIcon = Icons.Default.ContentCopy,
                            onClick = onCopyTrafficReport,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (appTrafficSummaries.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Text(
                        text = stringResource(R.string.tools_traffic_by_app_captured, appTrafficSummaries.size),
                        style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        appTrafficSummaries.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shapes.sm)
                                    .background(colors.background)
                                    .border(1.dp, colors.borderSubtle, shapes.sm)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.appLabel} (UID ${item.uid})",
                                        style = typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.protocols.joinToString()} · ${item.destinationCategory} · ${item.outboundUsed}",
                                        style = typography.labelSmall,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${item.result} (${item.packetCount})",
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (item.result.contains("refused", ignoreCase = true)) {
                                        colors.statusError
                                    } else {
                                        colors.statusOk
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogsConsolePane(
    logs: List<String>,
    totalLogCount: Int,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    severityFilter: LogSeverityFilter,
    onSeverityChange: (LogSeverityFilter) -> Unit,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.tools_logs_search_hint), color = colors.textMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        NebulaIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_cancel),
                            onClick = { onSearchChange("") }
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
                modifier = Modifier.weight(1f)
            )
            NebulaIconButton(
                icon = Icons.Default.ContentCopy,
                contentDescription = stringResource(R.string.tools_logs_copy),
                tint = colors.primary,
                enabled = logs.isNotEmpty(),
                onClick = onCopyLogs
            )
            NebulaIconButton(
                icon = Icons.Default.DeleteSweep,
                contentDescription = stringResource(R.string.tools_logs_clear),
                tint = colors.statusError,
                enabled = totalLogCount > 0,
                onClick = onClearLogs
            )
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            LogSeverityFilter.entries.forEach { sev ->
                val label = if (sev == LogSeverityFilter.ALL) {
                    stringResource(R.string.tools_logs_severity_all)
                } else {
                    sev.name
                }
                NebulaFilterChip(
                    text = label,
                    isSelected = severityFilter == sev,
                    onClick = { onSeverityChange(sev) }
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        NebulaColumnCard(
            contentPaddingHorizontal = spacing.sm,
            contentPaddingVertical = spacing.sm,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (logs.isEmpty()) {
                NebulaEmptyState(
                    title = stringResource(R.string.logs_title),
                    description = stringResource(R.string.tools_logs_empty),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(logs, key = { idx, line -> "${idx}_${line.hashCode()}" }) { _, line ->
                        LogLineRow(line = line)
                    }
                }
            }
        }
    }
}

@Composable
private fun LogLineRow(line: String) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography

    val lineColor = when {
        line.contains("ERROR", ignoreCase = true) || line.contains("FATAL", ignoreCase = true) -> colors.statusError
        line.contains("WARN", ignoreCase = true) -> colors.statusWarning
        line.contains("INFO", ignoreCase = true) -> colors.primary
        else -> colors.textSecondary
    }

    Text(
        text = line,
        style = typography.logMonospace,
        color = lineColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    )
}

@Composable
private fun TelemetryStatColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    Column(modifier = modifier) {
        Text(
            text = label,
            style = typography.labelSmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = typography.telemetryValue,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cb.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
private fun ConnectionsInspectorPane(
    connections: List<ActiveConnection>,
    isVpnConnected: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onCloseConnection: (String) -> Unit,
    onCloseAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.tools_connections_search),
                        style = typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                },
                shape = shapes.button,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            NebulaIconButton(
                icon = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.tools_tab_connections),
                onClick = onRefresh
            )
            if (connections.isNotEmpty()) {
                NebulaIconButton(
                    icon = Icons.Default.DeleteSweep,
                    contentDescription = stringResource(R.string.tools_connections_close_all),
                    onClick = onCloseAll
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sm))

        if (!isVpnConnected) {
            NebulaEmptyState(
                title = stringResource(R.string.tools_tab_connections),
                description = stringResource(R.string.tools_connections_disconnected),
                modifier = Modifier.fillMaxSize()
            )
        } else if (connections.isEmpty()) {
            NebulaEmptyState(
                title = stringResource(R.string.tools_connections_empty),
                description = stringResource(R.string.tools_connections_search),
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(connections, key = { _, item -> item.id }) { _, conn ->
                    NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conn.metadata.displayTarget.ifBlank { conn.id.take(12) },
                                    style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = buildString {
                                        append(conn.metadata.network.uppercase().ifBlank { "TCP" })
                                        if (conn.chains.isNotEmpty()) {
                                            append(" · ")
                                            append(conn.chains.joinToString(" → "))
                                        }
                                        if (conn.rule.isNotBlank()) {
                                            append(" · ")
                                            append(conn.rule)
                                        }
                                    },
                                    style = typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "↓ ${NebulaFormatters.formatBytes(conn.download)}   ↑ ${NebulaFormatters.formatBytes(conn.upload)}",
                                    style = typography.labelSmall,
                                    color = colors.primary
                                )
                            }
                            NebulaIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = stringResource(R.string.tools_connections_close_all),
                                onClick = { onCloseConnection(conn.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
