package app.nebula.vpn.core.catalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

@Serializable
data class CloudCatalogManifest(
    val schemaVersion: Int = 1,
    val updatedAt: String = "",
    val buttons: List<CloudButtonItem> = emptyList(),
    val themes: List<CloudThemeItem> = emptyList()
)

@Serializable
data class CloudButtonItem(
    val id: String,
    val title: Map<String, String> = emptyMap(),
    val subtitle: Map<String, String> = emptyMap(),
    val category: String = "character",
    val badge: String = "",
    val accentHex: String = "#00D084",
    val downloadPath: String,
    val sizeBytes: Long = 0L,
    val sha256: String
) {
    fun localizedTitle(lang: String): String = pickLocale(title, lang, id)
    fun localizedSubtitle(lang: String): String = pickLocale(subtitle, lang, "")
}

@Serializable
data class CloudThemeItem(
    val id: String,
    val title: Map<String, String> = emptyMap(),
    val subtitle: Map<String, String> = emptyMap(),
    val mode: String = "DARK",
    val primaryHex: String = "#00D084",
    val accentHex: String = "#06B6D4",
    val backgroundHex: String = "#070B12",
    val scenery: String = "FLOW",
    val direction: String = "AURORA_GLASS",
    val downloadPath: String,
    val sizeBytes: Long = 0L,
    val sha256: String
) {
    fun localizedTitle(lang: String): String = pickLocale(title, lang, id)
    fun localizedSubtitle(lang: String): String = pickLocale(subtitle, lang, "")
}

private fun pickLocale(map: Map<String, String>, lang: String, fallback: String): String {
    if (map.isEmpty()) return fallback
    val norm = lang.lowercase().substringBefore('-').substringBefore('_')
    return map[norm]
        ?: map[lang.lowercase()]
        ?: map["en"]
        ?: map["ru"]
        ?: map.values.firstOrNull { it.isNotBlank() }
        ?: fallback
}

object CloudCatalogManager {

    const val DEFAULT_BASE_URL = "https://raw.githubusercontent.com/gamma228/nebula/main/catalog"
    const val MANIFEST_MAX_BYTES = 512 * 1024
    const val BUTTON_PACK_MAX_BYTES = 18 * 1024 * 1024
    const val THEME_JSON_MAX_BYTES = 128 * 1024

    private val TRUSTED_HOSTS = setOf(
        "raw.githubusercontent.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private val SAFE_REL_PATH = Regex("^[a-zA-Z0-9][a-zA-Z0-9._/-]*$")
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun isTrustedUrl(url: String): Boolean {
        return try {
            val uri = URI(url)
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host?.lowercase() in TRUSTED_HOSTS &&
                uri.userInfo == null
        } catch (_: Exception) {
            false
        }
    }

    fun resolveSafeAssetUrl(relativePath: String, baseUrl: String = DEFAULT_BASE_URL): String {
        val cleanBase = baseUrl.trimEnd('/')
        require(isTrustedUrl(cleanBase)) { "Untrusted catalog base URL" }
        val cleanRel = relativePath.trim().removePrefix("/")
        require(cleanRel.isNotEmpty() && SAFE_REL_PATH.matches(cleanRel) && ".." !in cleanRel && "//" !in cleanRel) {
            "Unsafe catalog asset path: $relativePath"
        }
        val resolved = "$cleanBase/$cleanRel"
        require(isTrustedUrl(resolved)) { "Resolved catalog asset URL is not trusted" }
        return resolved
    }

    fun parseManifest(rawJson: String): CloudCatalogManifest {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MANIFEST_MAX_BYTES) { "Catalog manifest too large" }
        val parsed = json.decodeFromString(CloudCatalogManifest.serializer(), rawJson)
        require(parsed.schemaVersion == 1) { "Unsupported catalog schemaVersion=${parsed.schemaVersion}" }
        val validButtons = parsed.buttons.filter { item ->
            item.id.matches(Regex("^[a-z0-9_-]{2,48}$")) &&
                SHA256_REGEX.matches(item.sha256) &&
                runCatching { resolveSafeAssetUrl(item.downloadPath) }.isSuccess
        }
        val validThemes = parsed.themes.filter { item ->
            item.id.matches(Regex("^[a-z0-9_-]{2,48}$")) &&
                SHA256_REGEX.matches(item.sha256) &&
                runCatching { resolveSafeAssetUrl(item.downloadPath) }.isSuccess
        }
        return parsed.copy(buttons = validButtons, themes = validThemes)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun loadCachedManifest(cacheFile: File): CloudCatalogManifest? {
        return runCatching {
            if (!cacheFile.isFile || cacheFile.length() <= 0L || cacheFile.length() > MANIFEST_MAX_BYTES) return null
            parseManifest(cacheFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    suspend fun fetchManifest(
        cacheFile: File? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        forceRefresh: Boolean = false
    ): Result<CloudCatalogManifest> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cacheFile != null && cacheFile.isFile) {
            val ageMs = System.currentTimeMillis() - cacheFile.lastModified()
            if (ageMs in 0L..(10 * 60 * 1000L)) {
                loadCachedManifest(cacheFile)?.let { return@withContext Result.success(it) }
            }
        }
        runCatching {
            val url = resolveSafeAssetUrl("index.json", baseUrl)
            val bytes = downloadBounded(url, MANIFEST_MAX_BYTES, onProgress = null)
            val text = bytes.decodeToString(throwOnInvalidSequence = true)
            val manifest = parseManifest(text)
            if (cacheFile != null) {
                cacheFile.parentFile?.mkdirs()
                val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                tmp.writeText(text, Charsets.UTF_8)
                if (!tmp.renameTo(cacheFile)) {
                    cacheFile.writeText(text, Charsets.UTF_8)
                    tmp.delete()
                }
            }
            manifest
        }.recoverCatching { err ->
            val cached = cacheFile?.let { loadCachedManifest(it) }
            cached ?: throw err
        }
    }

    suspend fun downloadVerifiedAsset(
        relativePath: String,
        expectedSha256: String,
        maxBytes: Int,
        baseUrl: String = DEFAULT_BASE_URL,
        onProgress: ((Float) -> Unit)? = null
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            require(SHA256_REGEX.matches(expectedSha256)) { "Invalid expected SHA-256" }
            val url = resolveSafeAssetUrl(relativePath, baseUrl)
            val bytes = downloadBounded(url, maxBytes, onProgress)
            val actual = sha256Hex(bytes)
            require(actual.equals(expectedSha256, ignoreCase = true)) {
                "SHA-256 mismatch for $relativePath"
            }
            bytes
        }
    }

    private fun downloadBounded(
        initialUrl: String,
        maxBytes: Int,
        onProgress: ((Float) -> Unit)?
    ): ByteArray {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            require(isTrustedUrl(currentUrl)) { "Blocked untrusted redirect: $currentUrl" }
            val conn = (URI(currentUrl).toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 15000
                setRequestProperty("User-Agent", "Nebula-Catalog-Client/2.0")
                setRequestProperty("Accept", "*/*")
            }
            try {
                val code = conn.responseCode
                if (code in 301..308) {
                    val loc = conn.getHeaderField("Location") ?: error("Redirect missing Location")
                    redirects++
                    require(redirects <= 4) { "Too many redirects" }
                    currentUrl = URI(currentUrl).resolve(loc).toString()
                    continue
                }
                require(code in 200..299) { "HTTP $code downloading catalog resource" }
                val total = conn.contentLengthLong
                if (total > maxBytes) error("Resource exceeds max size ($total > $maxBytes)")
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(16 * 1024)
                    var loaded = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        loaded += n
                        if (loaded > maxBytes) error("Resource exceeded max size limit ($maxBytes)")
                        out.write(buf, 0, n)
                        if (total > 0L) onProgress?.invoke((loaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
                onProgress?.invoke(1f)
                return out.toByteArray()
            } finally {
                conn.disconnect()
            }
        }
    }
}
