package app.nebula.vpn.ui.routing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.nebula.vpn.R
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaContentDialog
import app.nebula.vpn.ui.components.NebulaEmptyState
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaModalSheet
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaSegmentedTabs
import app.nebula.vpn.ui.components.NebulaServerRowSkeleton
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.components.NebulaSwitch
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RoutingScreen(
    viewModel: RoutingViewModel,
    modifier: Modifier = Modifier
) {
    val routingMode by viewModel.routingMode.collectAsState()
    val customRules by viewModel.customRules.collectAsState()
    val filteredRules by viewModel.filteredRules.collectAsState()
    val filteredApps by viewModel.filteredApps.collectAsState()
    val isLoadingApps by viewModel.isLoadingApps.collectAsState()
    val searchQuery by viewModel.searchFilter.collectAsState()
    val ruleFilter by viewModel.ruleFilter.collectAsState()
    val appFilter by viewModel.appFilter.collectAsState()
    val selectedRuleIds by viewModel.selectedRuleIds.collectAsState()
    val shadowedRuleIds by viewModel.shadowedRuleIds.collectAsState()
    val traceResult by viewModel.domainTraceResult.collectAsState()
    val selectedPackageCount by viewModel.selectedPackageCount.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var editingRule by remember { mutableStateOf<RoutingRule?>(null) }
    var showAddRuleSheet by remember { mutableStateOf(false) }
    var showMassImportDialog by remember { mutableStateOf(false) }

    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    val modeLabel = when (routingMode) {
        AppRoutingMode.GLOBAL -> stringResource(R.string.app_mode_global)
        AppRoutingMode.BYPASS_APPS -> stringResource(R.string.app_mode_bypass)
        AppRoutingMode.FORWARD_APPS -> stringResource(R.string.app_mode_forward)
    }

    if (showAddRuleSheet || editingRule != null) {
        RuleEditorSheet(
            existingRule = editingRule,
            onDismiss = {
                showAddRuleSheet = false
                editingRule = null
            },
            onSaveSingle = { type, value, action ->
                val current = editingRule
                if (current != null) {
                    viewModel.updateRule(current.copy(type = type, value = value, action = action))
                } else {
                    viewModel.addRule(type, value, action)
                }
                showAddRuleSheet = false
                editingRule = null
            },
            onSmartImport = { rawText, action ->
                val count = viewModel.importSmartRules(rawText, action)
                showAddRuleSheet = false
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.servers_batch_added_toast, count))
                }
            }
        )
    }

    if (showMassImportDialog) {
        MassPackageImportDialog(
            onDismiss = { showMassImportDialog = false },
            onImport = { rawText, replaceExisting ->
                showMassImportDialog = false
                scope.launch {
                    val res = viewModel.applyMassPackageList(rawText, replaceExisting)
                    val msg = when {
                        res.importedCount == 0 -> context.getString(R.string.app_import_empty_toast)
                        res.switchedToBypass -> context.getString(R.string.app_import_result_switched_toast, res.importedCount)
                        else -> context.getString(R.string.app_import_result_toast, res.importedCount, res.totalSelectedCount)
                    }
                    snackbarHostState.showSnackbar(msg)
                }
            }
        )
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data -> NebulaSnackbar(data) }
        },
        floatingActionButton = {
            if (selectedTabIndex == 0) {
                FloatingActionButton(
                    onClick = {
                        editingRule = null
                        showAddRuleSheet = true
                    },
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    shape = shapes.button
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_rule))
                }
            }
        },
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(paddingValues)
        ) {
            val isTwoPane = maxWidth >= 700.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.md)
            ) {
                // Header
                Column(modifier = Modifier.padding(top = spacing.xs, bottom = spacing.xs)) {
                    Text(
                        text = stringResource(R.string.routing_title),
                        style = typography.displayMedium.copy(fontWeight = FontWeight.Black),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.routing_summary_bar, customRules.count { it.isEnabled }, modeLabel),
                        style = typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                if (isTwoPane) {
                    // Two-pane tablet layout: Rules/Apps left, Presets + Route Trace Simulator right
                    NebulaSegmentedTabs(
                        tabs = listOf(
                            stringResource(R.string.routing_tab_rules),
                            stringResource(R.string.routing_tab_apps)
                        ),
                        selectedIndex = selectedTabIndex.coerceAtMost(1),
                        onTabSelected = { selectedTabIndex = it },
                        badgeCounts = listOf(customRules.size, filteredApps.size)
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))

                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        Box(modifier = Modifier.weight(0.56f).fillMaxHeight()) {
                            if (selectedTabIndex == 1) {
                                AppsTabContent(
                                    routingMode = routingMode,
                                    onSetMode = { viewModel.setRoutingMode(it) },
                                    apps = filteredApps,
                                    selectedCount = selectedPackageCount,
                                    isLoadingApps = isLoadingApps,
                                    searchQuery = searchQuery,
                                    onSearchChange = { viewModel.onSearchFilterChanged(it) },
                                    selectedFilter = appFilter,
                                    onFilterChange = { viewModel.setAppFilter(it) },
                                    onToggleApp = { viewModel.toggleAppSelection(it) },
                                    onSelectAll = { viewModel.selectAllApps() },
                                    onClearAll = { viewModel.clearAllApps() },
                                    onInvert = { viewModel.invertAppsSelection() },
                                    onOpenMassImport = { showMassImportDialog = true },
                                    onExportList = {
                                        scope.launch {
                                            val text = viewModel.getExportedPackagesText()
                                            val count = if (text.isBlank()) 0 else text.lines().size
                                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cb.setPrimaryClip(ClipData.newPlainText("Nebula Packages", text))
                                            snackbarHostState.showSnackbar(context.getString(R.string.app_export_copied, count))
                                        }
                                    },
                                    onLoadIcon = { viewModel.loadAppIconLazy(it) }
                                )
                            } else {
                                RulesTabContent(
                                    rules = filteredRules,
                                    searchQuery = searchQuery,
                                    onSearchChange = { viewModel.onSearchFilterChanged(it) },
                                    selectedFilter = ruleFilter,
                                    onFilterChange = { viewModel.setRuleFilter(it) },
                                    selectedRuleIds = selectedRuleIds,
                                    shadowedRuleIds = shadowedRuleIds,
                                    onToggleRule = { viewModel.toggleRule(it) },
                                    onEditRule = { editingRule = it },
                                    onAddClick = { showAddRuleSheet = true },
                                    onDeleteRule = { rule ->
                                        viewModel.deleteRuleWithUndo(rule)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = rule.value,
                                                actionLabel = context.getString(R.string.undo),
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                viewModel.undoLastDelete()
                                            }
                                        }
                                    },
                                    onToggleSelect = { viewModel.toggleRuleSelection(it) },
                                    onClearSelection = { viewModel.clearRuleSelection() },
                                    onBulkDelete = { viewModel.bulkDeleteSelected() },
                                    onBulkChangeAction = { viewModel.bulkChangeActionSelected(it) },
                                    onMoveUp = { idx -> if (idx > 0) viewModel.reorderRules(idx, idx - 1) },
                                    onMoveDown = { idx -> if (idx < filteredRules.lastIndex) viewModel.reorderRules(idx, idx + 1) }
                                )
                            }
                        }

                        // Right Pane: Presets & Route Trace Simulator side-by-side
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(spacing.md),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            modifier = Modifier.weight(0.44f).fillMaxHeight()
                        ) {
                            item(key = "pane_presets") {
                                PresetsTabContent(
                                    onApplyRuDirect = { viewModel.applyRuDirectPreset() },
                                    onApplySocialsProxy = { viewModel.applySocialsProxyPreset() },
                                    onApplyAdBlock = { viewModel.applyAdBlockPreset() },
                                    onAddRuleSet = { tag, action -> viewModel.addRule(RuleType.RULE_SET, tag, action) }
                                )
                            }
                            item(key = "pane_trace") {
                                TestTabContent(
                                    traceResult = traceResult,
                                    onTrace = { viewModel.traceRoute(it) }
                                )
                            }
                        }
                    }
                } else {
                    // Phone 4-tab layout
                    NebulaSegmentedTabs(
                        tabs = listOf(
                            stringResource(R.string.routing_tab_rules),
                            stringResource(R.string.routing_tab_apps),
                            stringResource(R.string.routing_tab_presets),
                            stringResource(R.string.routing_tab_test)
                        ),
                        selectedIndex = selectedTabIndex,
                        onTabSelected = { selectedTabIndex = it },
                        badgeCounts = listOf(customRules.size, filteredApps.size, null, null)
                    )
                    Spacer(modifier = Modifier.height(spacing.sm))

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTabIndex) {
                            0 -> RulesTabContent(
                                rules = filteredRules,
                                searchQuery = searchQuery,
                                onSearchChange = { viewModel.onSearchFilterChanged(it) },
                                selectedFilter = ruleFilter,
                                onFilterChange = { viewModel.setRuleFilter(it) },
                                selectedRuleIds = selectedRuleIds,
                                shadowedRuleIds = shadowedRuleIds,
                                onToggleRule = { viewModel.toggleRule(it) },
                                onEditRule = { editingRule = it },
                                onAddClick = { showAddRuleSheet = true },
                                onDeleteRule = { rule ->
                                    viewModel.deleteRuleWithUndo(rule)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = rule.value,
                                            actionLabel = context.getString(R.string.undo),
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.undoLastDelete()
                                        }
                                    }
                                },
                                onToggleSelect = { viewModel.toggleRuleSelection(it) },
                                onClearSelection = { viewModel.clearRuleSelection() },
                                onBulkDelete = { viewModel.bulkDeleteSelected() },
                                onBulkChangeAction = { viewModel.bulkChangeActionSelected(it) },
                                onMoveUp = { idx -> if (idx > 0) viewModel.reorderRules(idx, idx - 1) },
                                onMoveDown = { idx -> if (idx < filteredRules.lastIndex) viewModel.reorderRules(idx, idx + 1) }
                            )
                            1 -> AppsTabContent(
                                routingMode = routingMode,
                                onSetMode = { viewModel.setRoutingMode(it) },
                                apps = filteredApps,
                                selectedCount = selectedPackageCount,
                                isLoadingApps = isLoadingApps,
                                searchQuery = searchQuery,
                                onSearchChange = { viewModel.onSearchFilterChanged(it) },
                                selectedFilter = appFilter,
                                onFilterChange = { viewModel.setAppFilter(it) },
                                onToggleApp = { viewModel.toggleAppSelection(it) },
                                onSelectAll = { viewModel.selectAllApps() },
                                onClearAll = { viewModel.clearAllApps() },
                                onInvert = { viewModel.invertAppsSelection() },
                                onOpenMassImport = { showMassImportDialog = true },
                                onExportList = {
                                    scope.launch {
                                        val text = viewModel.getExportedPackagesText()
                                        val count = if (text.isBlank()) 0 else text.lines().size
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Nebula Packages", text))
                                        snackbarHostState.showSnackbar(context.getString(R.string.app_export_copied, count))
                                    }
                                },
                                onLoadIcon = { viewModel.loadAppIconLazy(it) }
                            )
                            2 -> LazyColumn(
                                contentPadding = PaddingValues(bottom = 24.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item(key = "presets_phone") {
                                    PresetsTabContent(
                                        onApplyRuDirect = { viewModel.applyRuDirectPreset() },
                                        onApplySocialsProxy = { viewModel.applySocialsProxyPreset() },
                                        onApplyAdBlock = { viewModel.applyAdBlockPreset() },
                                        onAddRuleSet = { tag, action -> viewModel.addRule(RuleType.RULE_SET, tag, action) }
                                    )
                                }
                            }
                            else -> LazyColumn(
                                contentPadding = PaddingValues(bottom = 24.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item(key = "trace_phone") {
                                    TestTabContent(
                                        traceResult = traceResult,
                                        onTrace = { viewModel.traceRoute(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RulesTabContent(
    rules: List<RoutingRule>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedFilter: RuleFilterType,
    onFilterChange: (RuleFilterType) -> Unit,
    selectedRuleIds: Set<String>,
    shadowedRuleIds: Set<String>,
    onToggleRule: (String) -> Unit,
    onEditRule: (RoutingRule) -> Unit,
    onAddClick: () -> Unit,
    onDeleteRule: (RoutingRule) -> Unit,
    onToggleSelect: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBulkDelete: () -> Unit,
    onBulkChangeAction: (RuleAction) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val motion = NebulaTheme.motion

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.routing_rules_search_hint),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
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
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(RuleFilterType.entries, key = { "rf_${it.name}" }) { filter ->
                NebulaFilterChip(
                    text = filter.name,
                    isSelected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) }
                )
            }
        }

        AnimatedVisibility(visible = selectedRuleIds.isNotEmpty()) {
            NebulaColumnCard(
                accentHighlight = colors.primary,
                contentPaddingHorizontal = spacing.sm,
                contentPaddingVertical = spacing.xs,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.servers_multi_selected, selectedRuleIds.size),
                        style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Row {
                        NebulaIconButton(
                            icon = Icons.Default.Bolt,
                            contentDescription = "Proxy",
                            tint = colors.primary,
                            onClick = { onBulkChangeAction(RuleAction.PROXY) }
                        )
                        NebulaIconButton(
                            icon = Icons.AutoMirrored.Filled.AltRoute,
                            contentDescription = "Direct",
                            tint = colors.statusOk,
                            onClick = { onBulkChangeAction(RuleAction.DIRECT) }
                        )
                        NebulaIconButton(
                            icon = Icons.Default.Block,
                            contentDescription = "Block",
                            tint = colors.statusError,
                            onClick = { onBulkChangeAction(RuleAction.BLOCK) }
                        )
                        NebulaIconButton(
                            icon = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_selected),
                            tint = colors.statusError,
                            onClick = onBulkDelete
                        )
                        NebulaIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_cancel),
                            onClick = onClearSelection
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        if (rules.isEmpty()) {
            NebulaEmptyState(
                title = stringResource(R.string.routing_empty_rules_title),
                description = stringResource(R.string.routing_empty_rules_desc),
                buttonText = stringResource(R.string.add_rule),
                onButtonClick = onAddClick,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                contentPadding = PaddingValues(bottom = 84.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(rules, key = { _, item -> item.id }) { index, rule ->
                    RuleRowCard(
                        rule = rule,
                        index = index,
                        totalCount = rules.size,
                        isSelected = rule.id in selectedRuleIds,
                        isShadowed = rule.id in shadowedRuleIds,
                        onToggleEnabled = { onToggleRule(rule.id) },
                        onEdit = { onEditRule(rule) },
                        onDelete = { onDeleteRule(rule) },
                        onToggleSelect = { onToggleSelect(rule.id) },
                        onMoveUp = { onMoveUp(index) },
                        onMoveDown = { onMoveDown(index) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = motion.itemFadeSpec(),
                            placementSpec = motion.itemPlacementSpec(),
                            fadeOutSpec = motion.itemFadeSpec()
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleRowCard(
    rule: RoutingRule,
    index: Int,
    totalCount: Int,
    isSelected: Boolean,
    isShadowed: Boolean,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    val actionColor = when (rule.action) {
        RuleAction.PROXY -> colors.primary
        RuleAction.DIRECT -> colors.statusOk
        RuleAction.BLOCK -> colors.statusError
    }

    NebulaColumnCard(
        selected = isSelected,
        onClick = onToggleSelect,
        contentPaddingHorizontal = spacing.sm,
        contentPaddingVertical = spacing.sm,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#${index + 1}",
                style = typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted,
                modifier = Modifier.width(28.dp)
            )

            Box(
                modifier = Modifier
                    .clip(shapes.chip)
                    .background(actionColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = rule.action.name,
                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = actionColor
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.value,
                    style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (rule.isEnabled) colors.textPrimary else colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = rule.type.name,
                    style = typography.labelSmall,
                    color = colors.textMuted
                )
            }

            NebulaSwitch(
                checked = rule.isEnabled,
                onCheckedChange = { onToggleEnabled() }
            )
        }

        if (isShadowed) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.xs)
                    .background(colors.statusWarningContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = colors.statusWarning,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.rule_shadowed_warning),
                    style = typography.labelSmall,
                    color = colors.statusWarning
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            NebulaIconButton(
                icon = Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(R.string.routing_move_up),
                enabled = index > 0,
                onClick = onMoveUp
            )
            NebulaIconButton(
                icon = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.routing_move_down),
                enabled = index < totalCount - 1,
                onClick = onMoveDown
            )
            NebulaIconButton(
                icon = Icons.Default.Edit,
                contentDescription = stringResource(R.string.routing_edit_rule_title),
                tint = colors.primary,
                onClick = onEdit
            )
            NebulaIconButton(
                icon = Icons.Default.Delete,
                contentDescription = stringResource(R.string.delete_selected),
                tint = colors.statusError,
                onClick = onDelete
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppsTabContent(
    routingMode: AppRoutingMode,
    onSetMode: (AppRoutingMode) -> Unit,
    apps: List<AppInfoItem>,
    selectedCount: Int,
    isLoadingApps: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedFilter: AppFilterType,
    onFilterChange: (AppFilterType) -> Unit,
    onToggleApp: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onInvert: () -> Unit,
    onOpenMassImport: () -> Unit,
    onExportList: () -> Unit,
    onLoadIcon: suspend (String) -> android.graphics.drawable.Drawable?
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val motion = NebulaTheme.motion

    val modeOrder = listOf(
        AppRoutingMode.GLOBAL,
        AppRoutingMode.BYPASS_APPS,
        AppRoutingMode.FORWARD_APPS
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact single-row mode switcher
        NebulaSegmentedTabs(
            tabs = listOf(
                stringResource(R.string.app_mode_global),
                stringResource(R.string.app_mode_bypass),
                stringResource(R.string.app_mode_forward)
            ),
            selectedIndex = modeOrder.indexOf(routingMode).coerceAtLeast(0),
            onTabSelected = { onSetMode(modeOrder[it]) }
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Search + prominent Import / Copy action buttons (never buried in scroll)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        stringResource(R.string.routing_apps_search_hint),
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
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
                icon = Icons.Default.ContentPaste,
                contentDescription = stringResource(R.string.app_mass_import),
                tint = colors.primary,
                onClick = onOpenMassImport
            )

            if (selectedCount > 0) {
                NebulaIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.app_export_list),
                    tint = colors.textSecondary,
                    onClick = onExportList
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Localized filter & batch action bar with Import chip first
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "apps_mass_import") {
                NebulaFilterChip(
                    text = stringResource(R.string.app_mass_import),
                    isSelected = true,
                    onClick = onOpenMassImport
                )
            }
            items(AppFilterType.entries, key = { "af_${it.name}" }) { filter ->
                val label = when (filter) {
                    AppFilterType.ALL -> stringResource(R.string.app_filter_all)
                    AppFilterType.SELECTED -> stringResource(R.string.app_filter_selected, selectedCount)
                    AppFilterType.UNSELECTED -> stringResource(R.string.app_filter_unselected)
                }
                NebulaFilterChip(
                    text = label,
                    isSelected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) }
                )
            }
            item(key = "apps_sel_all") {
                NebulaFilterChip(text = stringResource(R.string.app_select_all), isSelected = false, onClick = onSelectAll)
            }
            item(key = "apps_clear") {
                NebulaFilterChip(text = stringResource(R.string.app_clear_all), isSelected = false, onClick = onClearAll)
            }
            item(key = "apps_invert") {
                NebulaFilterChip(text = stringResource(R.string.app_invert_selection), isSelected = false, onClick = onInvert)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            isLoadingApps -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(6, key = { "app_skel_$it" }) {
                        NebulaServerRowSkeleton()
                    }
                }
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        LazyAppRow(
                            app = app,
                            onLoadIcon = onLoadIcon,
                            onToggle = { onToggleApp(app.packageName) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = motion.itemFadeSpec(),
                                placementSpec = motion.itemPlacementSpec(),
                                fadeOutSpec = motion.itemFadeSpec()
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LazyAppRow(
    app: AppInfoItem,
    onLoadIcon: suspend (String) -> android.graphics.drawable.Drawable?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(app.packageName) {
        val drawable = onLoadIcon(app.packageName)
        if (drawable != null) {
            iconBitmap = withContext(Dispatchers.Default) {
                drawable.toBitmap(width = 72, height = 72).asImageBitmap()
            }
        }
    }

    NebulaColumnCard(
        selected = app.isSelected,
        onClick = onToggle,
        contentPaddingHorizontal = 12.dp,
        contentPaddingVertical = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap!!,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.appName.take(1).uppercase(),
                        style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Checkbox(
                checked = app.isSelected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary
                ),
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetsTabContent(
    onApplyRuDirect: () -> Unit,
    onApplySocialsProxy: () -> Unit,
    onApplyAdBlock: () -> Unit,
    onAddRuleSet: (String, RuleAction) -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.routing_presets_subtitle),
            style = typography.bodySmall,
            color = colors.textSecondary
        )
        PresetBundleCard(
            icon = Icons.Default.Public,
            title = stringResource(R.string.preset_russia_direct),
            description = stringResource(R.string.preset_russia_direct_desc),
            onApply = onApplyRuDirect
        )
        PresetBundleCard(
            icon = Icons.Default.Shield,
            title = stringResource(R.string.preset_socials_proxy),
            description = stringResource(R.string.preset_socials_proxy_desc),
            onApply = onApplySocialsProxy
        )
        PresetBundleCard(
            icon = Icons.Default.Security,
            title = stringResource(R.string.preset_block_ads),
            description = stringResource(R.string.preset_block_ads_desc),
            onApply = onApplyAdBlock
        )
        NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.routing_geosite_presets),
                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                NebulaFilterChip(
                    text = "+ geosite-youtube (PROXY)",
                    isSelected = false,
                    onClick = { onAddRuleSet("geosite-youtube", RuleAction.PROXY) }
                )
                NebulaFilterChip(
                    text = "+ geosite-category-ads-all (BLOCK)",
                    isSelected = false,
                    onClick = { onAddRuleSet("geosite-category-ads-all", RuleAction.BLOCK) }
                )
                NebulaFilterChip(
                    text = "+ geoip-ru (DIRECT)",
                    isSelected = false,
                    onClick = { onAddRuleSet("geoip-ru", RuleAction.DIRECT) }
                )
                NebulaFilterChip(
                    text = "+ geosite-ru (DIRECT)",
                    isSelected = false,
                    onClick = { onAddRuleSet("geosite-ru", RuleAction.DIRECT) }
                )
            }
        }
    }
}

@Composable
private fun PresetBundleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onApply: () -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = title,
                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        NebulaPrimaryButton(
            text = stringResource(R.string.preset_apply_btn),
            onClick = onApply,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TestTabContent(
    traceResult: RouteTraceOutput?,
    onTrace: (String) -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    var query by remember { mutableStateOf("") }

    NebulaColumnCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.routing_trace_title),
            style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.routing_trace_desc),
            style = typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(spacing.sm))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.routing_trace_hint), color = colors.textMuted) },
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

        Spacer(modifier = Modifier.height(spacing.sm))

        NebulaPrimaryButton(
            text = stringResource(R.string.routing_trace_run),
            enabled = query.isNotBlank(),
            onClick = { onTrace(query) },
            modifier = Modifier.fillMaxWidth()
        )

        traceResult?.let { res ->
            Spacer(modifier = Modifier.height(spacing.md))
            NebulaBanner(
                title = "${stringResource(R.string.routing_trace_outbound)}: ${res.outbound}",
                subtitle = res.explanation,
                tone = if (res.matchedRule?.action == RuleAction.BLOCK) NebulaBannerTone.WARNING else NebulaBannerTone.INFO
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleEditorSheet(
    existingRule: RoutingRule?,
    onDismiss: () -> Unit,
    onSaveSingle: (RuleType, String, RuleAction) -> Unit,
    onSmartImport: (String, RuleAction) -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val context = LocalContext.current

    var editorTab by remember { mutableIntStateOf(0) }
    var selectedType by remember(existingRule) { mutableStateOf(existingRule?.type ?: RuleType.DOMAIN_SUFFIX) }
    var selectedAction by remember(existingRule) { mutableStateOf(existingRule?.action ?: RuleAction.PROXY) }
    var ruleValue by remember(existingRule) { mutableStateOf(existingRule?.value ?: "") }
    var smartText by remember { mutableStateOf("") }

    NebulaModalSheet(
        title = if (existingRule != null) {
            stringResource(R.string.routing_edit_rule_title)
        } else {
            stringResource(R.string.add_rule)
        },
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (existingRule == null) {
                NebulaSegmentedTabs(
                    tabs = listOf(
                        stringResource(R.string.routing_tab_rules),
                        stringResource(R.string.smart_paste_title)
                    ),
                    selectedIndex = editorTab,
                    onTabSelected = { editorTab = it }
                )
            }

            if (editorTab == 0 || existingRule != null) {
                Text(
                    text = stringResource(R.string.rule_action),
                    style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    RuleAction.entries.forEach { action ->
                        NebulaFilterChip(
                            text = action.name,
                            isSelected = selectedAction == action,
                            onClick = { selectedAction = action }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.rule_type),
                    style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    RuleType.entries.forEach { type ->
                        NebulaFilterChip(
                            text = type.name,
                            isSelected = selectedType == type,
                            onClick = { selectedType = type }
                        )
                    }
                }

                OutlinedTextField(
                    value = ruleValue,
                    onValueChange = { ruleValue = it },
                    label = { Text(stringResource(R.string.rule_value)) },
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

                NebulaPrimaryButton(
                    text = stringResource(R.string.common_save),
                    enabled = ruleValue.isNotBlank(),
                    onClick = { onSaveSingle(selectedType, ruleValue.trim(), selectedAction) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = stringResource(R.string.smart_paste_hint),
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    RuleAction.entries.forEach { action ->
                        NebulaFilterChip(
                            text = action.name,
                            isSelected = selectedAction == action,
                            onClick = { selectedAction = action }
                        )
                    }
                }
                OutlinedTextField(
                    value = smartText,
                    onValueChange = { smartText = it },
                    minLines = 3,
                    maxLines = 6,
                    shape = shapes.md,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    NebulaSecondaryButton(
                        text = stringResource(R.string.common_paste),
                        leadingIcon = Icons.Default.ContentPaste,
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.primaryClip?.getItemAt(0)?.text?.toString()?.let { smartText = it }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NebulaPrimaryButton(
                        text = stringResource(R.string.smart_paste_import_btn),
                        enabled = smartText.isNotBlank(),
                        onClick = { onSmartImport(smartText, selectedAction) },
                        modifier = Modifier.weight(1.2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MassPackageImportDialog(
    onDismiss: () -> Unit,
    onImport: (String, Boolean) -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val context = LocalContext.current

    var rawText by remember { mutableStateOf("") }
    var replaceMode by remember { mutableStateOf(false) }
    val parsedPreview = remember(rawText) {
        app.nebula.vpn.core.parser.PackageNameParser.parseWithPatterns(rawText)
    }

    // Resolve strings in the outer localized CompositionLocal before entering Dialog's Window
    val titleText = stringResource(R.string.app_mass_import)
    val confirmText = stringResource(R.string.common_save)
    val cancelText = stringResource(R.string.common_cancel)
    val hintText = stringResource(R.string.app_import_hint)
    val addLabel = stringResource(R.string.app_import_mode_add)
    val replaceLabel = stringResource(R.string.app_import_mode_replace)
    val pasteLabel = stringResource(R.string.common_paste)
    val detectedText = stringResource(R.string.app_import_detected, parsedPreview.totalEntries)

    NebulaContentDialog(
        title = titleText,
        confirmText = confirmText,
        cancelText = cancelText,
        confirmEnabled = parsedPreview.totalEntries > 0,
        onConfirm = { onImport(rawText, replaceMode) },
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                text = hintText,
                style = typography.bodySmall,
                color = colors.textSecondary
            )

            NebulaSegmentedTabs(
                tabs = listOf(addLabel, replaceLabel),
                selectedIndex = if (replaceMode) 1 else 0,
                onTabSelected = { replaceMode = it == 1 }
            )

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                placeholder = {
                    Text(
                        "ru.yandex.*\nru.sberbankmobile\ncom.vkontakte.android",
                        color = colors.textMuted
                    )
                },
                minLines = 4,
                maxLines = 7,
                shape = shapes.md,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = detectedText,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (parsedPreview.totalEntries > 0) colors.primary else colors.textMuted
                )

                NebulaSecondaryButton(
                    text = pasteLabel,
                    leadingIcon = Icons.Default.ContentPaste,
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.primaryClip?.getItemAt(0)?.text?.toString()?.let { clip ->
                            rawText = if (rawText.isBlank()) clip else "$rawText\n$clip"
                        }
                    }
                )
            }
        }
    }
}
