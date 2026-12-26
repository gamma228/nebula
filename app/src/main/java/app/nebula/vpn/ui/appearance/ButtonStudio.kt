package app.nebula.vpn.ui.appearance

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import app.nebula.vpn.R
import app.nebula.vpn.core.catalog.CloudButtonItem
import app.nebula.vpn.core.model.*
import app.nebula.vpn.ui.components.NebulaConnectControl
import app.nebula.vpn.ui.phone.*
import app.nebula.vpn.ui.theme.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import java.util.Locale

private fun weight(bytes: Long): String = String.format(Locale.ROOT,
    if (bytes < 1048576) "%.2f KiB  ·  %,d B" else "%.2f MiB  ·  %,d B",
    bytes / if (bytes < 1048576) 1024.0 else 1048576.0, bytes)

@Composable
internal fun ButtonStudio(library: StudioLibrary, selected: String, shared: Uri?, consume: () -> Unit, exit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = NebulaTheme.colors
    val t = LocalThemeConfig.current
    val langCode = remember { Locale.getDefault().language.lowercase() }
    val cloudManifest by CloudCatalogStore.manifest.collectAsState()
    val cloudLoading by CloudCatalogStore.isLoading.collectAsState()
    val cloudDownloading by CloudCatalogStore.downloading.collectAsState()
    LaunchedEffect(context) {
        CloudCatalogStore.ensureLoaded(context)
    }
    val names = stringArrayResource(R.array.button_faces)
    val phases = stringArrayResource(R.array.button_phases).toList()
    val filters = stringArrayResource(R.array.button_filters)
    val fallback = stringResource(R.string.button_new)
    val error = stringResource(R.string.button_error)
    val initial = library.saved.firstOrNull { it.id == selected } ?: library.active
    var data by rememberSaveable { mutableStateOf(Json.encodeToString(ButtonDesign.serializer(), initial)) }
    val draft = remember(data) { Json.decodeFromString(ButtonDesign.serializer(), data) }
    fun set(next: ButtonDesign) { data = Json.encodeToString(ButtonDesign.serializer(), next) }
    var tab by rememberSaveable { mutableIntStateOf(if (initial.face == Face.CUSTOM) 4 else 0) }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableIntStateOf(0) }
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var archive by rememberSaveable { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val state = remember(stage) { when (stage) {
        0 -> ConnectionState.Disconnected
        1 -> ConnectionState.Connecting
        else -> ConnectionState.Connected("Preview")
    } }
    val phase = Phase.of(state)
    val icon = when (stage) {
        0 -> Icons.Default.PowerSettingsNew
        1 -> Icons.Default.Close
        else -> Icons.Default.VerifiedUser
    }
    val label = stringResource(when (stage) {
        0 -> R.string.action_connect
        1 -> R.string.common_cancel
        else -> R.string.action_disconnect
    })
    fun failed() { Toast.makeText(context, error, Toast.LENGTH_LONG).show() }
    fun custom() = draft.copy(face = Face.CUSTOM, name = draft.name.ifBlank { fallback })
    fun cycle() { stage = (stage + 1) % 3 }
    BackHandler { if (!working) exit() }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> if (uri != null) pending = uri }
    fun pick(index: Int, zip: Boolean = false) {
        slot = index
        archive = zip
        picker.launch(arrayOf("*/*"))
    }
    LaunchedEffect(shared) {
        if (shared != null) {
            archive = runCatching { context.contentResolver.getType(shared) }.getOrNull() == "application/zip"
            pending = shared
            slot = stage
            consume()
        }
    }
    val cancelText = stringResource(R.string.common_cancel)
    val loadText = stringResource(R.string.button_load)
    val packText = stringResource(R.string.button_pack)
    val importText = stringResource(R.string.button_import)
    val unknownText = stringResource(R.string.button_unknown)
    val telegramText = stringResource(R.string.button_telegram)
    val fileText = stringResource(R.string.design_file)
    if (hint) AlertDialog(onDismissRequest = { hint = false },
        title = { Text("Telegram") },
        text = { Text(telegramText) },
        confirmButton = { TextButton(onClick = { hint = false; pick(stage) }) { Text(fileText) } },
        dismissButton = { TextButton(onClick = { hint = false }) { Text(cancelText) } })
    pending?.let { uri ->
        var info by remember(uri) { mutableStateOf<Pair<String, Long?>?>(null) }
        LaunchedEffect(uri) {
            runCatching { context.stickerInfo(uri) }.onSuccess {
                info = it
                if (it.first.endsWith(".zip", true)) archive = true
            }.onFailure { pending = null; failed() }
        }
        AlertDialog(onDismissRequest = { if (!working) pending = null },
            title = { Text(if (archive) packText else importText) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(info?.first.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(info?.second?.let(::weight) ?: unknownText, color = c.textSecondary)
                if (!archive) DesignTabs(phases, slot) { if (!working) slot = it }
                else Text("off  ·  connecting  ·  on")
                if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            } }, confirmButton = {
                TextButton(enabled = info != null && !working, onClick = {
                    working = true
                    scope.launch {
                        try {
                            val ids = context.stageSticker(uri, archive)
                            val next = if (archive) ButtonDesign(Face.CUSTOM, draft.size, ids,
                                info?.first.orEmpty().substringBeforeLast('.').take(40).ifBlank { fallback })
                            else custom().copy(slots = draft.slots.toMutableList().apply { set(slot, ids.single()) })
                            set(next)
                            tab = 4
                            stage = if (archive) 0 else slot
                        } catch (_: Exception) { failed() }
                        finally { working = false; pending = null }
                    }
                }) { Text(loadText) }
            }, dismissButton = { TextButton(enabled = !working, onClick = { pending = null }) { Text(cancelText) } })
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).imePadding()) {
        val short = maxHeight < 480.dp
        val height = minOf(272.dp, maxHeight * .35f)
        val density = LocalDensity.current
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = exit, enabled = !working) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_cancel)) }
                Text(stringResource(R.string.button_title), style = NebulaTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { hint = true }) { Icon(Icons.AutoMirrored.Filled.Send, "Telegram", tint = c.primary) }
            }
            Column(Modifier.weight(1f).then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
                Box(Modifier.fillMaxWidth().height(if (short) 190.dp else height)
                    .clip(Polaris.panel).border(1.dp, c.borderSubtle, Polaris.panel), contentAlignment = Alignment.Center) {
                    val live = canAnimate() && !hint && pending == null && !working
                    ThemeBackdrop(t, phase, live, t.backgroundType == BackgroundType.USER_IMAGE)
                    val scale = if (short) .64f else (height.value / 294f).coerceIn(.48f,1f)
                    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, 1f)) {
                        if (draft.face != Face.THEME) StudioControl(draft, state, label, icon, !live, false, ::cycle)
                        else if (t.connectControlStyle == ConnectControlStyle.CLASSIC_ORB && t.direction == DesignDirection.AURORA_GLASS)
                            OrbitControl(state, label, icon, ::cycle, !live, true, t.connectControlScale, t.connectControlGlowIntensity, t.connectAnimationSpeed)
                        else NebulaConnectControl(state, ::cycle, actionLabel = label)
                    }
                }
                Spacer(Modifier.height(8.dp))
                DesignTabs(phases, stage) { stage = it }
                val listScroll = rememberScrollState()
                LaunchedEffect(tab) { listScroll.scrollTo(0) }
                val scrolling = if (short) Modifier else Modifier.weight(1f).verticalScroll(listScroll)
                Column(scrolling.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val categories = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(tab) {
                        if (tab == 4) categories.scrollToItem(tab)
                        else if (tab == 0) categories.scrollToItem(0)
                    }
                    LazyRow(state = categories, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filters.size) { i -> FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(filters[i]) }) }
                    }
                    if (tab == 4) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { AssistChip(onClick = { set(ButtonDesign(Face.CUSTOM, draft.size, name = fallback)) },
                                label = { Text("+  " + fallback) }) }
                            items(library.saved.size) { i ->
                                val item = library.saved[i]
                                FilterChip(item.id == draft.id, { set(item) }, { Text(item.name) })
                            }
                        }
                        if (draft.face == Face.CUSTOM) {
                            OutlinedTextField(draft.name, { set(draft.copy(name = it.take(40))) },
                                label = { Text(stringResource(R.string.button_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        phases.forEachIndexed { i, title ->
                            val id = draft.slots[i]
                            var bytes by remember(id) { mutableStateOf<Long?>(null) }
                            LaunchedEffect(id) {
                                bytes = withContext(Dispatchers.IO) { id?.let { context.assetFile(it).length() } }
                            }
                            Row(Modifier.fillMaxWidth().clip(Polaris.inset).background(c.surface).clickable { pick(i) }
                                .heightIn(min = 60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (id == null) Icons.Default.Add else Icons.Default.CheckCircle, null, tint = c.primary)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(title)
                                    Text(bytes?.let(::weight) ?: "PNG · WEBP · GIF · Lottie · TGS",
                                        style = NebulaTheme.typography.labelSmall, color = c.textSecondary)
                                }
                                if (id != null) IconButton(onClick = {
                                    set(custom().copy(slots = draft.slots.toMutableList().apply { set(i, null) }))
                                }) { Icon(Icons.Default.Close, stringResource(R.string.phone_clear)) }
                            }
                        }
                    } else {
                        val faces = Face.entries.filter { face -> when (tab) {
                            1 -> face.ordinal in 1..5
                            2 -> face in listOf(Face.SWITCH, Face.LEVER, Face.CRYSTAL)
                            3 -> face == Face.CAT || face == Face.ROBOT
                            else -> face != Face.CUSTOM
                        } }
                        faces.chunked(3).forEach { group ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                group.forEach { face ->
                                    val chosen = face == draft.face
                                    Column(Modifier.weight(1f).clip(Polaris.inset).background(c.surface)
                                        .border(if (chosen) 2.dp else 1.dp, if (chosen) c.primary else c.borderSubtle, Polaris.inset)
                                        .clickable { set(draft.copy(face = face)) }.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                                            FaceDrawing(face, c.primary, { .83f }, { .3f })
                                            if (face.ordinal <= 5) Icon(if (face == Face.THEME) Icons.Default.Palette else Icons.Default.PowerSettingsNew,
                                                null, tint = if (face == Face.CLASSIC) Polaris.onAccent(c.primary) else c.primary)
                                        }
                                        Text(names[face.ordinal], style = NebulaTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (tab == 0 || tab == 3) {
                            CloudButtonsSection(
                                items = cloudManifest?.buttons.orEmpty(),
                                isLoading = cloudLoading,
                                downloading = cloudDownloading,
                                activeId = draft.id,
                                savedIds = library.saved.map { it.id }.toSet(),
                                langCode = langCode,
                                onRefresh = { scope.launch { CloudCatalogStore.ensureLoaded(context, forceRefresh = true) } },
                                onSelect = { item ->
                                    if (!working) {
                                        scope.launch {
                                            working = true
                                            CloudCatalogStore.downloadAndStageButton(
                                                context = context,
                                                item = item,
                                                library = library,
                                                sizeIndex = draft.size,
                                                langCode = langCode
                                            ).fold(
                                                onSuccess = { staged ->
                                                    set(staged)
                                                    stage = 2
                                                },
                                                onFailure = { failed() }
                                            )
                                            working = false
                                        }
                                    }
                                }
                            )
                            OutlinedButton(onClick = { tab = 4; set(custom()) },
                                modifier = Modifier.fillMaxWidth()) { Text("+  " + names[Face.CUSTOM.ordinal]) }
                        }
                    }
                    if (tab in 3..4) {
                        OutlinedButton(onClick = { pick(0, true) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.button_pack))
                        }
                        Text(stringResource(R.string.button_format), style = NebulaTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    if (draft.face != Face.THEME) {
                        Text(stringResource(R.string.button_size), style = NebulaTheme.typography.titleSmall)
                        DesignTabs(stringArrayResource(R.array.button_sizes).toList(), draft.size) { set(draft.copy(size = it)) }
                    }
                }
            }
            Button(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).heightIn(min = 48.dp),
                enabled = !working && (draft.face != Face.CUSTOM || (draft.name.isNotBlank() && draft.slots.any { it != null })),
                onClick = {
                    working = true
                    scope.launch {
                        try { context.applyButton(library, draft); exit() }
                        catch (_: Exception) { failed() }
                        finally { working = false }
                    }
                }) {
                val applyLabel = if (draft.face == Face.CUSTOM && draft.name.isNotBlank()) draft.name else names[draft.face.ordinal]
                Text(stringResource(R.string.button_apply) + "  ·  " + applyLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CloudButtonsSection(
    items: List<CloudButtonItem>,
    isLoading: Boolean,
    downloading: Map<String, Float>,
    activeId: String,
    savedIds: Set<String>,
    langCode: String,
    onRefresh: () -> Unit,
    onSelect: (CloudButtonItem) -> Unit
) {
    val c = NebulaTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CloudDownload, null, tint = c.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.button_cloud_title),
                style = NebulaTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Refresh, stringResource(R.string.button_cloud_refresh), tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (isLoading && items.isEmpty()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (items.isEmpty()) {
            Text(
                text = stringResource(R.string.button_cloud_empty),
                style = NebulaTheme.typography.bodySmall,
                color = c.textSecondary
            )
        } else {
            items.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { item ->
                        val cloudId = "cloud_${item.id}"
                        val isChosen = activeId == cloudId
                        val isSaved = cloudId in savedIds
                        val progress = downloading[cloudId]
                        val accent = parseColor(item.accentHex, c.primary)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(Polaris.inset)
                                .background(c.surface)
                                .border(
                                    if (isChosen) 2.dp else 1.dp,
                                    if (isChosen) accent else c.borderSubtle,
                                    Polaris.inset
                                )
                                .clickable(enabled = progress == null) { onSelect(item) }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.18f))
                                        .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Default.AutoAwesome else Icons.Default.CloudDownload,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (item.badge.isNotBlank()) {
                                    Text(
                                        text = item.badge,
                                        style = NebulaTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = item.localizedTitle(langCode),
                                style = NebulaTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = item.localizedSubtitle(langCode)
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = NebulaTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                    color = accent
                                )
                            } else {
                                val sizeKb = String.format(Locale.ROOT, "%.1f KB", item.sizeBytes / 1024.0)
                                Text(
                                    text = if (isSaved) stringResource(R.string.button_cloud_installed)
                                    else "${stringResource(R.string.button_cloud_download)} · $sizeKb",
                                    style = NebulaTheme.typography.labelSmall,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
