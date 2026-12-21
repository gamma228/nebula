package app.nebula.vpn.ui.servers

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebula.vpn.R
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.proxy.ServerTestState
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaConfirmationDialog
import app.nebula.vpn.ui.components.NebulaDangerButton
import app.nebula.vpn.ui.components.NebulaEmptyState
import app.nebula.vpn.ui.components.NebulaErrorState
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.components.NebulaIconButton
import app.nebula.vpn.ui.components.NebulaModalSheet
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaServerCard
import app.nebula.vpn.ui.components.NebulaServerRowSkeleton
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaColumnCard
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

private const val MAX_IMPORT_FILE_BYTES = 2 * 1024 * 1024L

@Composable
fun ServersScreen(
    viewModel: ServersViewModel,
    onOpenQrScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subscriptions by viewModel.subscriptions.collectAsState()
    val allProfiles by viewModel.allProfiles.collectAsState()
    val filteredProfiles by viewModel.filteredProfiles.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedProtocol by viewModel.selectedProtocolFilter.collectAsState()
    val selectedId by viewModel.selectedProfileId.collectAsState()
    val favoriteOnly by viewModel.filterFavoriteOnly.collectAsState()
    val isPingingAll by viewModel.isPingingAll.collectAsState()
    val pingingSubscriptionId by viewModel.pingingSubscriptionId.collectAsState()
    val pingingProfileId by viewModel.pingingProfileId.collectAsState()
    val latencyProgress by viewModel.latencyProgress.collectAsState()
    val sortByPing by viewModel.sortByPing.collectAsState()
    val isImporting by viewModel.isImporting.collectAsState()
    val statusNotice by viewModel.statusNotice.collectAsState()
    val multiSelectedIds by viewModel.multiSelectedIds.collectAsState()
    val demoScenario by viewModel.demoScenario.collectAsState()
    val isDemoMode by viewModel.isDemoMode.collectAsState()

    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddSheet by remember { mutableStateOf(false) }
    var inputUrlText by remember { mutableStateOf("") }
    var addSheetError by remember { mutableStateOf<String?>(null) }
    var inspectedProfile by remember { mutableStateOf<ProxyProfile?>(null) }
    var profileToDelete by remember { mutableStateOf<ProxyProfile?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedPaneSubFilter by remember { mutableStateOf<String?>(null) } // null = all

    val filtering = searchQuery.isNotBlank() || selectedProtocol != null || favoriteOnly
    val clearFilters = {
        viewModel.onSearchQueryChanged("")
        viewModel.setProtocolFilter(null)
        if (favoriteOnly) viewModel.toggleFavoriteFilter()
        selectedPaneSubFilter = null
    }
    val expandedSubs = remember { mutableStateMapOf<String, Boolean>() }

    // File import launcher (reads up to 2 MB UTF-8 off the main thread)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = ByteArray(MAX_IMPORT_FILE_BYTES.toInt() + 1)
                        var total = 0
                        while (total < bytes.size) {
                            val read = stream.read(bytes, total, bytes.size - total)
                            if (read <= 0) break
                            total += read
                        }
                        if (total >= bytes.size) null
                        else String(bytes, 0, total, StandardCharsets.UTF_8)
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (content == null) {
                addSheetError = context.getString(R.string.servers_file_read_error)
            } else {
                viewModel.importContent(content, context) { success, msg ->
                    if (success) {
                        inputUrlText = ""
                        addSheetError = null
                        showAddSheet = false
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    } else {
                        addSheetError = msg
                    }
                }
            }
        }
    }

    LaunchedEffect(statusNotice) {
        val notice = statusNotice ?: return@LaunchedEffect
        val message = when (notice) {
            is ServersViewModel.ServerStatusNotice.Res -> {
                if (notice.arg != null) context.getString(notice.resId, notice.arg)
                else context.getString(notice.resId)
            }
            is ServersViewModel.ServerStatusNotice.SubError ->
                SubscriptionErrorFormatter.formatError(context, notice.error)
            is ServersViewModel.ServerStatusNotice.Raw -> notice.message
        }
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusNotice()
    }

    // Single profile delete confirmation
    profileToDelete?.let { profile ->
        NebulaConfirmationDialog(
            title = stringResource(R.string.servers_delete_single),
            message = profile.name,
            confirmText = stringResource(R.string.delete_selected),
            cancelText = stringResource(R.string.common_cancel),
            isDestructive = true,
            onConfirm = {
                viewModel.deleteProfile(profile.id)
                profileToDelete = null
            },
            onDismiss = { profileToDelete = null }
        )
    }

    // Batch delete confirmation
    if (showBulkDeleteConfirm) {
        NebulaConfirmationDialog(
            title = stringResource(R.string.servers_batch_delete),
            message = stringResource(R.string.servers_batch_delete_confirm, multiSelectedIds.size),
            confirmText = stringResource(R.string.delete_selected),
            cancelText = stringResource(R.string.common_cancel),
            isDestructive = true,
            onConfirm = {
                viewModel.deleteMultiSelected()
                multiSelectMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false }
        )
    }

    // Server inspector & quick actions sheet
    inspectedProfile?.let { profile ->
        val subName = subscriptions.firstOrNull { it.id == profile.subscriptionId }?.title
        NebulaModalSheet(
            title = stringResource(R.string.servers_server_details),
            subtitle = profile.name,
            onDismiss = { inspectedProfile = null }
        ) {
            Text(
                text = "${profile.protocol.name} · ${profile.server}:${profile.port}",
                style = typography.bodyMedium,
                color = colors.textSecondary
            )
            if (!subName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subName,
                    style = typography.labelMedium,
                    color = colors.primary
                )
            }
            Spacer(modifier = Modifier.height(spacing.md))
            NebulaPrimaryButton(
                text = stringResource(R.string.servers_connect_this),
                onClick = {
                    viewModel.selectProfile(profile.id)
                    inspectedProfile = null
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                NebulaSecondaryButton(
                    text = stringResource(R.string.home_ping_now),
                    leadingIcon = Icons.Default.Speed,
                    onClick = {
                        viewModel.pingSingleProfile(profile.id)
                        inspectedProfile = null
                    },
                    modifier = Modifier.weight(1f)
                )
                NebulaSecondaryButton(
                    text = stringResource(R.string.servers_swipe_fav_hint),
                    leadingIcon = if (profile.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    onClick = {
                        viewModel.toggleFavorite(profile.id)
                        inspectedProfile = null
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(spacing.xs))
            NebulaDangerButton(
                text = stringResource(R.string.servers_delete_single),
                leadingIcon = Icons.Default.Delete,
                onClick = {
                    val toRemove = profile
                    inspectedProfile = null
                    profileToDelete = toRemove
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Add Subscription / Server / File / QR Sheet
    if (showAddSheet) {
        NebulaModalSheet(
            title = stringResource(R.string.servers_add_dialog_title),
            subtitle = stringResource(R.string.servers_add_dialog_hint),
            onDismiss = { if (!isImporting) showAddSheet = false }
        ) {
            OutlinedTextField(
                value = inputUrlText,
                onValueChange = {
                    inputUrlText = it
                    addSheetError = null
                },
                placeholder = { Text("https://… or vless://…", color = colors.textMuted) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
                shape = shapes.md,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                trailingIcon = {
                    NebulaIconButton(
                        icon = Icons.Default.ContentPaste,
                        contentDescription = stringResource(R.string.common_paste),
                        tint = colors.primary,
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = clipboard.primaryClip
                            if (clip != null && clip.itemCount > 0) {
                                inputUrlText = clip.getItemAt(0).text?.toString() ?: ""
                                addSheetError = null
                            }
                        }
                    )
                }
            )

            addSheetError?.let { err ->
                Spacer(modifier = Modifier.height(spacing.xs))
                NebulaBanner(title = err, tone = NebulaBannerTone.ERROR)
            }

            Spacer(modifier = Modifier.height(spacing.sm))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                NebulaSecondaryButton(
                    text = stringResource(R.string.scan_qr),
                    leadingIcon = Icons.Default.QrCodeScanner,
                    onClick = {
                        showAddSheet = false
                        onOpenQrScanner()
                    },
                    modifier = Modifier.weight(1f)
                )
                NebulaSecondaryButton(
                    text = stringResource(R.string.servers_file_import),
                    leadingIcon = Icons.Default.FolderOpen,
                    onClick = {
                        filePickerLauncher.launch(arrayOf("text/*", "application/json", "application/x-yaml", "*/*"))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(spacing.sm))

            NebulaPrimaryButton(
                text = stringResource(R.string.servers_add_dialog_import),
                isLoading = isImporting,
                enabled = !isImporting && inputUrlText.isNotBlank(),
                onClick = {
                    viewModel.importContent(inputUrlText, context) { success, msg ->
                        if (success) {
                            inputUrlText = ""
                            addSheetError = null
                            showAddSheet = false
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        } else {
                            addSheetError = msg
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data -> NebulaSnackbar(data) }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                shape = shapes.button
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.servers_add_dialog_title),
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        containerColor = Color.Transparent,
        modifier = modifier
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(padding)
        ) {
            val isTwoPane = maxWidth >= 700.dp
            val distinctProtocols = remember(allProfiles) {
                allProfiles.map { it.protocol.name }.distinct()
            }
            val subTitlesById = remember(subscriptions) {
                subscriptions.associate { it.id to it.title }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.md)
            ) {
                // Header Row (FlowRow wraps actions cleanly on narrow/RU/large-font viewports; 48dp action targets)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xs, bottom = spacing.xs)
                ) {
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.servers_title),
                            style = typography.displayMedium.copy(fontWeight = FontWeight.Black),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = spacing.sm, top = 4.dp, bottom = 4.dp)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NebulaIconButton(
                                icon = if (isPingingAll) Icons.Default.Close else Icons.Default.Speed,
                                contentDescription = stringResource(if (isPingingAll) R.string.phone_stop_ping else R.string.phone_ping_all),
                                tint = if (isPingingAll) colors.statusWarning else colors.primary,
                                onClick = {
                                    if (isPingingAll) viewModel.cancelPing()
                                    else viewModel.pingAllProfiles()
                                }
                            )
                            NebulaIconButton(
                                icon = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(if (sortByPing) R.string.phone_sort_reset else R.string.phone_sort_ping),
                                tint = if (sortByPing) colors.primary else colors.textMuted,
                                onClick = { viewModel.toggleSortByPing() }
                            )
                            NebulaIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.subscription_update),
                                enabled = !isImporting,
                                tint = colors.textSecondary,
                                onClick = { viewModel.refreshAllSubscriptions() }
                            )
                            NebulaIconButton(
                                icon = Icons.Default.Checklist,
                                contentDescription = stringResource(R.string.servers_multi_selected, multiSelectedIds.size),
                                tint = if (multiSelectMode || multiSelectedIds.isNotEmpty()) colors.primary else colors.textMuted,
                                onClick = {
                                    if (multiSelectMode || multiSelectedIds.isNotEmpty()) {
                                        multiSelectMode = false
                                        viewModel.clearMultiSelect()
                                    } else {
                                        multiSelectMode = true
                                    }
                                }
                            )
                        }
                    }

                    Text(
                        text = if (filtering) stringResource(R.string.phone_matches, filteredProfiles.size, allProfiles.size)
                            else stringResource(R.string.servers_subtitle, allProfiles.size, subscriptions.size),
                        style = typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Latency Test Progress Bar
                AnimatedVisibility(visible = latencyProgress.isRunning) {
                    NebulaColumnCard(
                        contentPaddingHorizontal = spacing.md,
                        contentPaddingVertical = spacing.sm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = spacing.xs)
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary
                                )
                                Spacer(modifier = Modifier.width(spacing.sm))
                                Text(
                                    text = stringResource(
                                        R.string.servers_latency_progress,
                                        latencyProgress.completed,
                                        latencyProgress.total
                                    ),
                                    style = typography.labelMedium,
                                    color = colors.textPrimary
                                )
                            }
                            NebulaIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = stringResource(R.string.common_cancel),
                                onClick = { viewModel.cancelPing() }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        val frac = if (latencyProgress.total > 0) {
                            latencyProgress.completed.toFloat() / latencyProgress.total.toFloat()
                        } else 0f
                        LinearProgressIndicator(
                            progress = { frac },
                            color = colors.primary,
                            trackColor = colors.surfaceElevated,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(shapes.chip)
                        )
                    }
                }

                // Multi-Select Contextual Batch Action Bar
                AnimatedVisibility(visible = multiSelectMode || multiSelectedIds.isNotEmpty()) {
                    NebulaColumnCard(
                        accentHighlight = colors.primary,
                        contentPaddingHorizontal = spacing.sm,
                        contentPaddingVertical = spacing.xs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.servers_multi_selected, multiSelectedIds.size),
                                style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(start = spacing.xs)
                            )
                            Row {
                                NebulaIconButton(
                                    icon = Icons.Default.Speed,
                                    contentDescription = stringResource(R.string.servers_batch_ping),
                                    tint = colors.primary,
                                    enabled = multiSelectedIds.isNotEmpty(),
                                    onClick = { viewModel.pingMultiSelected() }
                                )
                                NebulaIconButton(
                                    icon = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.servers_batch_delete),
                                    tint = colors.statusError,
                                    enabled = multiSelectedIds.isNotEmpty(),
                                    onClick = { showBulkDeleteConfirm = true }
                                )
                                NebulaIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.common_cancel),
                                    onClick = {
                                        multiSelectMode = false
                                        viewModel.clearMultiSelect()
                                    }
                                )
                            }
                        }
                    }
                }

                if (isTwoPane) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        // Left Pane: Search, Filters & Subscriptions Navigation
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                        ) {
                            item(key = "pane_search_filters") {
                                ServerSearchAndFilters(
                                    searchQuery = searchQuery,
                                    onSearchChange = { viewModel.onSearchQueryChanged(it) },
                                    favoriteOnly = favoriteOnly,
                                    onToggleFavoriteFilter = { viewModel.toggleFavoriteFilter() },
                                    selectedProtocol = selectedProtocol,
                                    protocols = distinctProtocols,
                                    onSelectProtocol = { viewModel.setProtocolFilter(it) }
                                )
                            }
                            item(key = "pane_all_chip") {
                                val allSelected = selectedPaneSubFilter == null
                                NebulaColumnCard(
                                    selected = allSelected,
                                    contentPaddingHorizontal = spacing.md,
                                    contentPaddingVertical = spacing.sm,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 36.dp)
                                            .clickable { selectedPaneSubFilter = null },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.servers_filter_all),
                                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (allSelected) colors.primary else colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 26.dp, minHeight = 22.dp)
                                                .clip(CircleShape)
                                                .background(if (allSelected) colors.primary else colors.surfaceContainerHigh)
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${filteredProfiles.size}",
                                                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (allSelected) colors.onPrimary else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            items(subscriptions, key = { "pane_sub_${it.id}" }) { sub ->
                                val count = filteredProfiles.count { it.subscriptionId == sub.id }
                                SubscriptionHeaderCard(
                                    subscription = sub,
                                    profileCount = count,
                                    isExpanded = selectedPaneSubFilter == sub.id,
                                    isPinging = pingingSubscriptionId == sub.id,
                                    onToggleExpand = {
                                        selectedPaneSubFilter = if (selectedPaneSubFilter == sub.id) null else sub.id
                                    },
                                    onPingSubscription = { viewModel.pingSubscriptionProfiles(sub.id) },
                                    onRefresh = { viewModel.refreshSubscription(sub.id) },
                                    onDelete = { viewModel.deleteSubscription(sub.id) }
                                )
                            }
                        }

                        // Right Pane: Server Rows
                        val rightList = if (selectedPaneSubFilter != null) {
                            filteredProfiles.filter { it.subscriptionId == selectedPaneSubFilter }
                        } else {
                            filteredProfiles
                        }
                        Box(
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                        ) {
                            ServerListContentArea(
                                isDemoError = isDemoMode && demoScenario == DemoScenario.ERROR,
                                isLoadingSkeleton = (isDemoMode && demoScenario == DemoScenario.LOADING) ||
                                    (isImporting && allProfiles.isEmpty()),
                                allProfilesEmpty = allProfiles.isEmpty(),
                                onClear = clearFilters,
                                queryKey = Triple(searchQuery, selectedProtocol, favoriteOnly),
                                subscriptions = emptyList(),
                                filteredProfiles = rightList,
                                standaloneProfiles = rightList,
                                subTitlesById = subTitlesById,
                                expandedSubs = expandedSubs,
                                pingingSubscriptionId = pingingSubscriptionId,
                                pingingProfileId = pingingProfileId,
                                testStates = latencyProgress.currentServerStates,
                                selectedId = selectedId,
                                multiSelectActive = multiSelectMode || multiSelectedIds.isNotEmpty(),
                                multiSelectedIds = multiSelectedIds,
                                onAddClick = { showAddSheet = true },
                                onRetry = { viewModel.refreshAllSubscriptions() },
                                onPingSubscription = { viewModel.pingSubscriptionProfiles(it) },
                                onRefreshSubscription = { viewModel.refreshSubscription(it) },
                                onDeleteSubscription = { viewModel.deleteSubscription(it) },
                                onSelectProfile = { profile ->
                                    if (multiSelectMode || multiSelectedIds.isNotEmpty()) {
                                        viewModel.toggleMultiSelect(profile.id)
                                    } else {
                                        viewModel.selectProfile(profile.id)
                                    }
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onPingSingle = { viewModel.pingSingleProfile(it) },
                                onMenuClick = { inspectedProfile = it },
                                onRequestDelete = { profileToDelete = it }
                            )
                        }
                    }
                } else {
                    // Phone Single-Column Layout
                    ServerSearchAndFilters(
                        searchQuery = searchQuery,
                        onSearchChange = { viewModel.onSearchQueryChanged(it) },
                        favoriteOnly = favoriteOnly,
                        onToggleFavoriteFilter = { viewModel.toggleFavoriteFilter() },
                        selectedProtocol = selectedProtocol,
                        protocols = distinctProtocols,
                        onSelectProtocol = { viewModel.setProtocolFilter(it) }
                    )

                    Spacer(modifier = Modifier.height(spacing.xs))

                    Box(modifier = Modifier.weight(1f)) {
                        val standalone = remember(filteredProfiles, subTitlesById, filtering, sortByPing) {
                            if (filtering || sortByPing) filteredProfiles else filteredProfiles.filter {
                                it.subscriptionId !in subTitlesById
                            }
                        }
                        ServerListContentArea(
                            isDemoError = isDemoMode && demoScenario == DemoScenario.ERROR,
                            isLoadingSkeleton = (isDemoMode && demoScenario == DemoScenario.LOADING) ||
                                (isImporting && allProfiles.isEmpty()),
                            allProfilesEmpty = allProfiles.isEmpty(),
                                onClear = clearFilters,
                                queryKey = Triple(searchQuery, selectedProtocol, favoriteOnly),
                            subscriptions = if (filtering || sortByPing) emptyList() else subscriptions,
                            filteredProfiles = filteredProfiles,
                            standaloneProfiles = standalone,
                            subTitlesById = subTitlesById,
                            expandedSubs = expandedSubs,
                            pingingSubscriptionId = pingingSubscriptionId,
                            pingingProfileId = pingingProfileId,
                            testStates = latencyProgress.currentServerStates,
                            selectedId = selectedId,
                            multiSelectActive = multiSelectMode || multiSelectedIds.isNotEmpty(),
                            multiSelectedIds = multiSelectedIds,
                            onAddClick = { showAddSheet = true },
                            onRetry = { viewModel.refreshAllSubscriptions() },
                            onPingSubscription = { viewModel.pingSubscriptionProfiles(it) },
                            onRefreshSubscription = { viewModel.refreshSubscription(it) },
                            onDeleteSubscription = { viewModel.deleteSubscription(it) },
                            onSelectProfile = { profile ->
                                if (multiSelectMode || multiSelectedIds.isNotEmpty()) {
                                    viewModel.toggleMultiSelect(profile.id)
                                } else {
                                    viewModel.selectProfile(profile.id)
                                }
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onPingSingle = { viewModel.pingSingleProfile(it) },
                            onMenuClick = { inspectedProfile = it },
                            onRequestDelete = { profileToDelete = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSearchAndFilters(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    favoriteOnly: Boolean,
    onToggleFavoriteFilter: () -> Unit,
    selectedProtocol: String?,
    protocols: List<String>,
    onSelectProtocol: (String?) -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(R.string.phone_search), maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.textMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    NebulaIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.phone_clear),
                        onClick = { onSearchChange("") }
                    )
                }
            },
            singleLine = true,
            shape = shapes.md,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.borderSubtle,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                cursorColor = colors.primary,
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
            item(key = "filter_all") {
                NebulaFilterChip(
                    text = stringResource(R.string.servers_filter_all),
                    isSelected = selectedProtocol == null && !favoriteOnly,
                    onClick = {
                        onSelectProtocol(null)
                        if (favoriteOnly) onToggleFavoriteFilter()
                    }
                )
            }
            item(key = "filter_fav") {
                NebulaFilterChip(
                    text = stringResource(R.string.servers_filter_favorites),
                    isSelected = favoriteOnly,
                    onClick = onToggleFavoriteFilter
                )
            }
            items(protocols, key = { "proto_$it" }) { proto ->
                NebulaFilterChip(
                    text = proto,
                    isSelected = selectedProtocol == proto,
                    onClick = {
                        onSelectProtocol(if (selectedProtocol == proto) null else proto)
                    }
                )
            }
        }
    }
}

@Composable
private fun ServerListContentArea(
    isDemoError: Boolean,
    isLoadingSkeleton: Boolean,
    allProfilesEmpty: Boolean,
    onClear: () -> Unit,
    queryKey: Triple<String, String?, Boolean>,
    subscriptions: List<SubscriptionEntity>,
    filteredProfiles: List<ProxyProfile>,
    standaloneProfiles: List<ProxyProfile>,
    subTitlesById: Map<String, String>,
    expandedSubs: MutableMap<String, Boolean>,
    pingingSubscriptionId: String?,
    pingingProfileId: String?,
    testStates: Map<String, ServerTestState>,
    selectedId: String?,
    multiSelectActive: Boolean,
    multiSelectedIds: Set<String>,
    onAddClick: () -> Unit,
    onRetry: () -> Unit,
    onPingSubscription: (String) -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onSelectProfile: (ProxyProfile) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPingSingle: (String) -> Unit,
    onMenuClick: (ProxyProfile) -> Unit,
    onRequestDelete: (ProxyProfile) -> Unit
) {
    val spacing = NebulaTheme.spacing
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val motion = NebulaTheme.motion

    when {
        isDemoError -> {
            NebulaErrorState(
                title = stringResource(R.string.home_hero_error),
                description = stringResource(R.string.sub_err_network_timeout),
                primaryActionText = stringResource(R.string.home_error_retry),
                onPrimaryAction = onRetry,
                modifier = Modifier.fillMaxSize()
            )
        }

        isLoadingSkeleton -> {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                contentPadding = PaddingValues(bottom = 84.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(5, key = { "skel_$it" }) {
                    NebulaServerRowSkeleton()
                }
            }
        }

        !allProfilesEmpty && filteredProfiles.isEmpty() -> {
            NebulaEmptyState(
                title = stringResource(R.string.phone_no_matches),
                description = stringResource(R.string.phone_no_matches_hint),
                buttonText = stringResource(R.string.phone_reset),
                onButtonClick = onClear,
                modifier = Modifier.fillMaxSize()
            )
        }
        allProfilesEmpty -> {
            NebulaEmptyState(
                title = stringResource(R.string.servers_empty_title),
                description = stringResource(R.string.servers_empty_desc),
                buttonText = stringResource(R.string.servers_empty_action),
                onButtonClick = onAddClick,
                modifier = Modifier.fillMaxSize()
            )
        }

        else -> {
            val groups = remember(filteredProfiles, subscriptions) {
                if (subscriptions.isEmpty()) emptyMap() else filteredProfiles.groupBy { it.subscriptionId }
            }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(queryKey) { listState.scrollToItem(0) }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                contentPadding = PaddingValues(bottom = 84.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                subscriptions.forEach { sub ->
                    val groupProfiles = groups[sub.id].orEmpty()
                    if (groupProfiles.isNotEmpty() || subscriptions.size == 1) {
                        val isExpanded = expandedSubs[sub.id] ?: true
                        item(key = "sub_${sub.id}") {
                            SubscriptionHeaderCard(
                                subscription = sub,
                                profileCount = groupProfiles.size,
                                isExpanded = isExpanded,
                                isPinging = pingingSubscriptionId == sub.id,
                                onToggleExpand = { expandedSubs[sub.id] = !isExpanded },
                                onPingSubscription = { onPingSubscription(sub.id) },
                                onRefresh = { onRefreshSubscription(sub.id) },
                                onDelete = { onDeleteSubscription(sub.id) }
                            )
                        }
                        if (isExpanded) {
                            items(groupProfiles, key = { it.id }) { profile ->
                                SwipeableServerRow(
                                    profile = profile,
                                    subTitle = sub.title,
                                    isSelected = profile.id == selectedId,
                                    isTesting = pingingProfileId == profile.id ||
                                        testStates[profile.id] is ServerTestState.Testing,
                                    multiSelectActive = multiSelectActive,
                                    isMultiSelected = profile.id in multiSelectedIds,
                                    onSelect = { onSelectProfile(profile) },
                                    onToggleFavorite = { onToggleFavorite(profile.id) },
                                    onPingClick = { onPingSingle(profile.id) },
                                    onMenuClick = { onMenuClick(profile) },
                                    onRequestDelete = { onRequestDelete(profile) },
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

                if (standaloneProfiles.isNotEmpty()) {
                    if (subscriptions.isNotEmpty()) {
                        item(key = "custom_header") {
                            Text(
                                text = stringResource(R.string.servers_custom_header, standaloneProfiles.size).uppercase(),
                                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textMuted,
                                modifier = Modifier.padding(top = spacing.xs, bottom = 2.dp)
                            )
                        }
                    }
                    items(standaloneProfiles, key = { "solo_${it.id}" }) { profile ->
                        SwipeableServerRow(
                            profile = profile,
                            subTitle = profile.subscriptionId?.let { subTitlesById[it] },
                            isSelected = profile.id == selectedId,
                            isTesting = pingingProfileId == profile.id ||
                                testStates[profile.id] is ServerTestState.Testing,
                            multiSelectActive = multiSelectActive,
                            isMultiSelected = profile.id in multiSelectedIds,
                            onSelect = { onSelectProfile(profile) },
                            onToggleFavorite = { onToggleFavorite(profile.id) },
                            onPingClick = { onPingSingle(profile.id) },
                            onMenuClick = { onMenuClick(profile) },
                            onRequestDelete = { onRequestDelete(profile) },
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
private fun SwipeableServerRow(
    profile: ProxyProfile,
    subTitle: String?,
    isSelected: Boolean,
    isTesting: Boolean,
    multiSelectActive: Boolean,
    isMultiSelected: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPingClick: () -> Unit,
    onMenuClick: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalThemeConfig.current.hapticFeedbackEnabled

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleFavorite()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRequestDelete()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (multiSelectActive) {
            Checkbox(
                checked = isMultiSelected,
                onCheckedChange = { onSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    checkmarkColor = colors.onPrimary
                ),
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            )
        }

        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = !multiSelectActive,
            enableDismissFromEndToStart = !multiSelectActive,
            modifier = Modifier.weight(1f),
            backgroundContent = {
                val direction = dismissState.dismissDirection
                val bgColor = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> colors.statusWarningContainer
                    SwipeToDismissBoxValue.EndToStart -> colors.statusErrorContainer
                    else -> Color.Transparent
                }
                val iconTint = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> colors.statusWarning
                    SwipeToDismissBoxValue.EndToStart -> colors.statusError
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shapes.card)
                        .background(bgColor)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                        Alignment.CenterStart
                    } else {
                        Alignment.CenterEnd
                    }
                ) {
                    if (direction == SwipeToDismissBoxValue.StartToEnd) {
                        Icon(
                            imageVector = if (profile.isFavorite) Icons.Default.StarBorder else Icons.Default.Star,
                            contentDescription = stringResource(R.string.servers_swipe_fav_hint),
                            tint = iconTint
                        )
                    } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.servers_delete_single),
                            tint = iconTint
                        )
                    }
                }
            }
        ) {
            NebulaServerCard(
                name = profile.name,
                protocol = profile.protocol.name,
                pingMs = profile.lastPingMs,
                isTesting = isTesting,
                isSelected = if (multiSelectActive) isMultiSelected else isSelected,
                isFavorite = profile.isFavorite,
                subscriptionName = subTitle,
                isInsecure = profile.tls.insecure,
                hasTls = profile.tls.enabled,
                onPingClick = onPingClick,
                onSelect = onSelect,
                onFavoriteToggle = onToggleFavorite,
                onMenuClick = onMenuClick
            )
        }
    }
}

@Composable
private fun SubscriptionHeaderCard(
    subscription: SubscriptionEntity,
    profileCount: Int,
    isExpanded: Boolean,
    isPinging: Boolean = false,
    onToggleExpand: () -> Unit,
    onPingSubscription: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        NebulaConfirmationDialog(
            title = stringResource(R.string.servers_delete_sub_title),
            message = stringResource(R.string.servers_delete_sub_message, profileCount, subscription.title),
            confirmText = stringResource(R.string.delete_selected),
            cancelText = stringResource(R.string.common_cancel),
            isDestructive = true,
            onConfirm = {
                onDelete()
                showDeleteConfirm = false
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    val usedBytes = (subscription.uploadBytes ?: 0L) + (subscription.downloadBytes ?: 0L)
    val totalBytes = subscription.totalBytes ?: 0L
    val expireMs = (subscription.expireEpochSeconds ?: 0L) * 1000L
    val nowMs = System.currentTimeMillis()
    val isExpired = expireMs in 1L until nowMs
    val daysLeft = if (expireMs > 0L) {
        ((expireMs - nowMs) / (1000L * 60L * 60L * 24L)).toInt().coerceAtLeast(0)
    } else -1

    NebulaColumnCard(
        selected = false,
        contentPaddingHorizontal = spacing.md,
        contentPaddingVertical = spacing.sm,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subscription.title.ifBlank { stringResource(R.string.home_section_subscription) },
                        style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaText = buildString {
                        append("$profileCount")
                        if (isExpired) {
                            append(" · ")
                            append(stringResource(R.string.home_subscription_expired))
                        } else if (daysLeft >= 0) {
                            append(" · ")
                            append(stringResource(R.string.servers_days_remaining, daysLeft))
                        }
                    }
                    Text(
                        text = metaText,
                        style = typography.labelSmall,
                        color = if (isExpired) colors.statusError else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            NebulaIconButton(
                icon = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = subscription.title.ifBlank {
                    stringResource(R.string.home_section_subscription)
                },
                tint = colors.textMuted,
                onClick = onToggleExpand
            )
        }

        if (totalBytes > 0L || usedBytes > 0L) {
            Spacer(modifier = Modifier.height(spacing.xs))
            val quotaLabel = if (totalBytes > 0L) {
                "${NebulaFormatters.formatBytes(usedBytes)} / ${NebulaFormatters.formatBytes(totalBytes)}"
            } else {
                "${NebulaFormatters.formatBytes(usedBytes)} / ${stringResource(R.string.servers_unlimited)}"
            }
            Text(
                text = quotaLabel,
                style = typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (totalBytes > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                val progress = (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (progress > 0.88f) colors.statusWarning else colors.primary,
                    trackColor = colors.surfaceElevated,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(shapes.chip)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            if (isPinging) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.primary
                    )
                }
            } else {
                NebulaIconButton(
                    icon = Icons.Default.Speed,
                    contentDescription = stringResource(R.string.ping_testing),
                    tint = colors.primary,
                    onClick = onPingSubscription
                )
            }
            NebulaIconButton(
                icon = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.subscription_update),
                tint = colors.textSecondary,
                onClick = onRefresh
            )
            NebulaIconButton(
                icon = Icons.Default.Delete,
                contentDescription = stringResource(R.string.servers_delete_sub_title),
                tint = colors.statusError,
                onClick = { showDeleteConfirm = true }
            )
        }
    }
}
