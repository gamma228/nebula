package app.nebula.vpn.ui.appearance

import android.content.Context
import android.graphics.BitmapFactory
import app.nebula.vpn.core.catalog.CloudButtonItem
import app.nebula.vpn.core.catalog.CloudCatalogManager
import app.nebula.vpn.core.catalog.CloudCatalogManifest
import app.nebula.vpn.core.catalog.CloudThemeItem
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.theme.ThemeExchange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal object CloudCatalogStore {

    private val _manifest = MutableStateFlow<CloudCatalogManifest?>(null)
    val manifest: StateFlow<CloudCatalogManifest?> = _manifest.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _downloading = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloading: StateFlow<Map<String, Float>> = _downloading.asStateFlow()

    private fun cacheFile(context: Context): File =
        File(context.applicationContext.filesDir, "cloud_catalog/index_cache.json")

    suspend fun ensureLoaded(context: Context, forceRefresh: Boolean = false) {
        if (!forceRefresh && _manifest.value != null) return
        if (_isLoading.value) return
        _isLoading.value = true
        _error.value = null
        val cache = cacheFile(context)
        if (_manifest.value == null) {
            withContext(Dispatchers.IO) { CloudCatalogManager.loadCachedManifest(cache) }?.let {
                _manifest.value = it
            }
        }
        val res = CloudCatalogManager.fetchManifest(cacheFile = cache, forceRefresh = forceRefresh)
        res.fold(
            onSuccess = { loaded ->
                _manifest.value = loaded
                _error.value = null
            },
            onFailure = { err ->
                if (_manifest.value == null) {
                    _error.value = err.message ?: "Offline"
                }
            }
        )
        _isLoading.value = false
    }

    suspend fun downloadAndStageButton(
        context: Context,
        item: CloudButtonItem,
        library: StudioLibrary,
        sizeIndex: Int,
        langCode: String
    ): Result<ButtonDesign> {
        val cloudId = "cloud_${item.id}"
        // Reuse already-installed local files offline with zero network traffic
        val existing = library.saved.firstOrNull { it.id == cloudId }
        if (existing != null && existing.slots.size == 3 &&
            existing.slots.filterNotNull().let { it.size == 3 && it.all { slot -> runCatching { context.assetFile(slot).isFile }.getOrDefault(false) } }
        ) {
            return Result.success(existing.copy(size = sizeIndex, name = item.localizedTitle(langCode).take(40)))
        }

        _downloading.update { it + (cloudId to 0.05f) }
        return try {
            val zipBytes = CloudCatalogManager.downloadVerifiedAsset(
                relativePath = item.downloadPath,
                expectedSha256 = item.sha256,
                maxBytes = CloudCatalogManager.BUTTON_PACK_MAX_BYTES,
                onProgress = { p -> _downloading.update { it + (cloudId to p.coerceIn(0.05f, 0.95f)) } }
            ).getOrThrow()

            val slotIds = withContext(Dispatchers.IO) {
                val chunks = StickerFormat.unpack(zipBytes.inputStream())
                val dir = File(context.cacheDir, "button_drafts").apply { mkdirs() }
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

            Result.success(
                ButtonDesign(
                    face = Face.CUSTOM,
                    size = sizeIndex,
                    slots = slotIds,
                    name = item.localizedTitle(langCode).take(40),
                    id = cloudId
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _downloading.update { it - cloudId }
        }
    }

    suspend fun downloadAndDecodeTheme(
        item: CloudThemeItem,
        base: ThemeConfig,
        langCode: String
    ): Result<ThemeConfig> {
        val cloudId = "cloud_${item.id}"
        _downloading.update { it + (cloudId to 0.1f) }
        return try {
            val bytes = CloudCatalogManager.downloadVerifiedAsset(
                relativePath = item.downloadPath,
                expectedSha256 = item.sha256,
                maxBytes = CloudCatalogManager.THEME_JSON_MAX_BYTES,
                onProgress = { p -> _downloading.update { it + (cloudId to p.coerceIn(0.1f, 0.95f)) } }
            ).getOrThrow()
            val decoded = ThemeExchange.decode(bytes.decodeToString(throwOnInvalidSequence = true), base)
            Result.success(
                decoded.copy(
                    presetId = cloudId,
                    name = item.localizedTitle(langCode).take(40)
                ).clamped()
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _downloading.update { it - cloudId }
        }
    }
}
