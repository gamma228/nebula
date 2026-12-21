package app.nebula.vpn.ui.home

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebula.vpn.BuildConfig
import app.nebula.vpn.R
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import app.nebula.vpn.ui.components.NebulaFormatters
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.theme.NebulaTheme

@Composable
internal fun PolarisHeader(demo: Boolean, showDemo: () -> Unit, appearance: () -> Unit) {
    val c = NebulaTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            PhoneBrand("", c.primary, if (demo) stringResource(R.string.demo_mode_badge) else null, showDemo)
        }
        if (!demo) Text("v" + BuildConfig.VERSION_NAME, style = NebulaTheme.typography.labelSmall,
            color = Polaris.ink(c.surface, c.textSecondary), modifier = Modifier.background(c.surface, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp))
        IconButton(onClick = appearance, modifier = Modifier.size(Polaris.target)) {
            Icon(Icons.Default.Tune, stringResource(R.string.nav_appearance), tint = c.textPrimary)
        }
    }
}

@Composable
internal fun RuleLinks(count: Int, routing: () -> Unit, folders: () -> Unit, showRules: Boolean, showFolders: Boolean) {
    val c = NebulaTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (showRules) TextButton(onClick = routing, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.nav_routing_short) + " · $count", color = c.textPrimary)
            Icon(Icons.Default.KeyboardArrowDown, null, tint = c.primary)
        }
        if (!showRules) Spacer(Modifier.weight(1f))
        if (showFolders) IconButton(onClick = folders, modifier = Modifier.size(Polaris.target)) {
            Icon(Icons.Default.FolderOpen, stringResource(R.string.nav_servers), tint = c.primary)
        }
    }
}

@Composable
internal fun CompactPlan(plan: SubscriptionEntity, refreshing: Boolean, refresh: () -> Unit, manage: () -> Unit) {
    var expanded by remember(plan.id) { mutableStateOf(false) }
    val c = NebulaTheme.colors
    val t = NebulaTheme.typography
    val used = (plan.uploadBytes ?: 0L) + (plan.downloadBytes ?: 0L)
    val limit = plan.totalBytes ?: 0L
    val expiry = (plan.expireEpochSeconds ?: 0L) * 1000L
    val expired = expiry in 1 until System.currentTimeMillis()
    val ink = Polaris.ink(c.surface, if (expired) c.statusError else c.primary)
    Column(Modifier.fillMaxWidth().clip(Polaris.panel).background(c.surface)
        .border(1.dp, c.borderSubtle, Polaris.panel).padding(8.dp)) {
        Row(Modifier.fillMaxWidth().clip(Polaris.inset).clickable { expanded = !expanded }
            .heightIn(min = Polaris.target).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(plan.title.ifBlank { stringResource(R.string.home_section_subscription) },
                    color = c.textPrimary, style = t.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (expiry > 0) Text(if (expired) stringResource(R.string.home_subscription_expired)
                    else stringResource(R.string.home_expires_on) + " " + NebulaFormatters.formatShortDate(expiry),
                    style = t.bodySmall, color = ink)
            }
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = ink)
        }
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(NebulaFormatters.formatBytes(used), style = t.labelMedium.copy(fontFeatureSettings = "tnum"), color = c.textPrimary)
            if (limit > 0) {
                LinearProgressIndicator(progress = { (used.toFloat() / limit).coerceIn(0f, 1f) },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).height(5.dp).clip(CircleShape),
                    color = ink, trackColor = c.surfaceElevated)
                Text(NebulaFormatters.formatBytes(limit), style = t.labelMedium.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
            }
        }
        AnimatedVisibility(expanded) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = manage, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.nav_servers), color = ink)
                }
                IconButton(onClick = refresh, enabled = !refreshing) {
                    Icon(Icons.Default.Refresh, stringResource(R.string.subscription_update), tint = ink)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerPicker(profiles: List<ProxyProfile>, folders: List<SubscriptionEntity>, selected: String?, dismiss: () -> Unit,
    select: (String) -> Unit, favorite: (String) -> Unit, manage: () -> Unit) {
    val c = NebulaTheme.colors
    val type = NebulaTheme.typography
    val accent = Polaris.ink(c.surface, c.primary)
    var query by remember { mutableStateOf("") }
    var stars by remember { mutableStateOf(false) }
    var sorted by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<String?>(null) }
    val activeFolder = folders.firstOrNull { it.id == folder }?.id
    val results = remember(profiles, query, stars, sorted, activeFolder) {
        val words = query.trim().split(Regex("\\s+"))
        val matches = profiles.filter { p -> (activeFolder == null || p.subscriptionId == activeFolder) && (!stars || p.isFavorite) && words.all { w ->
            p.name.contains(w, true) || p.protocol.name.contains(w, true) || p.server.contains(w, true)
        } }
        if (sorted) matches.sortedBy { it.lastPingMs?.takeIf { ms -> ms >= 0 } ?: Long.MAX_VALUE } else matches
    }
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = c.surface, contentColor = c.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).imePadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.nav_servers), style = type.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = manage) { Icon(Icons.Default.FolderOpen, stringResource(R.string.home_action_subscriptions)) }
                IconButton(onClick = dismiss) { Icon(Icons.Default.Close, stringResource(R.string.common_cancel)) }
            }
            OutlinedTextField(query, { query = it }, singleLine = true, shape = Polaris.inset,
                modifier = Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(stringResource(R.string.servers_search_placeholder)) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent,
                    focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary,
                    cursorColor = accent, focusedLeadingIconColor = accent,
                    unfocusedLeadingIconColor = c.textSecondary, unfocusedPlaceholderColor = c.textSecondary,
                    focusedPlaceholderColor = c.textSecondary),
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Default.Close, stringResource(R.string.phone_clear), tint = accent)
                } })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.phone_matches, results.size, profiles.size), style = type.bodySmall,
                    modifier = Modifier.weight(1f), color = c.textSecondary)
                IconToggleButton(stars, { stars = it }) {
                    Icon(if (stars) Icons.Default.Star else Icons.Default.StarBorder, stringResource(R.string.servers_filter_favorites),
                        tint = if (stars) accent else c.textSecondary)
                }
                IconToggleButton(sorted, { sorted = it }) {
                    Icon(Icons.Default.Speed, stringResource(R.string.phone_sort_ping), tint = if (sorted) accent else c.textSecondary)
                }
            }
            if (folders.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folders, key = { it.id }) { item ->
                        val active = item.id == activeFolder
                        FilterChip(active, { folder = if (active) null else item.id },
                            label = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)) },
                            colors = FilterChipDefaults.filterChipColors(labelColor = c.textSecondary,
                                selectedContainerColor = accent, selectedLabelColor = Polaris.onAccent(accent)))
                    }
                }
            }
            if (results.isEmpty()) {
                Text(stringResource(R.string.phone_no_matches))
                TextButton(onClick = { query = ""; stars = false; folder = null }) {
                    Text(stringResource(R.string.phone_reset), color = accent)
                }
            }
            val list = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(query, stars, sorted, activeFolder) { list.scrollToItem(0) }
            LazyColumn(state = list, modifier = Modifier.weight(1f)) {
                items(results, key = { it.id }) { p ->
                    val chosen = p.id == selected
                    val flag = remember(p.name) { NebulaFormatters.getCountryFlag(p.name) }
                    Row(Modifier.fillMaxWidth().clip(Polaris.inset)
                        .background(accent.copy(if (chosen) 0.1f else 0f)).semantics { this.selected = chosen }
                        .clickable { select(p.id) }.heightIn(min = listOf(54.dp, 62.dp, 72.dp, 86.dp)[app.nebula.vpn.ui.appearance.LocalInterface.current.rows]).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (chosen) Icon(Icons.Default.Check, null, tint = accent) else Text(flag)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name.removePrefix(flag).trim().ifBlank { p.name }, style = type.titleSmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(p.protocol.name + (p.lastPingMs?.takeIf { it >= 0 }?.let {
                                "  ·  $it " + stringResource(R.string.phone_ms)
                            } ?: ""), style = type.labelMedium.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                        }
                        IconButton(onClick = { favorite(p.id) }) {
                            Icon(if (p.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                stringResource(if (p.isFavorite) R.string.phone_fav_remove else R.string.phone_fav_add),
                                tint = if (p.isFavorite) accent else c.textMuted)
                        }
                    }
                }
            }
        }
    }
}
