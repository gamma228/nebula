package app.nebula.vpn.ui.appearance

import android.app.TimePickerDialog
import android.content.*
import android.widget.ImageView
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nebula.vpn.R
import app.nebula.vpn.core.model.*
import app.nebula.vpn.core.theme.ThemeExchange
import app.nebula.vpn.ui.phone.Polaris
import app.nebula.vpn.ui.theme.*
import java.io.File
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal data class InterfaceOptions(val schedule: Boolean = false, val day: Int = 420, val night: Int = 1260,
    val rows: Int = 2, val simple: Boolean = false) {
    fun mode(minutes: Int): ThemeMode {
        val light = if (day < night) minutes in day until night else minutes >= day || minutes < night
        return if (light) ThemeMode.LIGHT else ThemeMode.DARK
    }
}

internal val LocalInterface = compositionLocalOf { InterfaceOptions() }
private fun Context.options() = getSharedPreferences("interface_options", Context.MODE_PRIVATE)

internal object InterfaceStore {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(InterfaceOptions())
    val state: StateFlow<InterfaceOptions> = _state
    @Volatile private var loaded = false

    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val next = withContext(Dispatchers.IO) {
            val prefs = context.applicationContext.options()
            InterfaceOptions(
                schedule = prefs.getBoolean("schedule", false),
                day = prefs.getInt("day", 420),
                night = prefs.getInt("night", 1260),
                rows = prefs.getInt("rows", 2).coerceIn(0, 3),
                simple = prefs.getBoolean("simple", false)
            )
        }
        loaded = true
        _state.value = next
    }

    fun update(context: Context, transform: (InterfaceOptions) -> InterfaceOptions) {
        val next = transform(_state.value)
        _state.value = next
        loaded = true
        val app = context.applicationContext
        ioScope.launch {
            app.options().edit()
                .putBoolean("schedule", next.schedule)
                .putInt("day", next.day)
                .putInt("night", next.night)
                .putInt("rows", next.rows.coerceIn(0, 3))
                .putBoolean("simple", next.simple)
                .apply()
        }
    }

    fun reset(context: Context) {
        _state.value = InterfaceOptions()
        loaded = true
        val app = context.applicationContext
        ioScope.launch { app.options().edit().clear().apply() }
    }
}

@Composable
internal fun InterfaceTheme(base: ThemeConfig, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val options by InterfaceStore.state.collectAsState()
    LaunchedEffect(context) {
        InterfaceStore.ensureLoaded(context)
    }
    fun mode() = options.mode(LocalTime.now().toSecondOfDay() / 60)
    var scheduled by remember(options) { mutableStateOf(mode()) }
    if (options.schedule) LifecycleResumeEffect(options) {
        scheduled = mode()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { scheduled = mode() }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    CompositionLocalProvider(LocalInterface provides options) {
        NebulaTheme(if (options.schedule) base.copy(mode = scheduled) else base, content)
    }
}

@Composable
internal fun DayNightPreview(theme: ThemeConfig, online: Boolean) {
    var position by rememberSaveable { mutableFloatStateOf(.5f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val color = NebulaTheme.colors.primary
    val sample = theme.copy(backgroundAnimated = false, motionMode = "OFF", reduceMotion = true,
        backgroundOverrideHex = "", surfaceOverrideHex = "", textPrimaryOverrideHex = "")
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    position = (position + dragAmount / widthPx).coerceIn(0.05f, 0.95f)
                }
            }
    ) {
        DesignPreview(sample.copy(mode = ThemeMode.DARK), online, false, false) {}
        Box(Modifier.fillMaxSize().drawWithContent {
            val splitX = size.width * position
            clipRect(right = splitX) { this@drawWithContent.drawContent() }
            drawLine(Color.White.copy(0.45f), Offset(splitX, 0f), Offset(splitX, size.height), 4.dp.toPx())
            drawLine(color, Offset(splitX, 0f), Offset(splitX, size.height), 2.dp.toPx())
            drawCircle(color, 13.dp.toPx(), Offset(splitX, size.height * 0.44f))
            drawCircle(Color.White, 13.dp.toPx(), Offset(splitX, size.height * 0.44f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            // Minimal dual-chevron indicator inside the drag thumb
            val cy = size.height * 0.44f
            val onKnob = Polaris.onAccent(color)
            drawLine(onKnob, Offset(splitX - 3.dp.toPx(), cy - 4.dp.toPx()), Offset(splitX - 6.dp.toPx(), cy), 1.8.dp.toPx())
            drawLine(onKnob, Offset(splitX - 6.dp.toPx(), cy), Offset(splitX - 3.dp.toPx(), cy + 4.dp.toPx()), 1.8.dp.toPx())
            drawLine(onKnob, Offset(splitX + 3.dp.toPx(), cy - 4.dp.toPx()), Offset(splitX + 6.dp.toPx(), cy), 1.8.dp.toPx())
            drawLine(onKnob, Offset(splitX + 6.dp.toPx(), cy), Offset(splitX + 3.dp.toPx(), cy + 4.dp.toPx()), 1.8.dp.toPx())
        }) { DesignPreview(sample.copy(mode = ThemeMode.LIGHT), online, false, false) {} }
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            stringArrayResource(R.array.interface_daynight).forEach {
                Text(it, color = NebulaTheme.colors.textPrimary, style = NebulaTheme.typography.labelSmall,
                    modifier = Modifier.clip(CircleShape).background(NebulaTheme.colors.surface.copy(0.88f))
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
        Slider(position, { position = it }, Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(NebulaTheme.colors.surface.copy(.86f)).padding(horizontal = 10.dp))
    }
}

@Composable
internal fun InterfaceControls(active: ThemeConfig, vm: AppearanceViewModel) {
    val opts = LocalInterface.current
    val context = LocalContext.current
    val colors = NebulaTheme.colors
    val names = stringArrayResource(R.array.interface_daynight)
    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
    DesignTabs(stringArrayResource(R.array.design_modes).toList(),
        if (opts.schedule) -1 else modes.indexOf(active.mode).let { if (it < 0) 2 else it }) {
        InterfaceStore.update(context) { cur -> cur.copy(schedule = false) }
        vm.setThemeMode(modes[it])
    }
    SwitchLine(stringResource(R.string.interface_schedule), opts.schedule) {
        InterfaceStore.update(context) { cur -> cur.copy(schedule = it) }
    }
    if (opts.schedule) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(opts.day, opts.night).forEachIndexed { i, minute ->
            OutlinedButton(onClick = {
                TimePickerDialog(context, { _, h, m ->
                    val time = h * 60 + m
                    if (time != (if (i == 0) opts.night else opts.day)) {
                        InterfaceStore.update(context) { cur ->
                            if (i == 0) cur.copy(day = time) else cur.copy(night = time)
                        }
                    } else android.widget.Toast.makeText(context, R.string.interface_same, android.widget.Toast.LENGTH_SHORT).show()
                }, minute / 60, minute % 60, true).show()
            }, modifier = Modifier.weight(1f)) {
                Text(names[i] + String.format(Locale.ROOT, " %02d:%02d", minute / 60, minute % 60))
            }
        }
    }
    Text(stringResource(R.string.interface_home), style = NebulaTheme.typography.titleMedium)
    val labels = stringArrayResource(R.array.design_screen)
    ThemeExchange.keys.forEachIndexed { i, key ->
        SwitchLine(labels[i], active.visible(key)) { vm.setScreenItem(key, it) }
    }
    Text(stringResource(R.string.interface_density), style = NebulaTheme.typography.titleMedium)
    stringArrayResource(R.array.interface_density_modes).toList().chunked(2).forEachIndexed { index, pair ->
        DesignTabs(pair, opts.rows - index * 2) {
            InterfaceStore.update(context) { cur -> cur.copy(rows = it + index * 2) }
        }
    }
    Text(stringResource(R.string.interface_icons), style = NebulaTheme.typography.titleMedium)
    val aliases = listOf("Default", "Crimson", "Violet", "Monochrome", "Stealth", "Notes")
    val icons = listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_crimson, R.mipmap.ic_launcher_violet,
        R.mipmap.ic_launcher_monochrome, R.mipmap.ic_launcher_stealth, R.mipmap.ic_launcher_notes)
    val iconNames = stringArrayResource(R.array.interface_icon_names)
    aliases.indices.chunked(3).forEach { group ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            group.forEach { i ->
                val selected = active.launcherIconAlias.equals(aliases[i], true)
                Column(Modifier.weight(1f).clip(Polaris.inset).background(colors.surface)
                    .border(1.dp, if (selected) colors.primary else colors.borderSubtle, Polaris.inset)
                    .clickable { vm.switchLauncherIcon(aliases[i]) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    AndroidView(factory = { ImageView(it).apply { setImageResource(icons[i]) } }, modifier = Modifier.size(52.dp))
                    Text(iconNames[i], style = NebulaTheme.typography.labelSmall, color = colors.textPrimary)
                }
            }
        }
    }
    SwitchLine(stringResource(R.string.interface_blur), opts.simple) {
        InterfaceStore.update(context) { cur -> cur.copy(simple = it) }
    }
}

internal fun designCache(root: File): List<File> {
    val files = root.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("design_") } +
        listOf("button_drafts", "theme_exports").flatMap { File(root, it).listFiles().orEmpty().filter(File::isFile) }
    return files.filter { it.canonicalFile.toPath().startsWith(root.canonicalFile.toPath()) }
}

@Composable
internal fun DesignStorage(vm: AppearanceViewModel) {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    var bytes by remember(reload) { mutableStateOf<Long?>(null) }
    LaunchedEffect(reload) {
        bytes = withContext(Dispatchers.IO) { designCache(context.cacheDir).sumOf { it.length() } }
    }
    var confirm by remember { mutableStateOf(false) }
    val reset = stringResource(R.string.interface_reset)
    val question = stringResource(R.string.interface_confirm)
    val cancel = stringResource(R.string.common_cancel)
    Text(stringResource(R.string.interface_cache) + "  ·  " + (bytes?.let { String.format(Locale.getDefault(), "%,d B", it) } ?: "…"))
    val scope = rememberCoroutineScope()
    OutlinedButton(enabled = (bytes ?: 0) > 0, onClick = {
        scope.launch {
            withContext(Dispatchers.IO) { designCache(context.cacheDir).forEach { it.delete() } }
            reload++
        }
    }) { Text(stringResource(R.string.interface_clear)) }
    TextButton(onClick = { confirm = true }) { Text(reset, color = NebulaTheme.colors.statusError) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(reset) },
        text = { Text(question) }, confirmButton = { TextButton(onClick = {
            InterfaceStore.reset(context)
            scope.launch { ButtonLibraryStore.resetActive(context) }
            vm.resetAllToDefault()
            confirm = false
        }) { Text(reset) } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text(cancel) } })
}
