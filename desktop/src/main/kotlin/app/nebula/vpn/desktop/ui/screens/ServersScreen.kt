package app.nebula.vpn.desktop.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.storage.DesktopSubscription
import app.nebula.vpn.desktop.i18n.AppLanguage
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.theme.LocalDesktopSurfaceTokens
import app.nebula.vpn.desktop.ui.components.NebulaBadge
import app.nebula.vpn.desktop.ui.components.NebulaCard
import app.nebula.vpn.desktop.ui.components.NebulaChoiceChip
import app.nebula.vpn.desktop.ui.components.NebulaTextField
import app.nebula.vpn.desktop.ui.components.NodeEditorDialog
import app.nebula.vpn.desktop.ui.components.QrCodeDialog
import app.nebula.vpn.desktop.ui.components.ScreenQrScanner
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.swing.JFileChooser

private const val MANUAL_GROUP_FILTER_ID = "__manual__"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServersScreen(state: DesktopAppState) {
    val profiles by state.profiles.collectAsState()
    val subscriptions by state.subscriptions.collectAsState()
    val selectedProfile by state.selectedProfile.collectAsState()
    val lang = state.currentLanguage
    val tokens = LocalDesktopSurfaceTokens.current

    var searchQuery by remember { mutableStateOf("") }
    var protocolFilter by remember { mutableStateOf<ProtocolType?>(null) }
    var selectedGroupFilter by remember { mutableStateOf<String?>(null) } // null = All, sub.id, or MANUAL_GROUP_FILTER_ID
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }

    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importGroupName by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }

    var qrProfileToShow by remember { mutableStateOf<ProxyProfile?>(null) }
    var editProfileToShow by remember { mutableStateOf<ProxyProfile?>(null) }
    var editSubscriptionToShow by remember { mutableStateOf<DesktopSubscription?>(null) }
    var showBindManualDialog by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val knownSubIds = remember(subscriptions) { subscriptions.map { it.id }.toSet() }

    val filteredProfiles = profiles.filter { prof ->
        val matchesProto = protocolFilter == null || prof.protocol == protocolFilter
        val matchesQuery = searchQuery.isBlank() ||
            prof.name.contains(searchQuery, ignoreCase = true) ||
            prof.server.contains(searchQuery, ignoreCase = true) ||
            prof.protocol.name.contains(searchQuery, ignoreCase = true)
        matchesProto && matchesQuery
    }

    val manualProfiles = filteredProfiles.filter {
        it.subscriptionId == null || !knownSubIds.contains(it.subscriptionId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Title + Primary Import Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "${DesktopStrings.get("nav_servers", lang)} (${profiles.size})",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (statusNotice != null) {
                    Text(
                        text = statusNotice!!,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showImportDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DesktopStrings.get("add_subscription", lang), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }

        // Secondary Action Toolbar (FlowRow — clean single-line buttons, never squishes title!)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = {
                    if (subscriptions.any { it.url.isNotBlank() }) {
                        state.refreshAllSubscriptions { count, err ->
                            statusNotice = if (err == null) {
                                "${DesktopStrings.get("refresh_subs", lang)}: $count ${DesktopStrings.get("group_nodes_count", lang)}"
                            } else {
                                err
                            }
                        }
                    } else {
                        showImportDialog = true
                    }
                },
                enabled = !state.isRefreshingSubscriptions,
                shape = RoundedCornerShape(10.dp)
            ) {
                if (state.isRefreshingSubscriptions) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(DesktopStrings.get("refresh_subs", lang), fontSize = 12.sp, maxLines = 1)
            }

            OutlinedButton(
                onClick = { state.testAllPings() },
                enabled = !state.isPingTestingAll && profiles.isNotEmpty(),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (state.isPingTestingAll) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(DesktopStrings.get("testing_ping", lang), fontSize = 12.sp, maxLines = 1)
                } else {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DesktopStrings.get("test_all_ping", lang), fontSize = 12.sp, maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = { state.sortProfilesByPing() },
                enabled = profiles.size > 1,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(DesktopStrings.get("sort_by_ping", lang), fontSize = 12.sp, maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    val scanned = ScreenQrScanner.scanAllScreens()
                    if (scanned != null) {
                        state.importLinkOrSubscription(scanned) { count, err ->
                            statusNotice = if (err == null && count > 0) "+$count QR" else (err ?: "QR error")
                        }
                    } else {
                        statusNotice = "QR not found on screen"
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(DesktopStrings.get("scan_screen_qr", lang), fontSize = 12.sp, maxLines = 1)
            }
        }

        // Subscription Group Filter Pills (ALWAYS visible when subscriptions OR manual servers exist!)
        if (subscriptions.isNotEmpty() || manualProfiles.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                NebulaChoiceChip(
                    label = "${DesktopStrings.get("filter_all", lang)} (${filteredProfiles.size})",
                    isSelected = selectedGroupFilter == null,
                    onClick = { selectedGroupFilter = null }
                )
                subscriptions.forEach { sub ->
                    val count = filteredProfiles.count { it.subscriptionId == sub.id }
                    NebulaChoiceChip(
                        label = "${sub.name} ($count)",
                        icon = Icons.Default.Folder,
                        isSelected = selectedGroupFilter == sub.id,
                        onClick = {
                            selectedGroupFilter = if (selectedGroupFilter == sub.id) null else sub.id
                        }
                    )
                }
                if (manualProfiles.isNotEmpty()) {
                    NebulaChoiceChip(
                        label = "${DesktopStrings.get("group_manual", lang)} (${manualProfiles.size})",
                        isSelected = selectedGroupFilter == MANUAL_GROUP_FILTER_ID,
                        onClick = {
                            selectedGroupFilter = if (selectedGroupFilter == MANUAL_GROUP_FILTER_ID) null else MANUAL_GROUP_FILTER_ID
                        }
                    )
                }
            }
        }

        // Search & Protocol Filters
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NebulaTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = DesktopStrings.get("search_servers", lang),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.weight(1f)
            )
        }

        val presentProtocols = remember(profiles) {
            profiles.map { it.protocol }.distinct().sortedBy { it.name }
        }
        if (presentProtocols.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NebulaChoiceChip(
                    label = DesktopStrings.get("filter_all", lang),
                    isSelected = protocolFilter == null,
                    onClick = { protocolFilter = null }
                )
                presentProtocols.forEach { proto ->
                    NebulaChoiceChip(
                        label = proto.name,
                        isSelected = protocolFilter == proto,
                        onClick = { protocolFilter = if (protocolFilter == proto) null else proto }
                    )
                }
            }
        }

        // Grouped Server List
        if (filteredProfiles.isEmpty() && subscriptions.isEmpty()) {
            NebulaCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = DesktopStrings.get("no_server_selected", lang),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.5.sp
                    )
                }
            }
        } else {
            val visibleSubs = subscriptions.filter { sub ->
                selectedGroupFilter == null || selectedGroupFilter == sub.id
            }
            val showManualGroup = manualProfiles.isNotEmpty() &&
                (selectedGroupFilter == null || selectedGroupFilter == MANUAL_GROUP_FILTER_ID)

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                // Subscription Groups
                visibleSubs.forEach { sub ->
                    val groupNodes = filteredProfiles.filter { it.subscriptionId == sub.id }
                    val isExpanded = expandedGroups.getOrPut(sub.id) { true }
                    val isRefreshingThis = state.refreshingSubscriptionIds.contains(sub.id)
                    val isPingingThis = state.pingingSubscriptionId == sub.id

                    item(key = "sub_header_${sub.id}") {
                        SubscriptionGroupHeaderCard(
                            sub = sub,
                            nodeCount = groupNodes.size,
                            isExpanded = isExpanded,
                            isRefreshing = isRefreshingThis,
                            isPinging = isPingingThis,
                            lang = lang,
                            onToggleExpand = { expandedGroups[sub.id] = !isExpanded },
                            onRefresh = {
                                state.refreshSubscription(sub.id) { count, err ->
                                    statusNotice = if (err == null) {
                                        "${sub.name}: $count ${DesktopStrings.get("group_nodes_count", lang)}"
                                    } else {
                                        "${sub.name}: $err"
                                    }
                                }
                            },
                            onPingGroup = { state.pingSubscriptionProfiles(sub.id) },
                            onEdit = { editSubscriptionToShow = sub },
                            onDelete = {
                                if (selectedGroupFilter == sub.id) selectedGroupFilter = null
                                state.deleteSubscription(sub.id)
                            }
                        )
                    }

                    if (isExpanded) {
                        items(groupNodes, key = { "sub_${sub.id}_${it.id}" }) { profile ->
                            Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(58.dp)
                                        .align(Alignment.CenterVertically)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (profile.id == selectedProfile?.id) MaterialTheme.colorScheme.primary
                                            else tokens.cardBorder
                                        )
                                )
                                Spacer(Modifier.width(10.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    ServerListItem(
                                        profile = profile,
                                        isSelected = profile.id == selectedProfile?.id,
                                        onSelect = { state.selectProfile(profile) },
                                        onPing = { state.testSinglePing(profile) },
                                        onEdit = { editProfileToShow = profile },
                                        onDelete = { state.deleteProfile(profile.id) },
                                        onShowQr = { qrProfileToShow = profile },
                                        onCopyLink = {
                                            val link = profile.toShareLink()
                                            Toolkit.getDefaultToolkit().systemClipboard.setContents(
                                                StringSelection(link),
                                                null
                                            )
                                            statusNotice = DesktopStrings.get("copied_to_clipboard", lang)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Manual / Standalone Group (ALWAYS shown with Group/Clear controls so legacy servers can be moved into a subscription group!)
                if (showManualGroup) {
                    val manualExpanded = expandedGroups.getOrPut(MANUAL_GROUP_FILTER_ID) { true }
                    item(key = "manual_group_header") {
                        NebulaCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 14.dp,
                            contentPadding = 13.dp,
                            containerColor = tokens.elevatedCardBackground,
                            onClick = { expandedGroups[MANUAL_GROUP_FILTER_ID] = !manualExpanded }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (manualExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = DesktopStrings.get("group_manual", lang),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    NebulaBadge(
                                        text = manualProfiles.size.toString(),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showBindManualDialog = true },
                                        shape = RoundedCornerShape(9.dp)
                                    ) {
                                        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(DesktopStrings.get("group_bind_to_sub", lang), fontSize = 12.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { state.clearManualProfiles() },
                                        shape = RoundedCornerShape(9.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(DesktopStrings.get("group_clear_manual", lang), fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    if (manualExpanded) {
                        items(manualProfiles, key = { "manual_${it.id}" }) { profile ->
                            Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(58.dp)
                                        .align(Alignment.CenterVertically)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (profile.id == selectedProfile?.id) MaterialTheme.colorScheme.primary
                                            else tokens.cardBorder
                                        )
                                )
                                Spacer(Modifier.width(10.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    ServerListItem(
                                        profile = profile,
                                        isSelected = profile.id == selectedProfile?.id,
                                        onSelect = { state.selectProfile(profile) },
                                        onPing = { state.testSinglePing(profile) },
                                        onEdit = { editProfileToShow = profile },
                                        onDelete = { state.deleteProfile(profile.id) },
                                        onShowQr = { qrProfileToShow = profile },
                                        onCopyLink = {
                                            val link = profile.toShareLink()
                                            Toolkit.getDefaultToolkit().systemClipboard.setContents(
                                                StringSelection(link),
                                                null
                                            )
                                            statusNotice = DesktopStrings.get("copied_to_clipboard", lang)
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

    // QR Code Dialog
    if (qrProfileToShow != null) {
        QrCodeDialog(
            profile = qrProfileToShow!!,
            language = lang,
            onDismiss = { qrProfileToShow = null }
        )
    }

    // Node Editor Dialog
    if (editProfileToShow != null) {
        NodeEditorDialog(
            profile = editProfileToShow!!,
            language = lang,
            onDismiss = { editProfileToShow = null },
            onSave = { updated ->
                state.updateProfile(updated)
                editProfileToShow = null
            }
        )
    }

    // Edit Subscription Group Dialog (Rename + Edit URL)
    if (editSubscriptionToShow != null) {
        val targetSub = editSubscriptionToShow!!
        var nameInput by remember(targetSub.id) { mutableStateOf(targetSub.name) }
        var urlInput by remember(targetSub.id) { mutableStateOf(targetSub.url) }

        AlertDialog(
            onDismissRequest = { editSubscriptionToShow = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(DesktopStrings.get("group_edit_title", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NebulaTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = DesktopStrings.get("group_name_optional", lang),
                        modifier = Modifier.fillMaxWidth()
                    )
                    NebulaTextField(
                        value = urlInput,
                        sensitiveFieldLanguage = lang,
                        onValueChange = { urlInput = it },
                        label = DesktopStrings.get("group_url_label", lang),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        state.renameSubscription(targetSub.id, nameInput, urlInput)
                        editSubscriptionToShow = null
                    },
                    enabled = nameInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(DesktopStrings.get("btn_save", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { editSubscriptionToShow = null }) {
                    Text(DesktopStrings.get("btn_cancel", lang))
                }
            }
        )
    }

    // Bind Existing Manual Servers into a Named Subscription Group Dialog
    if (showBindManualDialog) {
        var groupNameInput by remember { mutableStateOf("") }
        var groupUrlInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showBindManualDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(DesktopStrings.get("group_bind_to_sub", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NebulaTextField(
                        value = groupNameInput,
                        onValueChange = { groupNameInput = it },
                        label = DesktopStrings.get("group_name_optional", lang),
                        placeholder = "Quattro",
                        modifier = Modifier.fillMaxWidth()
                    )
                    NebulaTextField(
                        value = groupUrlInput,
                        sensitiveFieldLanguage = lang,
                        onValueChange = { groupUrlInput = it },
                        label = DesktopStrings.get("group_url_label", lang),
                        placeholder = "https://... (optional)",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        state.convertManualProfilesToGroup(
                            groupName = groupNameInput,
                            subscriptionUrl = groupUrlInput.takeIf { it.isNotBlank() }
                        ) { count ->
                            statusNotice = "${groupNameInput.trim()}: $count ${DesktopStrings.get("group_nodes_count", lang)}"
                        }
                        showBindManualDialog = false
                    },
                    enabled = groupNameInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(DesktopStrings.get("btn_save", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBindManualDialog = false }) {
                    Text(DesktopStrings.get("btn_cancel", lang))
                }
            }
        )
    }

    // Import Subscription / Links Dialog (with Optional Group Name)
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showImportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(DesktopStrings.get("add_profile", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NebulaTextField(
                        value = importGroupName,
                        onValueChange = { importGroupName = it },
                        label = DesktopStrings.get("group_name_optional", lang),
                        placeholder = "Quattro",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = DesktopStrings.get("import_hint", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NebulaTextField(
                        value = importText,
                        sensitiveFieldLanguage = lang,
                        onValueChange = {
                            importText = it
                            importError = null
                        },
                        placeholder = "https://... / vless://... / wireguard://...",
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().height(124.dp)
                    )
                    OutlinedButton(
                        onClick = {
                            val chooser = JFileChooser()
                            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                runCatching {
                                    importText = chooser.selectedFile.readText()
                                    if (importGroupName.isBlank()) {
                                        importGroupName = chooser.selectedFile.nameWithoutExtension
                                    }
                                    importError = null
                                }
                            }
                        },
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(DesktopStrings.get("import_from_file", lang), fontSize = 12.sp)
                    }
                    if (importError != null) {
                        Text(
                            text = importError!!,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (importText.isNotBlank()) {
                            isImporting = true
                            state.importLinkOrSubscription(
                                input = importText,
                                customGroupName = importGroupName.takeIf { it.isNotBlank() }
                            ) { count, err ->
                                isImporting = false
                                if (err == null && count > 0) {
                                    showImportDialog = false
                                    importText = ""
                                    importGroupName = ""
                                    statusNotice = "+$count ${DesktopStrings.get("group_nodes_count", lang)}"
                                } else {
                                    importError = err ?: "Failed to import"
                                }
                            }
                        }
                    },
                    enabled = !isImporting && importText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(DesktopStrings.get("btn_import", lang))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showImportDialog = false },
                    enabled = !isImporting
                ) {
                    Text(DesktopStrings.get("btn_cancel", lang))
                }
            }
        )
    }
}

@Composable
private fun SubscriptionGroupHeaderCard(
    sub: DesktopSubscription,
    nodeCount: Int,
    isExpanded: Boolean,
    isRefreshing: Boolean,
    isPinging: Boolean,
    lang: AppLanguage,
    onToggleExpand: () -> Unit,
    onRefresh: () -> Unit,
    onPingGroup: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalDesktopSurfaceTokens.current
    val used = sub.uploadBytes + sub.downloadBytes
    val ratio = if (sub.totalBytes > 0L) (used.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f) else null

    NebulaCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 14.dp,
        containerColor = tokens.elevatedCardBackground,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
        contentPadding = 14.dp,
        onClick = onToggleExpand
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Chevron + Group Icon + Name + Count + Expiry/Updated metadata
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = sub.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            NebulaBadge(
                                text = nodeCount.toString(),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        val metaParts = mutableListOf<String>()
                        if (ratio != null) {
                            metaParts.add("${formatGb(used)} / ${formatGb(sub.totalBytes)}")
                        }
                        if (sub.expireEpochSeconds > 0L) {
                            metaParts.add("${DesktopStrings.get("group_expires", lang)}: ${formatEpochDate(sub.expireEpochSeconds)}")
                        }
                        if (sub.lastUpdatedEpochMs > 0L) {
                            metaParts.add("${DesktopStrings.get("group_updated", lang)}: ${formatEpochTime(sub.lastUpdatedEpochMs)}")
                        }
                        if (metaParts.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = metaParts.joinToString(" • "),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Right: Per-Subscription Actions (Update, Ping Group, Rename/Edit, Delete)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (sub.url.isNotBlank()) {
                        OutlinedButton(
                            onClick = onRefresh,
                            enabled = !isRefreshing,
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(DesktopStrings.get("group_updating", lang), fontSize = 12.sp, maxLines = 1)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(DesktopStrings.get("group_update", lang), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onPingGroup,
                        enabled = !isPinging && nodeCount > 0,
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        if (isPinging) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(DesktopStrings.get("ping", lang), fontSize = 12.sp, maxLines = 1)
                    }

                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit group",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete group",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (ratio != null) {
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = if (ratio > 0.88f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surface
                )
            }
        }
    }
}

@Composable
private fun ServerListItem(
    profile: ProxyProfile,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onPing: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShowQr: () -> Unit,
    onCopyLink: () -> Unit
) {
    val tokens = LocalDesktopSurfaceTokens.current
    NebulaCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 13.dp,
        borderColor = if (isSelected) MaterialTheme.colorScheme.primary else tokens.cardBorder,
        containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.11f) else null,
        contentPadding = 13.dp,
        onClick = onSelect
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (isSelected) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                }

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = profile.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        NebulaBadge(text = profile.protocol.name, tint = MaterialTheme.colorScheme.primary)
                        if (profile.tls.insecure) {
                            NebulaBadge(text = "NO CERT", tint = tokens.warning)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${profile.server}:${profile.port}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val ping = profile.lastPingMs
                val (pingText, pingColor) = when {
                    ping == null -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
                    ping < 0L -> "Err" to MaterialTheme.colorScheme.error
                    ping < 120 -> "${ping} ms" to tokens.success
                    ping < 280 -> "${ping} ms" to tokens.warning
                    else -> "${ping} ms" to MaterialTheme.colorScheme.error
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(pingColor.copy(alpha = 0.12f))
                        .clickable(onClick = onPing)
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = pingText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pingColor
                    )
                }

                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = onShowQr, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.QrCode,
                        contentDescription = "QR",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onCopyLink, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Copy",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

private fun formatGb(bytes: Long): String {
    return if (bytes >= 1024L * 1024L * 1024L) {
        String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    } else {
        String.format("%.0f MB", bytes / (1024.0 * 1024.0))
    }
}

private fun formatEpochDate(epochSec: Long): String {
    return runCatching {
        DateTimeFormatter.ofPattern("dd.MM.yyyy")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochSecond(epochSec))
    }.getOrDefault("")
}

private fun formatEpochTime(epochMs: Long): String {
    return runCatching {
        DateTimeFormatter.ofPattern("dd.MM HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMs))
    }.getOrDefault("")
}
