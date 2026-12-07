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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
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
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.storage.DesktopSubscription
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
import javax.swing.JFileChooser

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
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var qrProfileToShow by remember { mutableStateOf<ProxyProfile?>(null) }
    var editProfileToShow by remember { mutableStateOf<ProxyProfile?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val filteredProfiles = profiles.filter { prof ->
        val matchesProto = protocolFilter == null || prof.protocol == protocolFilter
        val matchesQuery = searchQuery.isBlank() ||
            prof.name.contains(searchQuery, ignoreCase = true) ||
            prof.server.contains(searchQuery, ignoreCase = true) ||
            prof.protocol.name.contains(searchQuery, ignoreCase = true)
        matchesProto && matchesQuery
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header & Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${DesktopStrings.get("nav_servers", lang)} (${profiles.size})",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (statusNotice != null) {
                    Text(
                        text = statusNotice!!,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { state.testAllPings() },
                    enabled = !state.isPingTestingAll && profiles.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (state.isPingTestingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(DesktopStrings.get("testing_ping", lang), fontSize = 12.5.sp)
                    } else {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(DesktopStrings.get("test_all_ping", lang), fontSize = 12.5.sp)
                    }
                }

                OutlinedButton(
                    onClick = { state.sortProfilesByPing() },
                    enabled = profiles.size > 1,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DesktopStrings.get("sort_by_ping", lang), fontSize = 12.5.sp)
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
                    Spacer(Modifier.width(6.dp))
                    Text(DesktopStrings.get("scan_screen_qr", lang), fontSize = 12.5.sp)
                }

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
                    Text(DesktopStrings.get("btn_import", lang), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }

        // Subscriptions Strip
        if (subscriptions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${DesktopStrings.get("subscriptions_title", lang)} (${subscriptions.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { state.refreshAllSubscriptions() },
                    enabled = !state.isRefreshingSubscriptions
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(DesktopStrings.get("refresh_subs", lang), fontSize = 12.sp)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(subscriptions, key = { it.id }) { sub ->
                    SubscriptionCard(
                        sub = sub,
                        onDelete = { state.deleteSubscription(sub.id) }
                    )
                }
            }
        }

        // Search & Protocol Filter Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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

        // Server Cards List
        if (filteredProfiles.isEmpty()) {
            NebulaCard(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = DesktopStrings.get("no_server_selected", lang),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.5.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(filteredProfiles, key = { it.id }) { profile ->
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

    // Import Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showImportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(DesktopStrings.get("add_profile", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = DesktopStrings.get("import_hint", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NebulaTextField(
                        value = importText,
                        onValueChange = {
                            importText = it
                            importError = null
                        },
                        placeholder = "vless://... / wireguard://... / https://...",
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().height(130.dp)
                    )
                    OutlinedButton(
                        onClick = {
                            val chooser = JFileChooser()
                            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                runCatching {
                                    importText = chooser.selectedFile.readText()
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
                            state.importLinkOrSubscription(importText) { count, err ->
                                isImporting = false
                                if (err == null && count > 0) {
                                    showImportDialog = false
                                    importText = ""
                                    statusNotice = "+$count"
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
private fun SubscriptionCard(
    sub: DesktopSubscription,
    onDelete: () -> Unit
) {
    val used = sub.uploadBytes + sub.downloadBytes
    val ratio = if (sub.totalBytes > 0L) (used.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f) else null

    NebulaCard(
        modifier = Modifier.width(240.dp),
        cornerRadius = 12.dp,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sub.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${sub.nodeCount} nodes",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (ratio != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${formatGb(used)} / ${formatGb(sub.totalBytes)}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
