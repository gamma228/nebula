package app.nebula.vpn.ui.routing

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.parser.PackageNameParser
import app.nebula.vpn.core.parser.SmartRuleParser
import app.nebula.vpn.core.routing.RuleConflictDetector
import app.nebula.vpn.data.repository.RoutingRepository
import app.nebula.vpn.data.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

enum class RuleFilterType {
    ALL, PROXY, DIRECT, BLOCK, DOMAIN, IP, APP
}

enum class AppFilterType {
    ALL, SELECTED, UNSELECTED
}

data class AppInfoItem(
    val packageName: String,
    val appName: String,
    val icon: Drawable? = null,
    val isSelected: Boolean = false
)

data class RouteTraceOutput(
    val matchedRule: RoutingRule? = null,
    val outbound: String = "select",
    val explanation: String = ""
)

data class MassImportAppsResult(
    val importedCount: Int,
    val matchedInstalledCount: Int,
    val totalSelectedCount: Int,
    val switchedToBypass: Boolean
)

@HiltViewModel
class RoutingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val routingRepository: RoutingRepository,
    private val demoModeManager: DemoModeManager
) : ViewModel() {

    val routingMode: StateFlow<AppRoutingMode> = settingsRepository.routingMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppRoutingMode.GLOBAL
    )

    val customRules: StateFlow<List<RoutingRule>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.rules,
        routingRepository.allRules
    ) { isDemo, demoRules, realRules ->
        if (isDemo) demoRules else realRules
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _installedApps = MutableStateFlow<List<AppInfoItem>>(emptyList())
    val installedApps: StateFlow<List<AppInfoItem>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(true)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val appIconCache = LruCache<String, Drawable>(64)

    suspend fun loadAppIconLazy(packageName: String): Drawable? = withContext(Dispatchers.IO) {
        appIconCache.get(packageName)?.let { return@withContext it }
        try {
            val icon = context.packageManager.getApplicationIcon(packageName)
            appIconCache.put(packageName, icon)
            icon
        } catch (_: Exception) {
            null
        }
    }

    private val _searchFilter = MutableStateFlow("")
    val searchFilter: StateFlow<String> = _searchFilter.asStateFlow()

    private val _ruleFilter = MutableStateFlow(RuleFilterType.ALL)
    val ruleFilter: StateFlow<RuleFilterType> = _ruleFilter.asStateFlow()

    private val _appFilter = MutableStateFlow(AppFilterType.ALL)
    val appFilter: StateFlow<AppFilterType> = _appFilter.asStateFlow()

    private val _selectedRuleIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedRuleIds: StateFlow<Set<String>> = _selectedRuleIds.asStateFlow()

    val shadowedRuleIds: StateFlow<Set<String>> = customRules.combine(_searchFilter) { rules, _ ->
        RuleConflictDetector.findShadowedRules(rules)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _recentlyDeletedRules = mutableListOf<RoutingRule>()
    val hasUndo: Boolean get() = _recentlyDeletedRules.isNotEmpty()

    private val _domainTraceResult = MutableStateFlow<RouteTraceOutput?>(null)
    val domainTraceResult: StateFlow<RouteTraceOutput?> = _domainTraceResult.asStateFlow()

    // Filtered rules stream
    val filteredRules: StateFlow<List<RoutingRule>> = combine(
        customRules,
        _searchFilter,
        _ruleFilter
    ) { rules, query, filter ->
        rules.filter { rule ->
            // Search query matching
            val matchesQuery = if (query.isBlank()) true else {
                rule.value.contains(query.trim(), ignoreCase = true) ||
                rule.type.name.contains(query.trim(), ignoreCase = true) ||
                rule.action.name.contains(query.trim(), ignoreCase = true)
            }
            // Filter chip matching
            val matchesFilter = when (filter) {
                RuleFilterType.ALL -> true
                RuleFilterType.PROXY -> rule.action == RuleAction.PROXY
                RuleFilterType.DIRECT -> rule.action == RuleAction.DIRECT
                RuleFilterType.BLOCK -> rule.action == RuleAction.BLOCK
                RuleFilterType.DOMAIN -> rule.type in listOf(RuleType.DOMAIN, RuleType.DOMAIN_SUFFIX, RuleType.DOMAIN_KEYWORD, RuleType.DOMAIN_REGEX)
                RuleFilterType.IP -> rule.type == RuleType.IP_CIDR
                RuleFilterType.APP -> rule.type == RuleType.PACKAGE_NAME
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Filtered apps stream
    val filteredApps: StateFlow<List<AppInfoItem>> = combine(
        _installedApps,
        _searchFilter,
        _appFilter
    ) { apps, query, filter ->
        apps.filter { app ->
            val matchesQuery = if (query.isBlank()) true else {
                app.appName.contains(query.trim(), ignoreCase = true) ||
                app.packageName.contains(query.trim(), ignoreCase = true)
            }
            val matchesFilter = when (filter) {
                AppFilterType.ALL -> true
                AppFilterType.SELECTED -> app.isSelected
                AppFilterType.UNSELECTED -> !app.isSelected
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadInstalledApps()
    }

    fun setRoutingMode(mode: AppRoutingMode) {
        viewModelScope.launch {
            settingsRepository.setRoutingMode(mode)
        }
    }

    fun onSearchFilterChanged(query: String) {
        _searchFilter.value = query
    }

    fun setRuleFilter(filter: RuleFilterType) {
        _ruleFilter.value = filter
    }

    fun setAppFilter(filter: AppFilterType) {
        _appFilter.value = filter
    }

    fun toggleRuleSelection(id: String) {
        val current = _selectedRuleIds.value.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        _selectedRuleIds.value = current
    }

    fun selectAllFilteredRules() {
        val allIds = filteredRules.value.map { it.id }.toSet()
        _selectedRuleIds.value = allIds
    }

    fun clearRuleSelection() {
        _selectedRuleIds.value = emptySet()
    }

    fun bulkDeleteSelected() {
        val toDelete = _selectedRuleIds.value
        if (toDelete.isEmpty()) return
        viewModelScope.launch {
            val rulesToDelete = customRules.value.filter { toDelete.contains(it.id) }
            _recentlyDeletedRules.clear()
            _recentlyDeletedRules.addAll(rulesToDelete)
            routingRepository.deleteRules(toDelete)
            clearRuleSelection()
        }
    }

    fun bulkChangeActionSelected(action: RuleAction) {
        val toUpdate = _selectedRuleIds.value
        if (toUpdate.isEmpty()) return
        viewModelScope.launch {
            val updated = customRules.value
                .filter { toUpdate.contains(it.id) }
                .map { it.copy(action = action) }
            routingRepository.saveRules(updated)
            clearRuleSelection()
        }
    }

    fun toggleRule(id: String) {
        if (demoModeManager.isDemoMode.value) return
        viewModelScope.launch {
            val rule = customRules.value.find { it.id == id } ?: return@launch
            val updated = rule.copy(isEnabled = !rule.isEnabled)
            routingRepository.saveRule(updated)
        }
    }

    fun deleteRuleWithUndo(rule: RoutingRule) {
        if (demoModeManager.isDemoMode.value) return
        viewModelScope.launch {
            _recentlyDeletedRules.clear()
            _recentlyDeletedRules.add(rule)
            routingRepository.deleteRule(rule.id)
        }
    }

    fun undoLastDelete() {
        if (demoModeManager.isDemoMode.value) return
        if (_recentlyDeletedRules.isEmpty()) return
        viewModelScope.launch {
            routingRepository.saveRules(_recentlyDeletedRules.toList())
            _recentlyDeletedRules.clear()
        }
    }

    fun updateRule(updated: RoutingRule) {
        if (demoModeManager.isDemoMode.value) return
        viewModelScope.launch {
            routingRepository.saveRule(updated.copy(value = updated.value.trim()))
        }
    }

    fun addRule(type: RuleType, value: String, action: RuleAction) {
        if (demoModeManager.isDemoMode.value) return
        viewModelScope.launch {
            val current = customRules.value
            val newRule = RoutingRule(
                id = UUID.randomUUID().toString(),
                type = type,
                value = value.trim(),
                action = action,
                priority = current.size,
                isEnabled = true
            )
            routingRepository.saveRule(newRule)
        }
    }

    fun importSmartRules(rawText: String, defaultAction: RuleAction): Int {
        if (demoModeManager.isDemoMode.value) return 0
        val result = SmartRuleParser.parse(rawText, defaultAction, startPriority = customRules.value.size)
        if (result.rules.isNotEmpty()) {
            viewModelScope.launch {
                routingRepository.saveRules(result.rules)
            }
        }
        return result.rules.size
    }

    fun reorderRules(fromIndex: Int, toIndex: Int) {
        if (demoModeManager.isDemoMode.value) return
        viewModelScope.launch {
            val list = customRules.value.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices) {
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
                routingRepository.updateRulesOrder(list)
            }
        }
    }

    fun toggleAppSelection(packageName: String) {
        viewModelScope.launch {
            val currentSelected = settingsRepository.targetPackages.first().toMutableSet()
            if (currentSelected.contains(packageName)) {
                currentSelected.remove(packageName)
            } else {
                currentSelected.add(packageName)
            }
            settingsRepository.setTargetPackages(currentSelected)
            updateAppSelectionState(currentSelected)
        }
    }

    fun selectAllApps() {
        viewModelScope.launch {
            val allPackages = _installedApps.value.map { it.packageName }.toSet()
            settingsRepository.setTargetPackages(allPackages)
            updateAppSelectionState(allPackages)
        }
    }

    fun clearAllApps() {
        viewModelScope.launch {
            settingsRepository.setTargetPackages(emptySet())
            updateAppSelectionState(emptySet())
        }
    }

    fun invertAppsSelection() {
        viewModelScope.launch {
            val currentSelected = settingsRepository.targetPackages.first()
            val inverted = _installedApps.value.map { it.packageName }.filter { !currentSelected.contains(it) }.toSet()
            settingsRepository.setTargetPackages(inverted)
            updateAppSelectionState(inverted)
        }
    }

    val selectedPackageCount: StateFlow<Int> = settingsRepository.targetPackages
        .combine(_installedApps) { saved, _ -> saved.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    suspend fun applyMassPackageList(rawText: String, replaceExisting: Boolean = false): MassImportAppsResult {
        val installedNames = _installedApps.value.map { it.packageName }.toSet()
        val resolved = PackageNameParser.resolveAgainstInstalled(rawText, installedNames)
        if (resolved.isEmpty()) {
            val currentCount = settingsRepository.targetPackages.first().size
            return MassImportAppsResult(0, 0, currentCount, false)
        }
        val currentSelected = settingsRepository.targetPackages.first()
        val merged = if (replaceExisting) resolved.toSet() else (currentSelected + resolved)
        settingsRepository.setTargetPackages(merged)

        var switchedToBypass = false
        if (routingMode.value == AppRoutingMode.GLOBAL) {
            settingsRepository.setRoutingMode(AppRoutingMode.BYPASS_APPS)
            switchedToBypass = true
        }

        // Ensure imported exact packages that were not in the current list also remain visible if selected
        val existingSet = _installedApps.value.map { it.packageName }.toSet()
        val extraEntries = merged
            .filter { it !in existingSet && it != context.packageName }
            .map { pkg -> AppInfoItem(packageName = pkg, appName = pkg, icon = null, isSelected = true) }
        if (extraEntries.isNotEmpty()) {
            _installedApps.value = (_installedApps.value + extraEntries)
                .map { it.copy(isSelected = merged.contains(it.packageName)) }
                .sortedWith(compareByDescending<AppInfoItem> { it.isSelected }.thenBy { it.appName.lowercase() })
        } else {
            updateAppSelectionState(merged)
        }

        val matchedInstalled = resolved.count { it in installedNames }
        return MassImportAppsResult(
            importedCount = resolved.size,
            matchedInstalledCount = matchedInstalled,
            totalSelectedCount = merged.size,
            switchedToBypass = switchedToBypass
        )
    }

    suspend fun getExportedPackagesText(): String {
        return settingsRepository.targetPackages.first().sorted().joinToString("\n")
    }

    // Presets
    fun applyRuDirectPreset() {
        viewModelScope.launch {
            val current = customRules.value
            val presets = listOf(
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "ru", RuleAction.DIRECT, priority = current.size),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "su", RuleAction.DIRECT, priority = current.size + 1),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "xn--p1ai", RuleAction.DIRECT, priority = current.size + 2)
            )
            routingRepository.saveRules(presets)
        }
    }

    fun applySocialsProxyPreset() {
        viewModelScope.launch {
            val current = customRules.value
            val presets = listOf(
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "instagram.com", RuleAction.PROXY, priority = current.size),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "cdninstagram.com", RuleAction.PROXY, priority = current.size + 1),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "twitter.com", RuleAction.PROXY, priority = current.size + 2),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "x.com", RuleAction.PROXY, priority = current.size + 3),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_SUFFIX, "facebook.com", RuleAction.PROXY, priority = current.size + 4)
            )
            routingRepository.saveRules(presets)
        }
    }

    fun applyAdBlockPreset() {
        viewModelScope.launch {
            val current = customRules.value
            val presets = listOf(
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_KEYWORD, "doubleclick", RuleAction.BLOCK, priority = current.size),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_KEYWORD, "adservice", RuleAction.BLOCK, priority = current.size + 1),
                RoutingRule(UUID.randomUUID().toString(), RuleType.DOMAIN_KEYWORD, "googleadservices", RuleAction.BLOCK, priority = current.size + 2)
            )
            routingRepository.saveRules(presets)
        }
    }

    fun clearAllRules() {
        viewModelScope.launch {
            for (rule in customRules.value) {
                routingRepository.deleteRule(rule.id)
            }
        }
    }

    // Route Trace Simulator
    fun traceRoute(input: String) {
        val target = input.trim().lowercase()
        if (target.isEmpty()) {
            _domainTraceResult.value = null
            return
        }

        val rules = customRules.value.sortedBy { it.priority }
        for (rule in rules) {
            if (!rule.isEnabled) continue
            val rVal = rule.value.lowercase()
            val matches = when (rule.type) {
                RuleType.DOMAIN -> target == rVal
                RuleType.DOMAIN_SUFFIX -> target == rVal || target.endsWith(".$rVal")
                RuleType.DOMAIN_KEYWORD -> target.contains(rVal)
                RuleType.DOMAIN_REGEX -> try { Regex(rule.value).containsMatchIn(target) } catch (e: Exception) { false }
                RuleType.IP_CIDR -> target == rVal || target.startsWith(rVal.substringBefore("/"))
                RuleType.PACKAGE_NAME -> target == rVal
                else -> false
            }

            if (matches) {
                val outboundName = when (rule.action) {
                    RuleAction.PROXY -> "select (Proxy Tunnel)"
                    RuleAction.DIRECT -> "direct (Direct Bypass)"
                    RuleAction.BLOCK -> "block (Blackhole / Dropped)"
                }
                _domainTraceResult.value = RouteTraceOutput(
                    matchedRule = rule,
                    outbound = outboundName,
                    explanation = "Matched Rule #${rule.priority + 1} [${rule.type}] \"${rule.value}\""
                )
                return
            }
        }

        _domainTraceResult.value = RouteTraceOutput(
            matchedRule = null,
            outbound = "select (Proxy Tunnel)",
            explanation = "No user rules matched. Evaluated default final outbound."
        )
    }

    fun clearTraceResult() {
        _domainTraceResult.value = null
    }

    private fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingApps.value = true
            try {
                val pm = context.packageManager
                val selectedPackages = try {
                    settingsRepository.targetPackages.first()
                } catch (_: Exception) {
                    emptySet()
                }

                // Collect launcher apps first for clean user-facing labels
                val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val launcherMap = linkedMapOf<String, String>()
                try {
                    for (ri in pm.queryIntentActivities(launcherIntent, 0)) {
                        val pkg = ri.activityInfo?.packageName ?: continue
                        if (pkg == context.packageName) continue
                        val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                        launcherMap.putIfAbsent(pkg, label)
                    }
                } catch (_: Exception) {}

                // Also include installed user apps & selected system packages so imports like ru.yandex.* always match
                val allAppsMap = LinkedHashMap<String, AppInfoItem>()
                for ((pkg, label) in launcherMap) {
                    allAppsMap[pkg] = AppInfoItem(
                        packageName = pkg,
                        appName = label,
                        icon = null,
                        isSelected = selectedPackages.contains(pkg)
                    )
                }
                try {
                    val installed = pm.getInstalledApplications(0)
                    for (appInfo in installed) {
                        val pkg = appInfo.packageName ?: continue
                        if (pkg == context.packageName || allAppsMap.containsKey(pkg)) continue
                        val isSystem = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                        val isUpdatedSystem = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                        if (!isSystem || isUpdatedSystem || selectedPackages.contains(pkg)) {
                            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
                            allAppsMap[pkg] = AppInfoItem(
                                packageName = pkg,
                                appName = label,
                                icon = null,
                                isSelected = selectedPackages.contains(pkg)
                            )
                        }
                    }
                } catch (_: Exception) {}

                // Keep any saved packages that are not currently installed visible as selected
                for (pkg in selectedPackages) {
                    if (pkg != context.packageName && !allAppsMap.containsKey(pkg)) {
                        allAppsMap[pkg] = AppInfoItem(
                            packageName = pkg,
                            appName = pkg,
                            icon = null,
                            isSelected = true
                        )
                    }
                }

                val apps = allAppsMap.values.sortedWith(
                    compareByDescending<AppInfoItem> { it.isSelected }
                        .thenBy { it.appName.lowercase() }
                )

                withContext(Dispatchers.Main) {
                    _installedApps.value = apps
                }
            } catch (e: Exception) {
                android.util.Log.e("RoutingViewModel", "Failed to load installed apps: ${e.message}", e)
            } finally {
                _isLoadingApps.value = false
            }
        }
    }

    private fun updateAppSelectionState(selectedPackages: Set<String>) {
        _installedApps.value = _installedApps.value.map { item ->
            item.copy(isSelected = selectedPackages.contains(item.packageName))
        }
    }
}
