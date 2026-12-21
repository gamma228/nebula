package app.nebula.vpn.ui.appearance

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.airbnb.lottie.*
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.*
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

@Serializable
internal enum class Face { THEME, CLASSIC, GLASS, MINIMAL, AURA, MONOLITH, SWITCH, LEVER, CRYSTAL, CAT, ROBOT, CUSTOM }

@Serializable
internal data class ButtonDesign(
    val face: Face = Face.THEME, val size: Int = 1,
    val slots: List<String?> = listOf(null, null, null), val name: String = "", val id: String = ""
) {
    val scale get() = listOf(.80f, 1f, 1.18f)[size.coerceIn(0, 2)]
}

@Serializable
internal data class StudioLibrary(val active: ButtonDesign = ButtonDesign(), val saved: List<ButtonDesign> = emptyList())

private const val LIBRARY = "library"
internal fun Context.buttonPrefs() = getSharedPreferences("button_studio", Context.MODE_PRIVATE)

internal object ButtonLibraryStore {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(StudioLibrary())
    val state: kotlinx.coroutines.flow.StateFlow<StudioLibrary> = _state
    @Volatile private var loaded = false

    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val parsed = withContext(Dispatchers.IO) {
            val prefs = context.applicationContext.buttonPrefs()
            runCatching {
                val raw = prefs.getString(LIBRARY, null) ?: return@runCatching StudioLibrary()
                Json.decodeFromString(StudioLibrary.serializer(), raw)
            }.getOrDefault(StudioLibrary())
        }
        loaded = true
        _state.value = parsed
    }

    fun publish(library: StudioLibrary) {
        loaded = true
        _state.value = library
    }

    suspend fun resetActive(context: Context) {
        val next = _state.value.copy(active = ButtonDesign())
        _state.value = next
        loaded = true
        withContext(Dispatchers.IO) {
            context.applicationContext.buttonPrefs().edit()
                .putString(LIBRARY, Json.encodeToString(StudioLibrary.serializer(), next))
                .apply()
        }
    }
}

@Composable
internal fun buttonLibrary(): StudioLibrary {
    val context = LocalContext.current.applicationContext
    val library by ButtonLibraryStore.state.collectAsState()
    LaunchedEffect(context) {
        ButtonLibraryStore.ensureLoaded(context)
    }
    return library
}

internal fun Context.assetFile(id: String): File {
    require(id.matches(Regex("[a-f0-9-]{36}\\.(json|image)")))
    val permanent = File(filesDir, "buttons/$id")
    return if (permanent.isFile) permanent else File(cacheDir, "button_drafts/$id")
}

internal suspend fun Context.applyButton(library: StudioLibrary, draft: ButtonDesign) = withContext(Dispatchers.IO) {
    val custom = draft.face == Face.CUSTOM
    val next = if (custom) draft.copy(id = draft.id.ifBlank { UUID.randomUUID().toString() },
        name = draft.name.trim().take(40)) else ButtonDesign(draft.face, draft.size)
    if (custom) {
        require(next.slots.size == 3 && next.slots.any { it != null })
        val folder = File(filesDir, "buttons").apply { mkdirs() }
        next.slots.filterNotNull().distinct().forEach { id ->
            val file = assetFile(id)
            require(file.isFile)
            if (file.parentFile != folder) {
                val stage = File.createTempFile("slot", ".tmp", folder)
                try {
                    file.copyTo(stage, overwrite = true)
                    check(stage.renameTo(File(folder, id)))
                } finally { stage.delete() }
            }
        }
    }
    val saved = if (custom) listOf(next) + library.saved.filterNot { it.id == next.id } else library.saved
    val updated = StudioLibrary(next, saved)
    check(buttonPrefs().edit().putString(LIBRARY, Json.encodeToString(StudioLibrary.serializer(), updated)).commit())
    ButtonLibraryStore.publish(updated)
    next.slots.filterNotNull().forEach { File(cacheDir, "button_drafts/$it").delete() }
}

internal object StickerFormat {
    const val LIMIT = 6 * 1024 * 1024
    private const val VECTOR_LIMIT = 1024 * 1024
    fun bounded(stream: InputStream, limit: Int): ByteArray {
        val result = ByteArrayOutputStream()
        val block = ByteArray(8192)
        while (true) {
            val n = stream.read(block)
            if (n < 0) return result.toByteArray()
            require(result.size() + n <= limit)
            result.write(block, 0, n)
        }
    }

    fun vector(raw: ByteArray): ByteArray? {
        require(raw.size in 2..LIMIT)
        val data = when {
            raw[0] == 31.toByte() && raw[1] == 139.toByte() ->
                GZIPInputStream(raw.inputStream()).use { bounded(it, VECTOR_LIMIT) }
            raw.firstOrNull { it.toInt() > 32 || it < 0 }?.toInt() == 123 -> raw
            else -> return null
        }
        require(data.size <= VECTOR_LIMIT)
        val root = Json.parseToJsonElement(data.decodeToString(throwOnInvalidSequence = true)).jsonObject
        fun num(key: String) = root.getValue(key).jsonPrimitive.float
        require(num("w") in 1f..2048f && num("h") in 1f..2048f && num("fr") in 1f..120f)
        require((num("op") - num("ip")) / num("fr") in .01f..60f)
        require(root.getValue("layers").jsonArray.size in 1..160)
        // Keep playback self-contained. No linked images, fonts or external media.
        require(root["assets"]?.jsonArray.orEmpty().none { "p" in it.jsonObject || "u" in it.jsonObject })
        require("fonts" !in root)
        return data
    }

    fun unpack(stream: InputStream): List<ByteArray> {
        val keys = listOf("off", "connecting", "on")
        val found = mutableMapOf<String, ByteArray>()
        ZipInputStream(stream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val key = entry.name.substringBeforeLast('.')
                require(!entry.isDirectory && key in keys && key !in found && entry.name.matches(
                    Regex("[a-z]+\\.(png|webp|gif|json|tgs)")))
                found[key] = bounded(zip, LIMIT)
            }
        }
        return keys.map { found.getValue(it) }
    }
}

internal suspend fun Context.stickerInfo(uri: Uri): Pair<String, Long?> = withContext(Dispatchers.IO) {
    require(uri.scheme == "content")
    val keys = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
    contentResolver.query(uri, keys, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val name = cursor.getColumnIndex(keys[0])
            val size = cursor.getColumnIndex(keys[1])
            return@withContext (if (name < 0) null else cursor.getString(name))?.take(64).orEmpty() to
                (if (size < 0 || cursor.isNull(size)) null else cursor.getLong(size).takeIf { it >= 0 })
        }
    }
    "" to null
}

internal fun composition(file: File): LottieComposition? =
    file.inputStream().use { LottieCompositionFactory.fromJsonInputStreamSync(it, null).value }

internal suspend fun Context.stageSticker(uri: Uri, pack: Boolean): List<String> = withContext(Dispatchers.IO) {
    val bytes = readDesign(this@stageSticker, uri, if (pack) 3 * StickerFormat.LIMIT else StickerFormat.LIMIT)
    val chunks = if (pack) StickerFormat.unpack(bytes.inputStream()) else listOf(bytes)
    val dir = File(cacheDir, "button_drafts").apply { mkdirs() }
    val created = mutableListOf<File>()
    try {
        chunks.map { raw ->
            val vector = StickerFormat.vector(raw)
            if (vector == null) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
                require(opts.outMimeType in setOf("image/png", "image/gif", "image/webp"))
                require(opts.outWidth in 1..2048 && opts.outHeight in 1..2048)
            }
            val file = File(dir, UUID.randomUUID().toString() + if (vector == null) ".image" else ".json")
            created.add(file)
            file.writeBytes(vector ?: raw)
            if (vector != null) require(composition(file) != null)
            file.name
        }
    } catch (e: Exception) {
        created.forEach { it.delete() }
        throw e
    }
}
