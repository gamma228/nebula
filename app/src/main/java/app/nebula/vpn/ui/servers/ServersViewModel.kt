package app.nebula.vpn.ui.servers

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nebula.vpn.R
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.parser.LinkParser
import app.nebula.vpn.core.parser.SubscriptionDecoder
import app.nebula.vpn.core.proxy.BatchTestProgress
import app.nebula.vpn.core.proxy.LatencyTester
import app.nebula.vpn.core.proxy.PingTester
import app.nebula.vpn.core.proxy.PingType
import app.nebula.vpn.core.proxy.ProbeMethod
import app.nebula.vpn.core.proxy.ServerTestState
import app.nebula.vpn.data.database.entity.SubscriptionEntity
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.SubscriptionRepository
import app.nebula.vpn.data.repository.VpnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ServersViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val settingsRepository: SettingsRepository,
    private val vpnRepository: VpnRepository,
    private val pingTester: PingTester,
    private val latencyTester: LatencyTester,
    private val demoModeManager: DemoModeManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedProtocolFilter = MutableStateFlow<String?>(null)
    val selectedProtocolFilter: StateFlow<String?> = _selectedProtocolFilter.asStateFlow()

    private val _filterFavoriteOnly = MutableStateFlow(false)
    val filterFavoriteOnly: StateFlow<Boolean> = _filterFavoriteOnly.asStateFlow()

    private val _sortByPing = MutableStateFlow(false)
    val sortByPing: StateFlow<Boolean> = _sortByPing.asStateFlow()

    val latencyProgress: StateFlow<BatchTestProgress> = latencyTester.progress

    val isPinging: StateFlow<Boolean> = latencyProgress.map { it.isRunning }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    private val _isPingingAll = MutableStateFlow(false)
    val isPingingAll: StateFlow<Boolean> = _isPingingAll.asStateFlow()

    private val _pingingSubscriptionId = MutableStateFlow<String?>(null)
    val pingingSubscriptionId: StateFlow<String?> = _pingingSubscriptionId.asStateFlow()

    private val _pingingProfileId = MutableStateFlow<String?>(null)
    val pingingProfileId: StateFlow<String?> = _pingingProfileId.asStateFlow()

    private val _livePingResults = MutableStateFlow<Map<String, Long>>(emptyMap())
    val livePingResults: StateFlow<Map<String, Long>> = _livePingResults.asStateFlow()

    val pingProgress: StateFlow<Float> = latencyProgress.map { prog ->
        if (prog.total > 0) prog.completed.toFloat() / prog.total.toFloat() else 0f
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)

    private val _probeMethod = MutableStateFlow(ProbeMethod.TCP_HANDSHAKE)
    val probeMethod: StateFlow<ProbeMethod> = _probeMethod.asStateFlow()

    fun setProbeMethod(method: ProbeMethod) {
        _probeMethod.value = method
    }

    private val _activePingType = MutableStateFlow(PingType.TCP)
    val activePingType: StateFlow<PingType> = _activePingType.asStateFlow()

    val pingMode: StateFlow<String> = settingsRepository.pingMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "TCP"
    )

    init {
        viewModelScope.launch {
            settingsRepository.pingMode.collect { mode ->
                _probeMethod.value = when (mode.uppercase()) {
                    "HTTP" -> ProbeMethod.HTTP_GET
                    "TLS" -> ProbeMethod.TLS_HANDSHAKE
                    else -> ProbeMethod.TCP_HANDSHAKE
                }
            }
        }
        viewModelScope.launch {
            var wasRunning = false
            latencyTester.progress.collect { progress ->
                if (wasRunning && !progress.isRunning) {
                    val finalPings = mutableMapOf<String, Long>()
                    progress.currentServerStates.forEach { (id, state) ->
                        when (state) {
                            is ServerTestState.Ok -> finalPings[id] = state.latencyMs
                            is ServerTestState.Timeout -> finalPings[id] = -1L
                            is ServerTestState.Error -> finalPings[id] = -1L
                            else -> {}
                        }
                    }
                    if (finalPings.isNotEmpty()) {
                        _livePingResults.value = _livePingResults.value + finalPings
                        profileRepository.updatePingsBatch(finalPings)
                    }
                    _isPingingAll.value = false
                    _pingingSubscriptionId.value = null
                    _pingingProfileId.value = null
                }
                wasRunning = progress.isRunning
            }
        }
    }

    sealed interface ServerStatusNotice {
        data class Res(val resId: Int, val arg: Any? = null) : ServerStatusNotice
        data class SubError(val error: Throwable) : ServerStatusNotice
        data class Raw(val message: String) : ServerStatusNotice
    }

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.scenario,
        _isImporting
    ) { isDemo, scen, realImporting ->
        if (isDemo && scen == DemoScenario.LOADING) true else realImporting
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _statusNotice = MutableStateFlow<ServerStatusNotice?>(null)
    val statusNotice: StateFlow<ServerStatusNotice?> = _statusNotice.asStateFlow()

    val isDemoMode: StateFlow<Boolean> = demoModeManager.isDemoMode
    val demoScenario: StateFlow<DemoScenario> = demoModeManager.scenario

    private val _multiSelectedIds = MutableStateFlow<Set<String>>(emptySet())
    val multiSelectedIds: StateFlow<Set<String>> = _multiSelectedIds.asStateFlow()

    val selectedProfileId: StateFlow<String?> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.selectedProfileId,
        settingsRepository.selectedProfileId
    ) { isDemo, demoId, realId ->
        if (isDemo) demoId else realId
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val subscriptions: StateFlow<List<SubscriptionEntity>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.subscriptions,
        subscriptionRepository.allSubscriptions
    ) { isDemo, demoSubs, realSubs ->
        if (isDemo) demoSubs else realSubs
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allProfiles: StateFlow<List<ProxyProfile>> = combine(
        demoModeManager.isDemoMode,
        demoModeManager.profiles,
        profileRepository.allProfiles
    ) { isDemo, demoList, realList ->
        if (isDemo) demoList else realList
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private data class FilterParams(
        val query: String,
        val protocol: String?,
        val favOnly: Boolean,
        val sortPing: Boolean
    )

    private val profilesWithLivePing: Flow<List<ProxyProfile>> = combine(
        allProfiles,
        _livePingResults
    ) { all, livePings ->
        all.map { p ->
            val live = livePings[p.id]
            if (live != null) p.copy(lastPingMs = live) else p
        }
    }

    private val filterParams: Flow<FilterParams> = combine(
        _searchQuery,
        _selectedProtocolFilter,
        _filterFavoriteOnly,
        _sortByPing
    ) { query, protocol, favOnly, sortPing ->
        FilterParams(query, protocol, favOnly, sortPing)
    }

    val filteredProfiles: StateFlow<List<ProxyProfile>> = combine(
        profilesWithLivePing,
        filterParams
    ) { profiles, filter ->
        val terms = filter.query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val filtered = profiles.filter { profile ->
            val matchesQuery = terms.all { term ->
                profile.name.contains(term, ignoreCase = true) ||
                    profile.server.contains(term, ignoreCase = true) ||
                    profile.protocol.name.contains(term, ignoreCase = true)
            }
            val matchesProto = filter.protocol == null || profile.protocol.name.equals(filter.protocol, ignoreCase = true)
            val matchesFav = !filter.favOnly || profile.isFavorite
            matchesQuery && matchesProto && matchesFav
        }
        if (filter.sortPing) {
            filtered.sortedWith(
                compareBy(
                    { (it.lastPingMs ?: 0L) <= 0L },
                    { it.lastPingMs ?: Long.MAX_VALUE }
                )
            )
        } else {
            filtered
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun pingAllProfiles() {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.simulatePingInDemo()
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_ping_done_toast, allProfiles.value.size)
            return
        }
        if (latencyProgress.value.isRunning) return
        val profiles = allProfiles.value
        if (profiles.isEmpty()) return
        _isPingingAll.value = true
        viewModelScope.launch {
            try {
                latencyTester.testBatch(profiles, _probeMethod.value)
                _statusNotice.value = ServerStatusNotice.Res(R.string.servers_ping_done_toast, profiles.size)
            } finally {
                _isPingingAll.value = false
            }
        }
    }

    fun pingSubscriptionProfiles(subscriptionId: String) {
        if (demoModeManager.isDemoMode.value) {
            val ids = allProfiles.value.filter { it.subscriptionId == subscriptionId }.map { it.id }.toSet()
            demoModeManager.simulatePingInDemo(ids)
            return
        }
        if (latencyProgress.value.isRunning) return
        val subsProfiles = allProfiles.value.filter { it.subscriptionId == subscriptionId }
        if (subsProfiles.isEmpty()) return
        _pingingSubscriptionId.value = subscriptionId
        viewModelScope.launch {
            try {
                latencyTester.testBatch(subsProfiles, _probeMethod.value)
                _statusNotice.value = ServerStatusNotice.Res(R.string.servers_ping_done_toast, subsProfiles.size)
            } finally {
                _pingingSubscriptionId.value = null
            }
        }
    }

    fun pingSingleProfile(profileId: String) {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.simulatePingInDemo(setOf(profileId))
            return
        }
        if (latencyProgress.value.isRunning) return
        val profile = allProfiles.value.firstOrNull { it.id == profileId } ?: return
        _pingingProfileId.value = profileId
        viewModelScope.launch {
            try {
                latencyTester.testBatch(listOf(profile), _probeMethod.value)
            } finally {
                _pingingProfileId.value = null
            }
        }
    }

    fun cancelPing() {
        latencyTester.cancel()
        _isPingingAll.value = false
        _pingingSubscriptionId.value = null
        _pingingProfileId.value = null
    }

    fun toggleSortByPing() {
        _sortByPing.value = !_sortByPing.value
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun setProtocolFilter(protocol: String?) {
        _selectedProtocolFilter.value = protocol
    }

    fun toggleFavoriteFilter() {
        _filterFavoriteOnly.value = !_filterFavoriteOnly.value
    }

    fun selectProfile(id: String) {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.selectProfileInDemo(id)
            return
        }
        viewModelScope.launch {
            settingsRepository.setSelectedProfileId(id)
            if (vpnRepository.connectionState.value is app.nebula.vpn.core.model.ConnectionState.Connected) {
                vpnRepository.switchProfile(id)
            }
        }
    }

    fun toggleFavorite(id: String) {
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.toggleFavoriteInDemo(id)
            return
        }
        viewModelScope.launch {
            profileRepository.toggleFavorite(id)
        }
    }

    fun toggleMultiSelect(id: String) {
        val current = _multiSelectedIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _multiSelectedIds.value = current
    }

    fun clearMultiSelect() {
        _multiSelectedIds.value = emptySet()
    }

    fun deleteMultiSelected() {
        val selected = _multiSelectedIds.value
        if (selected.isEmpty()) return
        if (demoModeManager.isDemoMode.value) {
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_demo_no_edit)
            return
        }
        viewModelScope.launch {
            selected.forEach { profileRepository.deleteProfile(it) }
            clearMultiSelect()
        }
    }

    fun pingMultiSelected() {
        val selected = _multiSelectedIds.value
        if (selected.isEmpty()) return
        if (demoModeManager.isDemoMode.value) {
            demoModeManager.simulatePingInDemo(selected)
            clearMultiSelect()
            return
        }
        if (latencyProgress.value.isRunning) return
        val targets = allProfiles.value.filter { it.id in selected }
        if (targets.isEmpty()) return
        _isPingingAll.value = true
        viewModelScope.launch {
            try {
                latencyTester.testBatch(targets, _probeMethod.value)
                _statusNotice.value = ServerStatusNotice.Res(R.string.servers_ping_done_toast, targets.size)
            } finally {
                _isPingingAll.value = false
                clearMultiSelect()
            }
        }
    }

    fun deleteProfile(id: String) {
        if (demoModeManager.isDemoMode.value) {
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_demo_no_edit)
            return
        }
        viewModelScope.launch {
            profileRepository.deleteProfile(id)
        }
    }

    fun deleteSubscription(id: String) {
        if (demoModeManager.isDemoMode.value) {
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_demo_no_edit)
            return
        }
        viewModelScope.launch {
            subscriptionRepository.deleteSubscription(id)
        }
    }

    fun refreshSubscription(id: String) {
        if (demoModeManager.isDemoMode.value) {
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_sub_updated_toast)
            return
        }
        viewModelScope.launch {
            _isImporting.value = true
            val result = subscriptionRepository.refreshSubscription(id)
            _isImporting.value = false
            _statusNotice.value = when (result) {
                is Result.Success -> ServerStatusNotice.Res(R.string.servers_sub_updated_toast)
                is Result.Error -> ServerStatusNotice.SubError(result.exception)
            }
        }
    }

    fun refreshAllSubscriptions() {
        if (demoModeManager.isDemoMode.value) {
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_all_subs_updated_toast)
            return
        }
        viewModelScope.launch {
            _isImporting.value = true
            val subs = subscriptions.value
            for (sub in subs) {
                subscriptionRepository.refreshSubscription(sub.id)
            }
            _isImporting.value = false
            _statusNotice.value = ServerStatusNotice.Res(R.string.servers_all_subs_updated_toast)
        }
    }

    fun clearStatusNotice() {
        _statusNotice.value = null
    }

    fun importContent(
        raw: String,
        uiContext: Context,
        onComplete: (Boolean, String) -> Unit
    ) {
        if (demoModeManager.isDemoMode.value) {
            onComplete(false, uiContext.getString(R.string.servers_demo_no_edit))
            return
        }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            onComplete(false, uiContext.getString(R.string.servers_empty_input_err))
            return
        }

        viewModelScope.launch {
            _isImporting.value = true

            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                when (val result = subscriptionRepository.addSubscription(trimmed)) {
                    is Result.Success -> {
                        _isImporting.value = false
                        onComplete(true, uiContext.getString(R.string.import_subscription_added, result.data.title))
                    }
                    is Result.Error -> {
                        _isImporting.value = false
                        onComplete(false, SubscriptionErrorFormatter.formatError(uiContext, result.exception))
                    }
                }
                return@launch
            }

            val singleParsed = LinkParser.parse(trimmed)
            if (singleParsed is Result.Success) {
                profileRepository.saveProfile(singleParsed.data)
                settingsRepository.setSelectedProfileId(singleParsed.data.id)
                _isImporting.value = false
                onComplete(true, uiContext.getString(R.string.servers_single_added_toast, singleParsed.data.name))
                return@launch
            }

            when (val subResult = SubscriptionDecoder.decode(trimmed)) {
                is Result.Success -> {
                    profileRepository.saveProfiles(subResult.data.profiles)
                    if (subResult.data.profiles.isNotEmpty()) {
                        settingsRepository.setSelectedProfileId(subResult.data.profiles.first().id)
                    }
                    _isImporting.value = false
                    onComplete(true, uiContext.getString(R.string.servers_batch_added_toast, subResult.data.profiles.size))
                }
                is Result.Error -> {
                    _isImporting.value = false
                    onComplete(false, uiContext.getString(R.string.servers_unrecognized_err))
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelPing()
    }
}
