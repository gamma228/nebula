package app.nebula.vpn.desktop.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.windows.ProcessHelper
import app.nebula.vpn.core.windows.WindowsProcessInfo
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.theme.LocalDesktopSurfaceTokens
import app.nebula.vpn.desktop.ui.components.NebulaBadge
import app.nebula.vpn.desktop.ui.components.NebulaCard
import app.nebula.vpn.desktop.ui.components.NebulaChoiceChip
import app.nebula.vpn.desktop.ui.components.NebulaTextField
import app.nebula.vpn.desktop.ui.components.RuleSimulatorDialog
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutingScreen(state: DesktopAppState) {
    val rules by state.rules.collectAsState()
    val lang = state.currentLanguage
    val tokens = LocalDesktopSurfaceTokens.current
    val scope = rememberCoroutineScope()

    var showAddDialog by remember { mutableStateOf(false) }
    var showSimulator by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var runningProcesses by remember { mutableStateOf<List<WindowsProcessInfo>>(emptyList()) }
    var processFilter by remember { mutableStateOf("") }
    var ruleSearch by remember { mutableStateOf("") }
    var actionFilter by remember { mutableStateOf<RuleAction?>(null) }

    var selectedRuleType by remember { mutableStateOf(RuleType.DOMAIN_SUFFIX) }
    var selectedAction by remember { mutableStateOf(RuleAction.PROXY) }
    var ruleValue by remember { mutableStateOf("") }
    var presetNotification by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Simulator + Add Rule
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${DesktopStrings.get("rules_title", lang)} (${rules.size})",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (presetNotification != null) {
                    Text(
                        text = presetNotification!!,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showSimulator = true },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DesktopStrings.get("rule_simulator", lang), fontSize = 12.5.sp)
                }

                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DesktopStrings.get("add_rule", lang), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Quick App & GeoSite Presets Card
        NebulaCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp, contentPadding = 14.dp) {
            Text(
                text = DesktopStrings.get("presets_title", lang),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(9.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                state.appPresets.forEach { preset ->
                    NebulaChoiceChip(
                        label = "+ ${DesktopStrings.get(preset.titleKey, lang)}",
                        isSelected = false,
                        onClick = {
                            state.addAppPreset(preset)
                            presetNotification = "${DesktopStrings.get(preset.titleKey, lang)}: ${DesktopStrings.get("preset_added", lang)}"
                        }
                    )
                }
                listOf(
                    Triple("geosite-youtube", RuleAction.PROXY, "YouTube (GeoSite)"),
                    Triple("geosite-category-ads-all", RuleAction.BLOCK, "AdBlock (GeoSite)"),
                    Triple("geoip-ru", RuleAction.DIRECT, "RU Direct (GeoIP)"),
                    Triple("geosite-ru", RuleAction.DIRECT, "RU Direct (GeoSite)")
                ).forEach { (tag, action, label) ->
                    NebulaChoiceChip(
                        label = "+ $label",
                        isSelected = false,
                        onClick = {
                            state.addRuleSetRule(tag, action)
                            presetNotification = "$label: ${DesktopStrings.get("preset_added", lang)}"
                        }
                    )
                }
            }
        }

        // Rules Search + Action Filter Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NebulaTextField(
                value = ruleSearch,
                onValueChange = { ruleSearch = it },
                placeholder = DesktopStrings.get("rules_search", lang),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.weight(1f)
            )
            NebulaChoiceChip(
                label = DesktopStrings.get("filter_all", lang),
                isSelected = actionFilter == null,
                onClick = { actionFilter = null }
            )
            NebulaChoiceChip(
                label = DesktopStrings.get("action_proxy", lang),
                isSelected = actionFilter == RuleAction.PROXY,
                onClick = { actionFilter = RuleAction.PROXY }
            )
            NebulaChoiceChip(
                label = DesktopStrings.get("action_direct", lang),
                isSelected = actionFilter == RuleAction.DIRECT,
                onClick = { actionFilter = RuleAction.DIRECT }
            )
            NebulaChoiceChip(
                label = DesktopStrings.get("action_block", lang),
                isSelected = actionFilter == RuleAction.BLOCK,
                onClick = { actionFilter = RuleAction.BLOCK }
            )
        }

        val filteredRules = rules.filter { r ->
            val matchesAction = actionFilter == null || r.action == actionFilter
            val matchesSearch = ruleSearch.isBlank() ||
                r.value.contains(ruleSearch, ignoreCase = true) ||
                r.type.name.contains(ruleSearch, ignoreCase = true)
            matchesAction && matchesSearch
        }

        // Rules List
        if (filteredRules.isEmpty()) {
            NebulaCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = DesktopStrings.get("rules_empty", lang),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.5.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredRules, key = { it.id }) { rule ->
                    RuleListItem(
                        rule = rule,
                        onToggle = { state.toggleRuleEnabled(rule.id) },
                        onDelete = { state.deleteRule(rule.id) }
                    )
                }
            }
        }
    }

    if (showSimulator) {
        RuleSimulatorDialog(
            rules = rules.filter { it.isEnabled },
            language = lang,
            onDismiss = { showSimulator = false }
        )
    }

    // Add Rule Dialog
    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(DesktopStrings.get("add_rule", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        DesktopStrings.get("rule_type_label", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NebulaChoiceChip(
                            label = DesktopStrings.get("rule_domain", lang),
                            isSelected = selectedRuleType == RuleType.DOMAIN_SUFFIX,
                            onClick = { selectedRuleType = RuleType.DOMAIN_SUFFIX }
                        )
                        NebulaChoiceChip(
                            label = DesktopStrings.get("rule_ip_cidr", lang),
                            isSelected = selectedRuleType == RuleType.IP_CIDR,
                            onClick = { selectedRuleType = RuleType.IP_CIDR }
                        )
                        NebulaChoiceChip(
                            label = DesktopStrings.get("rule_process_name", lang),
                            isSelected = selectedRuleType == RuleType.PROCESS_NAME,
                            onClick = { selectedRuleType = RuleType.PROCESS_NAME }
                        )
                    }

                    NebulaTextField(
                        value = ruleValue,
                        onValueChange = { ruleValue = it },
                        placeholder = when (selectedRuleType) {
                            RuleType.PROCESS_NAME -> "chrome.exe, telegram.exe"
                            RuleType.IP_CIDR -> "192.168.1.0/24"
                            else -> "youtube.com, instagram.com"
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedRuleType == RuleType.PROCESS_NAME || selectedRuleType == RuleType.PROCESS_PATH) {
                        OutlinedButton(
                            onClick = {
                                showAppPicker = true
                                scope.launch {
                                    runningProcesses = withContext(Dispatchers.IO) {
                                        ProcessHelper.getRunningProcesses()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(DesktopStrings.get("pick_running_process", lang), fontSize = 12.sp)
                        }
                    }

                    Text(
                        DesktopStrings.get("rule_action_label", lang),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NebulaChoiceChip(
                            label = DesktopStrings.get("action_proxy", lang),
                            isSelected = selectedAction == RuleAction.PROXY,
                            onClick = { selectedAction = RuleAction.PROXY }
                        )
                        NebulaChoiceChip(
                            label = DesktopStrings.get("action_direct", lang),
                            isSelected = selectedAction == RuleAction.DIRECT,
                            onClick = { selectedAction = RuleAction.DIRECT }
                        )
                        NebulaChoiceChip(
                            label = DesktopStrings.get("action_block", lang),
                            isSelected = selectedAction == RuleAction.BLOCK,
                            onClick = { selectedAction = RuleAction.BLOCK }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (ruleValue.isNotBlank()) {
                            val newRule = RoutingRule(
                                id = UUID.randomUUID().toString(),
                                type = selectedRuleType,
                                value = ruleValue.trim(),
                                action = selectedAction,
                                priority = rules.size
                            )
                            state.addRule(newRule)
                            ruleValue = ""
                            showAddDialog = false
                        }
                    },
                    enabled = ruleValue.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(DesktopStrings.get("btn_add", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(DesktopStrings.get("btn_cancel", lang))
                }
            }
        )
    }

    // Running Process Picker Dialog
    if (showAppPicker) {
        val filtered = runningProcesses.filter {
            it.name.contains(processFilter, ignoreCase = true) ||
                it.path.contains(processFilter, ignoreCase = true)
        }

        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(DesktopStrings.get("pick_running_process", lang), fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.width(420.dp).height(340.dp)) {
                    NebulaTextField(
                        value = processFilter,
                        onValueChange = { processFilter = it },
                        placeholder = DesktopStrings.get("connections_search", lang),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.pid }) { proc ->
                            NebulaCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 10.dp,
                                contentPadding = 10.dp,
                                containerColor = tokens.elevatedCardBackground,
                                onClick = {
                                    ruleValue = proc.name
                                    selectedRuleType = RuleType.PROCESS_NAME
                                    showAppPicker = false
                                }
                            ) {
                                Text(
                                    proc.name,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    proc.path.ifEmpty { "PID: ${proc.pid}" },
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text(DesktopStrings.get("btn_cancel", lang))
                }
            }
        )
    }
}

@Composable
private fun RuleListItem(
    rule: RoutingRule,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalDesktopSurfaceTokens.current
    NebulaCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 12.dp,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.weight(1f)
            ) {
                NebulaBadge(text = rule.type.name, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = rule.value,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (rule.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val actionColor = when (rule.action) {
                    RuleAction.PROXY -> tokens.success
                    RuleAction.DIRECT -> Color(0xFF38BDF8)
                    RuleAction.BLOCK -> MaterialTheme.colorScheme.error
                }
                NebulaBadge(text = rule.action.name, tint = actionColor)
                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
