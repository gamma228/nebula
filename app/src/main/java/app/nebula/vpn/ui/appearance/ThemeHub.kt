package app.nebula.vpn.ui.appearance

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import app.nebula.vpn.R
import app.nebula.vpn.core.catalog.CloudThemeItem
import app.nebula.vpn.core.model.*
import java.util.Locale
import app.nebula.vpn.core.theme.ThemeExchange
import app.nebula.vpn.ui.components.*
import app.nebula.vpn.ui.home.RuleLinks
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.theme.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json

@Composable
internal fun ThemeHub(vm: AppearanceViewModel, shared: android.net.Uri?, consume: () -> Unit, exit: () -> Unit) {
    var studio by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("") }
    val library = buttonLibrary()
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        if (studio || shared != null) {
            ButtonStudio(library, selected, shared, { studio = true; consume() }) {
                studio = false
                selected = ""
                consume()
            }
        } else holder.SaveableStateProvider("hub") {
            HubContent(vm, library, { selected = it; studio = true }, exit)
        }
    }
}

@Composable
private fun HubContent(vm: AppearanceViewModel, library: StudioLibrary, buttons: (String) -> Unit, exit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active by vm.activeTheme.collectAsState()
    val saved by vm.savedThemes.collectAsState()
    val appContext = context.applicationContext
    val langCode = remember { Locale.getDefault().language.lowercase() }
    val cloudManifest by CloudCatalogStore.manifest.collectAsState()
    val cloudLoading by CloudCatalogStore.isLoading.collectAsState()
    val cloudDownloading by CloudCatalogStore.downloading.collectAsState()
    var stars by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(appContext) {
        stars = withContext(Dispatchers.IO) {
            appContext.getSharedPreferences("design", 0).getStringSet("stars", emptySet()).orEmpty().toSet()
        }
        CloudCatalogStore.ensureLoaded(appContext)
    }
    fun toggleStar(id: String) {
        val next = if (id in stars) stars - id else stars + id
        stars = next
        scope.launch(Dispatchers.IO) {
            appContext.getSharedPreferences("design", 0).edit().putStringSet("stars", next).apply()
        }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editor by rememberSaveable { mutableIntStateOf(0) }
    var json by rememberSaveable { mutableStateOf<String?>(null) }
    var source by rememberSaveable { mutableStateOf(false) }
    var full by rememberSaveable { mutableStateOf(false) }
    var folded by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var online by rememberSaveable { mutableStateOf(true) }
    var code by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val draft = remember(json) { json?.let { Json.decodeFromString(ThemeConfig.serializer(), it) } }
    val theme = draft ?: active
    val failed = stringResource(R.string.design_failed)
    val newName = stringResource(R.string.design_new)
    fun fail() = Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
    fun update(t: ThemeConfig) { json = Json.encodeToString(ThemeConfig.serializer(), t) }
    fun begin(t: ThemeConfig, page: Int = 0, imported: Boolean = false, edit: Boolean = false) {
        selected = t.presetId.takeIf { id -> edit && saved.any { it.presetId == id } }
        source = imported
        editor = page
        folded = false
        update(t)
    }
    fun back() {
        when {
            full -> full = false
            advanced -> advanced = false
            draft != null -> if (!saving) json = null
            else -> exit()
        }
    }
    BackHandler { back() }
    if (advanced) {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = ::back) { Text(stringResource(R.string.design_title)) }
            AppearanceScreen(vm, Modifier.weight(1f))
        }
        return
    }
    val risk by vm.pendingRiskyTheme.collectAsState()
    if (risk != null) AlertDialog(onDismissRequest = vm::revertRiskyTheme,
        title = { Text(stringResource(R.string.design_keep) + " · " + vm.revertCountdown.collectAsState().value) },
        confirmButton = { TextButton(onClick = vm::confirmRiskyTheme) { Text(stringResource(R.string.design_yes)) } },
        dismissButton = { TextButton(onClick = vm::revertRiskyTheme) { Text(stringResource(R.string.common_cancel)) } })
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { readDesign(context, uri, ThemeExchange.LIMIT).decodeToString(throwOnInvalidSequence = true) }
                .onSuccess { code = it }.onFailure { fail() }
        }
    }
    var export by rememberSaveable { mutableStateOf("") }
    val write = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching { withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(export.toByteArray()) }
            } }.onFailure { fail() }
        }
    }
    code?.let { input ->
        AlertDialog(onDismissRequest = { code = null }, title = { Text(stringResource(R.string.design_import)) },
            text = { Column {
                OutlinedTextField(input, { code = it.take(ThemeExchange.LIMIT) }, label = { Text("JSON") }, maxLines = 5)
                TextButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Text(stringResource(R.string.design_file))
                }
            } }, confirmButton = { TextButton(onClick = {
                runCatching { ThemeExchange.decode(input, active) }.onSuccess {
                    begin(it.copy(presetId = "import_preview"), imported = true); code = null
                }.onFailure { fail() }
            }) { Text(stringResource(R.string.design_view)) } })
    }
    if (full) {
        Box(Modifier.fillMaxSize()) {
            DesignPreview(if (draft == null) LocalThemeConfig.current else theme, online, true, true) { online = !online }
            FilledTonalButton(onClick = ::back, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Text(stringResource(R.string.design_close))
            }
        }
        return
    }
    val c = NebulaTheme.colors
    Column(Modifier.fillMaxSize().background(c.background).imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_cancel)) }
            Text(stringResource(if (draft == null) R.string.design_title else R.string.design_builder),
                modifier = Modifier.weight(1f), style = NebulaTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (draft == null) IconButton(onClick = { begin(active.copy(name = newName)) }) {
                Icon(Icons.Default.Add, newName)
            } else Button(enabled = draft.name.isNotBlank() && !saving, onClick = {
                saving = true
                vm.saveDesign(draft, source, selected) { ok ->
                    saving = false
                    if (ok) { json = null; tab = 1 } else fail()
                }
            }) { Text(stringResource(R.string.design_save)) }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val small = maxHeight < 420.dp
            Column {
                if (!folded && !small) Box(Modifier.fillMaxWidth().height(minOf(220.dp, this@BoxWithConstraints.maxHeight * .31f))
                    .clip(Polaris.panel).border(1.dp, c.borderSubtle, Polaris.panel)) {
                    if (draft == null && tab == 2) DayNightPreview(theme, online)
                    else DesignPreview(if (draft == null) LocalThemeConfig.current else theme, online, false, risk == null && code == null) { online = !online }
                    if (draft != null || tab != 2) Box(Modifier.matchParentSize().clickable { full = true })
                    if (draft != null || tab != 2) FilledTonalIconButton(onClick = { online = !online }, modifier = Modifier.align(Alignment.BottomEnd)) {
                        Icon(Icons.Default.PowerSettingsNew, stringResource(R.string.design_test))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { full = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Fullscreen, null)
                        Text(stringResource(R.string.design_view))
                    }
                    if (!small) IconButton(onClick = { folded = !folded }) {
                        Icon(if (folded) Icons.Default.ExpandMore else Icons.Default.ExpandLess, stringResource(R.string.design_fold))
                    }
                }
                if (draft == null) {
                    DesignTabs(labelsFor(R.array.design_tabs), tab) { tab = it }
                    key(tab) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (tab == 0) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Shortcut(stringResource(R.string.design_buttons), if (library.active.face == Face.THEME) styles()[active.connectControlStyle.ordinal]
                                        else library.active.name.ifBlank { labelsFor(R.array.button_faces)[library.active.face.ordinal] }) {
                                        buttons("")
                                    }
                                    Shortcut(stringResource(R.string.design_custom), stringResource(R.string.design_builder)) {
                                        begin(active.copy(name = newName))
                                    }
                                }
                                Catalogue(
                                    builtins = vm.builtinPresets,
                                    saved = saved,
                                    cloudThemes = cloudManifest?.themes.orEmpty(),
                                    cloudLoading = cloudLoading,
                                    cloudDownloading = cloudDownloading,
                                    langCode = langCode,
                                    stars = stars,
                                    current = active,
                                    favorite = ::toggleStar,
                                    apply = { chosen ->
                                        vm.applyCatalogTheme(chosen)
                                    },
                                    edit = { begin(it, imported = it.presetId.startsWith("import_"), edit = true) },
                                    refreshCloud = { scope.launch { CloudCatalogStore.ensureLoaded(appContext, forceRefresh = true) } },
                                    downloadCloudTheme = { item ->
                                        val already = saved.firstOrNull { it.presetId == "cloud_${item.id}" }
                                        if (already != null) {
                                            vm.applyCatalogTheme(already)
                                        } else {
                                            scope.launch {
                                                CloudCatalogStore.downloadAndDecodeTheme(item, active, langCode).fold(
                                                    onSuccess = { downloaded -> vm.saveAndApplyCloudTheme(downloaded) },
                                                    onFailure = { fail() }
                                                )
                                            }
                                        }
                                    }
                                )
                            } else if (tab == 1) {
                                Button(onClick = { begin(active.copy(name = newName)) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("+  " + newName + "  ·  GIF / MP4")
                                }
                                OutlinedButton(onClick = { code = "" }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.design_import))
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AssistChip(onClick = { buttons("") }, label = { Text(stringResource(R.string.design_buttons)) },
                                        leadingIcon = { Icon(Icons.Default.PowerSettingsNew, null) })
                                    library.saved.forEach { savedButton ->
                                        AssistChip(onClick = { buttons(savedButton.id) }, label = { Text(savedButton.name) },
                                            leadingIcon = { Icon(Icons.Default.AutoAwesome, null) })
                                    }
                                }
                                Text(stringResource(R.string.design_local), style = NebulaTheme.typography.bodySmall, color = c.textSecondary)
                                (listOf(active) + saved.filter { it.presetId != active.presetId }).forEach { t ->
                                    Column(Modifier.fillMaxWidth().clip(Polaris.panel).background(c.surface).padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(t.name, Modifier.weight(1f), style = NebulaTheme.typography.titleMedium)
                                            IconToggleButton(t.presetId in stars, { toggleStar(t.presetId) }) {
                                                Icon(if (t.presetId in stars) Icons.Default.Star else Icons.Default.StarBorder,
                                                    labelsFor(R.array.design_filters)[1], tint = c.primary)
                                            }
                                        }
                                        Text(styles()[t.connectControlStyle.ordinal], color = c.textSecondary)
                                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                                            TextButton(onClick = { begin(t, imported = t.presetId.startsWith("import_"), edit = true) }) { Text(stringResource(R.string.design_edit)) }
                                            TextButton(onClick = {
                                                val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                                                    .putExtra(Intent.EXTRA_TEXT, ThemeExchange.encode(t))
                                                context.startActivity(Intent.createChooser(intent, t.name))
                                            }) { Text(stringResource(R.string.design_share)) }
                                            TextButton(onClick = { export = ThemeExchange.encode(t); write.launch("Nebula.json") }) { Text("JSON ↓") }
                                        }
                                    }
                                }
                            } else {
                                InterfaceControls(active, vm)
                                SwitchLine(stringResource(R.string.design_lite), active.liteUiMode, vm::setLiteUiMode)
                                SwitchLine(stringResource(R.string.design_haptic), active.hapticFeedbackEnabled, vm::setHapticFeedback)
                                OutlinedButton(onClick = { advanced = true }) { Text(stringResource(R.string.design_more)) }
                                DesignStorage(vm)
                            }
                        }
                    }
                } else {
                    DesignTabs(labelsFor(R.array.design_editor), editor) { editor = it }
                    key(editor) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(draft.name, { update(draft.copy(name = it.take(40))) },
                                label = { Text(stringResource(R.string.design_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            DesignFields(draft, editor, vm.supportsDynamicColor, ::update, ::fail)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun labelsFor(id: Int) = androidx.compose.ui.res.stringArrayResource(id).toList()

@Composable
private fun styles() = labelsFor(R.array.design_styles)

@Composable
internal fun DesignTabs(labels: List<String>, index: Int, change: (Int) -> Unit) {
    val c = NebulaTheme.colors
    Row(Modifier.fillMaxWidth().clip(Polaris.inset).background(c.surface).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            Box(Modifier.weight(1f).clip(Polaris.inset).background(if (i == index) c.primary else Color.Transparent)
                .clickable { change(i) }.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                Text(label, style = NebulaTheme.typography.labelLarge, color = if (i == index) Polaris.onAccent(c.primary) else c.textSecondary)
            }
        }
    }
}

@Composable
private fun RowScope.Shortcut(title: String, subtitle: String, click: () -> Unit) {
    val c = NebulaTheme.colors
    Column(Modifier.weight(1f).clip(Polaris.panel).background(c.surface).clickable(onClick = click).padding(16.dp)) {
        Text(title, style = NebulaTheme.typography.titleSmall)
        Text(subtitle, style = NebulaTheme.typography.bodySmall, color = c.primary)
    }
}

@Composable
internal fun SwitchLine(title: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, change)
    }
}

internal fun ThemeConfig.visible(key: String) = homeModuleVisibility[key] ?: when (key) {
    "FOLDERS", "SELECTORS" -> isHomeModuleVisible("QUICK_ACTIONS")
    "TELEMETRY_HEADER" -> isHomeModuleVisible(key)
    else -> true
}

@Composable
internal fun DesignPreview(t: ThemeConfig, online: Boolean, full: Boolean, active: Boolean, power: () -> Unit) {
    val state = remember(online) { if (online) ConnectionState.Connected("Nebula") else ConnectionState.Disconnected }
    val phase = Phase.of(state)
    val motion = active && canAnimate()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = if (full) 1f else (maxHeight.value / 568f).coerceIn(.22f, .46f)
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, if (full) density.fontScale else 1f)) {
            NebulaTheme(t) {
                val c = NebulaTheme.colors
                val quiet = !motion || !canAnimate()
                val action = stringResource(if (online) R.string.action_disconnect else R.string.action_connect)
                Box(Modifier.fillMaxSize().background(c.background)) {
                    ThemeBackdrop(t, phase, motion, t.backgroundType == BackgroundType.USER_IMAGE)
                    Column(Modifier.align(Alignment.TopCenter).widthIn(max = 410.dp).fillMaxHeight().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (full) 12.dp else 4.dp)) {
                            PhoneBrand("", c.primary, null, {})
                            TimerStatus(if (online) 1546 else 0, stringResource(if (online) R.string.state_connected else R.string.state_disconnected),
                                phase, quiet, !full, t.visible("TIMER"), t.visible("STATUS"),
                                t.connectedStatusHex?.let { parseColor(it, c.connConnected) } ?: c.connConnected)
                            val button = buttonLibrary().active
                            if (button.face != Face.THEME)
                                StudioControl(button, state, action, if (online) Icons.Default.VerifiedUser else Icons.Default.PowerSettingsNew,
                                    quiet, !full, power)
                            else if (t.connectControlStyle == ConnectControlStyle.CLASSIC_ORB && t.direction == DesignDirection.AURORA_GLASS)
                                OrbitControl(state, action, if (online) Icons.Default.VerifiedUser else Icons.Default.PowerSettingsNew,
                                    power, quiet, !full, t.connectControlScale, t.connectControlGlowIntensity, t.connectAnimationSpeed)
                            else NebulaConnectControl(state, power, actionLabel = action)
                            if (t.visible("TELEMETRY_HEADER")) RateSummary(if (online) TrafficStats(364068, 12582912, 0, 0) else TrafficStats(),
                                stringResource(R.string.phone_traffic), stringResource(R.string.phone_down), stringResource(R.string.phone_up), false) {}
                        }
                        if (t.visible("SELECTORS") || t.visible("FOLDERS")) RuleLinks(2, {}, {}, t.visible("SELECTORS"), t.visible("FOLDERS"))
                        if (t.isHomeModuleVisible("SERVER_CARD")) ServerDock("Amsterdam", "VLESS · Reality", "🇳🇱", 38, true, false,
                            stringResource(R.string.phone_ms), "Nebula", "Ping", "Star", {}, {}, {}, true)
                    }
                }
            }
        }
    }
}

@Composable
private fun Catalogue(
    builtins: List<ThemeConfig>,
    saved: List<ThemeConfig>,
    cloudThemes: List<CloudThemeItem>,
    cloudLoading: Boolean,
    cloudDownloading: Map<String, Float>,
    langCode: String,
    stars: Set<String>,
    current: ThemeConfig,
    favorite: (String) -> Unit,
    apply: (ThemeConfig) -> Unit,
    edit: (ThemeConfig) -> Unit,
    refreshCloud: () -> Unit,
    downloadCloudTheme: (CloudThemeItem) -> Unit
) {
    val c = NebulaTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val filters = labelsFor(R.array.design_filters)
    val names = labelsFor(R.array.design_backgrounds)
    val presets = remember(builtins) {
        listOf(
            ThemeConfig(name = "Polaris", presetId = "polaris", scenery = Scenery.FLOW),
            ThemeConfig(name = "Eclipse", presetId = "eclipse", primaryColorHex = "#AD91FF", accentColorHex = "#5984FF", scenery = Scenery.SPACE),
            ThemeConfig(name = "Monolith", presetId = "monolith", primaryColorHex = "#E8E9ED", scenery = Scenery.SILK,
                connectControlStyle = ConnectControlStyle.SQUIRCLE)
        ) + builtins.mapIndexed { i, t ->
            t.copy(scenery = when (t.presetId) {
                "aurora_glass" -> Scenery.FLOW
                "clean_mono" -> Scenery.GRADIENT
                "soft_material" -> Scenery.MESH
                "emerald_cyber" -> Scenery.FLOW
                "oled_crimson" -> Scenery.GLOW
                "cyber_violet" -> Scenery.SPACE
                "monochrome" -> Scenery.SILK
                "nord_frost" -> Scenery.SNOW
                "solarized_amber" -> Scenery.GRADIENT
                "sunset_blaze" -> Scenery.MESH
                "sakura_blossom" -> Scenery.SAKURA
                "deep_ocean" -> Scenery.SILK
                "forest_moss" -> Scenery.GLOW
                "matrix_terminal" -> Scenery.MATRIX
                "midnight_gold" -> Scenery.SPACE
                else -> Scenery.entries[i % 9]
            })
        }
    }
    val savedIds = remember(saved) { saved.map { it.presetId }.toSet() }
    val list = (presets + saved).filter {
        (it.name.contains(query.trim(), true) || names[it.scenery.ordinal].contains(query.trim(), true)) && when (filter) {
            1 -> it.presetId in stars
            2 -> it.presetId.startsWith("import_") || it.presetId.startsWith("cloud_")
            3 -> it.mode == ThemeMode.AMOLED
            4 -> it.mode == ThemeMode.LIGHT
            5 -> it.scenery in listOf(Scenery.SAKURA, Scenery.SNOW, Scenery.SPACE)
            else -> true
        }
    }
    val filteredCloud = cloudThemes.filter { item ->
        val cloudId = "cloud_${item.id}"
        if (cloudId in savedIds && filter == 2) return@filter false // Already shown in local saved list under "Downloaded"
        val scenery = runCatching { Scenery.valueOf(item.scenery) }.getOrDefault(Scenery.FLOW)
        val mode = runCatching { ThemeMode.valueOf(item.mode) }.getOrDefault(ThemeMode.DARK)
        val title = item.localizedTitle(langCode)
        val sub = item.localizedSubtitle(langCode)
        val matchesQuery = query.isBlank() || title.contains(query.trim(), true) || sub.contains(query.trim(), true) ||
            names[scenery.ordinal].contains(query.trim(), true)
        matchesQuery && when (filter) {
            1 -> cloudId in stars
            2 -> false
            3 -> mode == ThemeMode.AMOLED
            4 -> mode == ThemeMode.LIGHT
            5 -> scenery in listOf(Scenery.SAKURA, Scenery.SNOW, Scenery.SPACE)
            else -> true
        }
    }
    OutlinedTextField(query, { query = it }, leadingIcon = { Icon(Icons.Default.Search, null) },
        placeholder = { Text(stringResource(R.string.design_search)) }, singleLine = true,
        shape = Polaris.panel, modifier = Modifier.fillMaxWidth())
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filters.size) { i -> FilterChip(filter == i, { filter = i }, { Text(filters[i]) }) }
    }
    if (filter != 2) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CloudDownload, null, tint = c.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.design_cloud_title), style = NebulaTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = refreshCloud, enabled = !cloudLoading, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Refresh, stringResource(R.string.design_cloud_refresh), tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (cloudLoading && filteredCloud.isEmpty()) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if (filteredCloud.isNotEmpty()) {
            filteredCloud.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { item ->
                        val cloudId = "cloud_${item.id}"
                        val mode = runCatching { ThemeMode.valueOf(item.mode) }.getOrDefault(ThemeMode.DARK)
                        val scenery = runCatching { Scenery.valueOf(item.scenery) }.getOrDefault(Scenery.FLOW)
                        val base = if (mode == ThemeMode.LIGHT) Color(0xfff3f5fa) else parseColor(item.backgroundHex, Color(0xff070b12))
                        val color = parseColor(item.primaryHex, c.primary)
                        val accent = parseColor(item.accentHex, color)
                        val marked = cloudId in stars
                        val isSaved = cloudId in savedIds
                        val isActive = current.presetId == cloudId
                        val progress = cloudDownloading[cloudId]
                        Column(
                            Modifier.weight(1f)
                                .clip(Polaris.panel)
                                .background(c.surface)
                                .border(if (isActive) 2.dp else 1.dp, if (isActive) color else c.borderSubtle, Polaris.panel)
                                .clickable(enabled = progress == null) { downloadCloudTheme(item) }
                        ) {
                            Box(Modifier.fillMaxWidth().height(100.dp).background(base)) {
                                CompositionLocalProvider(LocalNebulaColors provides c.copy(
                                    primary = color,
                                    connConnected = color,
                                    accent = accent,
                                    isAmoled = mode == ThemeMode.AMOLED,
                                    isDark = mode != ThemeMode.LIGHT
                                )) {
                                    PolarisSky(Phase.Online, false, Modifier.fillMaxSize(), scenery)
                                }
                                Box(Modifier.align(Alignment.Center).size(48.dp).border(1.dp, color, CircleShape)
                                    .padding(5.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(if (isSaved) Icons.Default.PowerSettingsNew else Icons.Default.CloudDownload,
                                        null, tint = Polaris.onAccent(color))
                                }
                                IconButton({ favorite(cloudId) }, Modifier.align(Alignment.TopEnd)) {
                                    Icon(if (marked) Icons.Default.Star else Icons.Default.StarBorder, filters[1],
                                        tint = Polaris.ink(base, if (marked) c.statusWarning else c.textSecondary))
                                }
                            }
                            Column(Modifier.padding(12.dp)) {
                                Text(item.localizedTitle(langCode), style = NebulaTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.localizedSubtitle(langCode).ifBlank { names[scenery.ordinal] },
                                    color = c.textSecondary, style = NebulaTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (progress != null) {
                                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = color)
                                } else {
                                    Text(
                                        text = stringResource(if (isSaved) R.string.design_cloud_installed else R.string.design_cloud_download),
                                        style = NebulaTheme.typography.labelSmall,
                                        color = color
                                    )
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (list.isEmpty() && filteredCloud.isEmpty()) Text(stringResource(R.string.phone_no_matches))
    list.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { t ->
                val base = if (t.mode == ThemeMode.LIGHT) Color(0xfff3f5fa) else parseColor(t.backgroundColorHex, Color(0xff070b12))
                val color = parseColor(t.primaryColorHex, c.primary)
                val marked = t.presetId in stars
                val isActive = current.presetId == t.presetId
                Column(
                    Modifier.weight(1f)
                        .clip(Polaris.panel)
                        .background(c.surface)
                        .border(if (isActive) 2.dp else 1.dp, if (isActive) color else c.borderSubtle, Polaris.panel)
                        .clickable { apply(t) }
                ) {
                    Box(Modifier.fillMaxWidth().height(100.dp).background(base)) {
                        CompositionLocalProvider(LocalNebulaColors provides c.copy(
                            primary = color,
                            connConnected = color,
                            accent = parseColor(t.accentColorHex, color),
                            isAmoled = t.mode == ThemeMode.AMOLED,
                            isDark = t.mode != ThemeMode.LIGHT
                        )) {
                            PolarisSky(Phase.Online, false, Modifier.fillMaxSize(), t.scenery)
                        }
                        Box(Modifier.align(Alignment.Center).size(48.dp).border(1.dp, color, CircleShape)
                            .padding(5.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PowerSettingsNew, null, tint = Polaris.onAccent(color))
                        }
                        IconButton({ favorite(t.presetId) }, Modifier.align(Alignment.TopEnd)) {
                            Icon(if (marked) Icons.Default.Star else Icons.Default.StarBorder, filters[1],
                                tint = Polaris.ink(base, if (marked) c.statusWarning else c.textSecondary))
                        }
                        IconButton({ edit(t) }, Modifier.align(Alignment.TopStart)) {
                            Icon(Icons.Default.Edit, stringResource(R.string.design_edit),
                                tint = Polaris.ink(base, c.textSecondary), modifier = Modifier.size(18.dp))
                        }
                    }
                    Column(Modifier.padding(12.dp)) {
                        Text(t.name, style = NebulaTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(names[t.scenery.ordinal], color = c.textSecondary, style = NebulaTheme.typography.bodySmall)
                        Text(stringResource(if (t in presets) R.string.design_builtin else R.string.design_saved),
                            style = NebulaTheme.typography.labelSmall, color = color)
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun DesignFields(t: ThemeConfig, page: Int, system: Boolean, update: (ThemeConfig) -> Unit, fail: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(t)
    val c = NebulaTheme.colors
    val media = t.backgroundType == BackgroundType.USER_IMAGE && !t.backgroundImageUri.isNullOrEmpty()
    val pick = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { pickWallpaper(context, uri) }.onSuccess {
                update(latest.copy(backgroundImageUri = it, backgroundType = BackgroundType.USER_IMAGE, backgroundAnimated = true))
            }.onFailure { fail() }
        }
    }
    when (page) {
        0 -> {
            val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
            DesignTabs(labelsFor(R.array.design_modes), modes.indexOf(t.mode).let { if (it < 0) 2 else it }) {
                update(t.copy(mode = modes[it]))
            }
            SwitchLine("AMOLED  ·  #000000", t.mode == ThemeMode.AMOLED) {
                update(t.copy(mode = if (it) ThemeMode.AMOLED else ThemeMode.DARK))
            }
            if (system) SwitchLine(stringResource(R.string.design_dynamic), t.dynamicMaterialYou) { update(t.copy(dynamicMaterialYou = it)) }
            var role by rememberSaveable { mutableIntStateOf(0) }
            DesignTabs(labelsFor(R.array.design_roles), role) { role = it }
            val button = t.connectedButtonHex ?: t.primaryColorHex
            val seed = when (role) { 1 -> button; 2 -> t.connectedStatusHex ?: button; else -> t.primaryColorHex }
            fun set(hex: String) = update(when (role) {
                1 -> t.copy(connectedButtonHex = hex)
                2 -> t.copy(connectedStatusHex = hex)
                else -> t.copy(primaryColorHex = hex, dynamicMaterialYou = false)
            })
            if (role != 0) {
                val inherit = if (role == 1) t.connectedButtonHex == null else t.connectedStatusHex == null
                SwitchLine(stringResource(if (role == 1) R.string.design_inherit else R.string.design_match), inherit) {
                    if (!it) set(seed) else update(if (role == 1) t.copy(connectedButtonHex = null) else t.copy(connectedStatusHex = null))
                }
            }
            LazyRow {
                val seeds = listOf("#00D084", "#00B8CF", "#5289FF", "#AA87FE", "#EC7699", "#FFAE42", "#E6EBF2")
                items(seeds.size) { i ->
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable { set(seeds[i]) }.padding(6.dp)
                        .background(parseColor(seeds[i], c.primary), CircleShape))
                }
            }
            key(role) {
                NebulaColorPicker(seed, t.accentColorHex, ::set, { update(t.copy(accentColorHex = it)) })
            }
        }
        1 -> {
            Text(stringResource(R.string.design_buttons), style = NebulaTheme.typography.titleMedium)
            if (buttonLibrary().active.face != Face.THEME) {
                Text(stringResource(R.string.button_priority), style = NebulaTheme.typography.bodySmall, color = c.textSecondary)
            }
            val labels = styles()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(labels.size) { i ->
                    val style = ConnectControlStyle.entries[i]
                    FilterChip(t.connectControlStyle == style, { update(t.copy(connectControlStyle = style)) }, { Text(labels[i]) })
                }
            }
            val names = labelsFor(R.array.design_backgrounds)
            names.indices.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { i ->
                        val scene = Scenery.entries.getOrNull(i)
                        val selected = if (media) scene == null else scene == t.scenery
                        Column(Modifier.weight(1f).clip(Polaris.inset).background(c.surface)
                            .border(1.dp, if (selected) c.primary else c.borderSubtle, Polaris.inset)
                            .clickable {
                                if (scene == null) pick.launch(arrayOf("image/*", "video/mp4"))
                                else update(t.copy(scenery = scene, backgroundType = BackgroundType.SOLID, backgroundImageUri = null))
                            }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(62.dp).clip(Polaris.inset).background(c.background), contentAlignment = Alignment.Center) {
                                if (scene != null) PolarisSky(Phase.Online, false, Modifier.fillMaxSize(), scene)
                                else Icon(Icons.Default.AddPhotoAlternate, null)
                            }
                            Text(names[i], style = NebulaTheme.typography.labelMedium)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (media) {
                Text(stringResource(R.string.design_dim) + "  " + (t.backgroundDimAlpha * 100).toInt() + "%")
                Slider(t.backgroundDimAlpha, { update(t.copy(backgroundDimAlpha = it)) }, valueRange = 0f..0.95f)
                Text(stringResource(R.string.design_blur) + "  " + t.backgroundBlurRadius)
                Slider(t.backgroundBlurRadius.toFloat(), { update(t.copy(backgroundBlurRadius = it.toInt())) }, valueRange = 0f..25f)
                OutlinedButton(onClick = { scope.launch {
                    val color = runCatching { wallpaperAccent(t.backgroundImageUri!!) }.getOrNull()
                    if (color == null) fail() else update(latest.copy(primaryColorHex = color, dynamicMaterialYou = false))
                } }) { Text(stringResource(R.string.design_palette)) }
            }
        }
        else -> {
            val labels = labelsFor(R.array.design_screen)
            ThemeExchange.keys.forEachIndexed { i, k ->
                SwitchLine(labels[i], t.visible(k)) { update(t.copy(homeModuleVisibility = t.homeModuleVisibility + (k to it))) }
            }
        }
    }
}
