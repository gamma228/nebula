package app.nebula.vpn.core.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList()
)

enum class WindowsInstallKind {
    SETUP,
    PORTABLE
}

data class ReleaseUpdateInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val selectedAsset: GitHubReleaseAsset,
    val checksumAsset: GitHubReleaseAsset?,
    val expectedSha256: String? = null
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Shared cross-platform GitHub Releases updater used by both Android and Windows Desktop clients.
 * - Strictly enforces HTTPS + trusted GitHub release host allowlist (including redirects).
 * - Matches the exact platform build type (Android ABI arm64-v8a/armeabi-v7a/x86_64/universal,
 *   Windows Setup installer vs Portable ZIP).
 * - Verifies SHA-256 against SHA256SUMS*.txt when present in the release.
 */
object AppUpdateManager {

    const val DEFAULT_REPO_OWNER = "gamma228"
    const val DEFAULT_REPO_NAME = "nebula"
    private const val MAX_JSON_BYTES = 2 * 1024 * 1024
    private const val MAX_CHECKSUM_BYTES = 512 * 1024
    private const val MAX_BINARY_BYTES = 350L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val trustedHostSuffixes = listOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "raw.githubusercontent.com"
    )

    fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
    }

    /**
     * Compares two SemVer-like strings (e.g. "v2.0.5" vs "2.0.4").
     * Returns > 0 if [a] > [b], < 0 if [a] < [b], 0 if equal.
     */
    fun compareVersions(a: String, b: String): Int {
        val partsA = normalizeVersion(a).split('.').map { it.toIntOrNull() ?: 0 }
        val partsB = normalizeVersion(b).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        if (normalizeVersion(remoteTag).isBlank() || normalizeVersion(currentVersion).isBlank()) return false
        return compareVersions(remoteTag, currentVersion) > 0
    }

    fun isTrustedReleaseUrl(urlString: String): Boolean {
        return try {
            val uri = URI(urlString.trim())
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            trustedHostSuffixes.any { allowed ->
                host == allowed || host.endsWith(".$allowed")
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Selects the exact APK asset matching the device's primary ABI (arm64-v8a, armeabi-v7a, x86_64),
     * falling back to universal APK only if the specific ABI asset is absent.
     */
    fun selectAndroidAsset(
        assets: List<GitHubReleaseAsset>,
        supportedAbis: List<String>
    ): GitHubReleaseAsset? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && isTrustedReleaseUrl(it.browserDownloadUrl)
        }
        if (apks.isEmpty()) return null

        for (abi in supportedAbis) {
            val normalizedAbi = abi.trim().lowercase(Locale.ROOT)
            if (normalizedAbi.isEmpty()) continue
            val exact = apks.firstOrNull { it.name.lowercase(Locale.ROOT).contains(normalizedAbi) }
            if (exact != null) return exact
        }

        // Fallback to universal APK, then any single APK
        return apks.firstOrNull { it.name.lowercase(Locale.ROOT).contains("universal") }
            ?: apks.firstOrNull()
    }

    /**
     * Selects the matching Windows release asset for the current installation type (Setup vs Portable).
     */
    fun selectWindowsAsset(
        assets: List<GitHubReleaseAsset>,
        installKind: WindowsInstallKind
    ): GitHubReleaseAsset? {
        val trusted = assets.filter { isTrustedReleaseUrl(it.browserDownloadUrl) }
        val setupExe = trusted.firstOrNull {
            val n = it.name.lowercase(Locale.ROOT)
            n.endsWith(".exe") && n.contains("setup")
        }
        val anyMsi = trusted.firstOrNull { it.name.lowercase(Locale.ROOT).endsWith(".msi") }
        val anyExe = trusted.firstOrNull { it.name.lowercase(Locale.ROOT).endsWith(".exe") }
        val portableZip = trusted.firstOrNull {
            val n = it.name.lowercase(Locale.ROOT)
            n.endsWith(".zip") && n.contains("portable")
        }

        return when (installKind) {
            WindowsInstallKind.SETUP -> setupExe ?: anyMsi ?: anyExe ?: portableZip
            WindowsInstallKind.PORTABLE -> portableZip ?: setupExe ?: anyExe
        }
    }

    /**
     * Detects whether the running Windows app was installed via Inno Setup or extracted as Portable ZIP.
     */
    fun detectWindowsInstallKind(appInstallDir: File?): WindowsInstallKind {
        if (appInstallDir == null || !appInstallDir.exists()) return WindowsInstallKind.SETUP
        val dirsToCheck = listOfNotNull(appInstallDir, appInstallDir.parentFile)
        val hasUninstaller = dirsToCheck.any { dir ->
            File(dir, "unins000.exe").exists() || File(dir, "unins001.exe").exists()
        }
        if (hasUninstaller) return WindowsInstallKind.SETUP

        val pathLower = appInstallDir.absolutePath.lowercase(Locale.ROOT)
        if (pathLower.contains("\\program files") || pathLower.contains("\\appdata\\local\\programs")) {
            return WindowsInstallKind.SETUP
        }
        val hasNebulaExe = dirsToCheck.any { dir -> File(dir, "Nebula.exe").exists() }
        return if (hasNebulaExe) WindowsInstallKind.PORTABLE else WindowsInstallKind.SETUP
    }

    fun selectChecksumAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        return assets.firstOrNull {
            val lower = it.name.lowercase(Locale.ROOT)
            lower.contains("sha256") && isTrustedReleaseUrl(it.browserDownloadUrl)
        }
    }

    /**
     * Parses standard `sha256sum` format: `<64-hex>  <filename>`
     */
    fun parseSha256Sums(content: String, targetFileName: String): String? {
        val targetLower = targetFileName.trim().lowercase(Locale.ROOT)
        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val hash = parts[0].trim().lowercase(Locale.ROOT)
            val fileName = parts[1].trim().removePrefix("*").substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
            if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' } && fileName == targetLower) {
                return hash
            }
        }
        return null
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun parseReleaseJson(rawJson: String): GitHubReleaseDto {
        return json.decodeFromString(GitHubReleaseDto.serializer(), rawJson)
    }

    suspend fun checkForAndroidUpdate(
        currentVersion: String,
        supportedAbis: List<String>,
        owner: String = DEFAULT_REPO_OWNER,
        repo: String = DEFAULT_REPO_NAME
    ): UpdateCheckResult = checkForUpdate(
        currentVersion = currentVersion,
        owner = owner,
        repo = repo,
        assetSelector = { assets -> selectAndroidAsset(assets, supportedAbis) }
    )

    suspend fun checkForWindowsUpdate(
        currentVersion: String,
        installKind: WindowsInstallKind,
        owner: String = DEFAULT_REPO_OWNER,
        repo: String = DEFAULT_REPO_NAME
    ): UpdateCheckResult = checkForUpdate(
        currentVersion = currentVersion,
        owner = owner,
        repo = repo,
        assetSelector = { assets -> selectWindowsAsset(assets, installKind) }
    )

    private val assetVersionRegex = Regex("""(?:^|[^0-9])(\d+\.\d+\.\d+)(?:[^0-9]|$)""")

    fun extractVersionFromAssetName(assetName: String): String? {
        return assetVersionRegex.find(assetName)?.groupValues?.getOrNull(1)
    }

    fun extractTagFromLatestRedirect(location: String): String? {
        val clean = location.trim().substringBefore('?').substringBefore('#').trimEnd('/')
        val marker = "/releases/tag/"
        val idx = clean.indexOf(marker)
        if (idx < 0) return null
        val tag = clean.substring(idx + marker.length).trim('/')
        return tag.takeIf { it.isNotEmpty() && !it.contains('/') && !it.contains("..") }
    }

    fun parseExpandedAssetsHtml(
        html: String,
        owner: String,
        repo: String
    ): List<GitHubReleaseAsset> {
        val escapedOwner = Regex.escape(owner)
        val escapedRepo = Regex.escape(repo)
        val linkRegex = Regex("""href="(/$escapedOwner/$escapedRepo/releases/download/[^"<>]+)"""")
        val seen = LinkedHashSet<String>()
        val assets = mutableListOf<GitHubReleaseAsset>()
        for (match in linkRegex.findAll(html)) {
            val rel = match.groupValues[1]
            if (!seen.add(rel)) continue
            val fileName = rel.substringAfterLast('/')
            if (fileName.isBlank()) continue
            val fullUrl = "https://github.com$rel"
            if (!isTrustedReleaseUrl(fullUrl)) continue
            assets.add(
                GitHubReleaseAsset(
                    name = fileName,
                    size = 0L,
                    browserDownloadUrl = fullUrl
                )
            )
        }
        return assets
    }

    private fun fetchLatestReleaseViaWebFallback(
        owner: String,
        repo: String,
        currentVersion: String
    ): GitHubReleaseDto {
        val latestUrl = "https://github.com/$owner/$repo/releases/latest"
        val conn = (URL(latestUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Nebula-VPN/$currentVersion")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
        }
        val tag = try {
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location").orEmpty()
            if (code !in 301..308 || loc.isBlank()) {
                throw IllegalStateException("GitHub releases fallback HTTP $code")
            }
            extractTagFromLatestRedirect(loc)
                ?: throw IllegalStateException("Could not parse release tag from redirect")
        } finally {
            conn.disconnect()
        }

        val expandedUrl = "https://github.com/$owner/$repo/releases/expanded_assets/$tag"
        val expandedHtml = fetchTrustedText(expandedUrl, MAX_JSON_BYTES, currentVersion, accept = "text/html")
        val assets = parseExpandedAssetsHtml(expandedHtml, owner, repo)
        return GitHubReleaseDto(
            tagName = tag,
            name = "Nebula $tag",
            body = "",
            htmlUrl = "https://github.com/$owner/$repo/releases/tag/$tag",
            draft = false,
            prerelease = false,
            assets = assets
        )
    }

    private suspend fun checkForUpdate(
        currentVersion: String,
        owner: String,
        repo: String,
        assetSelector: (List<GitHubReleaseAsset>) -> GitHubReleaseAsset?
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
            val dto = try {
                val bodyText = fetchTrustedText(apiUrl, MAX_JSON_BYTES, currentVersion)
                parseReleaseJson(bodyText)
            } catch (apiErr: Exception) {
                // Fallback to rate-limit-free GitHub web release redirect + expanded_assets
                // (critical when users are behind shared VPN exit IPs hitting GitHub API 60 req/hr limit).
                runCatching {
                    fetchLatestReleaseViaWebFallback(owner, repo, currentVersion)
                }.getOrElse {
                    throw apiErr
                }
            }
            if (dto.draft || dto.prerelease) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion, normalizeVersion(dto.tagName))
            }
            val tagVersion = normalizeVersion(dto.tagName)
            val asset = assetSelector(dto.assets)
                ?: return@withContext UpdateCheckResult.UpToDate(currentVersion, tagVersion)

            val effectiveVersion = extractVersionFromAssetName(asset.name) ?: tagVersion
            if (!isNewerVersion(effectiveVersion, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion, effectiveVersion)
            }

            val checksumAsset = selectChecksumAsset(dto.assets)
            val expectedSha = checksumAsset?.let { chk ->
                runCatching {
                    val text = fetchTrustedText(chk.browserDownloadUrl, MAX_CHECKSUM_BYTES, currentVersion)
                    parseSha256Sums(text, asset.name)
                }.getOrNull()
            }

            UpdateCheckResult.UpdateAvailable(
                ReleaseUpdateInfo(
                    version = effectiveVersion,
                    tagName = dto.tagName,
                    title = dto.name.ifBlank { "Nebula v$effectiveVersion" },
                    changelog = dto.body.trim(),
                    htmlUrl = dto.htmlUrl.ifBlank { "https://github.com/$owner/$repo/releases/tag/${dto.tagName}" },
                    selectedAsset = asset,
                    checksumAsset = checksumAsset,
                    expectedSha256 = expectedSha
                )
            )
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Update check failed")
        }
    }

    /**
     * Downloads [info.selectedAsset] atomically to [targetFile], reporting progress,
     * and verifies SHA-256 if [info.expectedSha256] is present.
     */
    suspend fun downloadAndVerifyUpdate(
        info: ReleaseUpdateInfo,
        targetFile: File,
        currentVersion: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        val asset = info.selectedAsset
        if (!isTrustedReleaseUrl(asset.browserDownloadUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Untrusted release URL"))
        }
        targetFile.parentFile?.mkdirs()
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        try {
            if (partFile.exists()) partFile.delete()
            val conn = openTrustedConnection(asset.browserDownloadUrl, currentVersion)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("HTTP $code while downloading update"))
                }
                val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: asset.size
                if (contentLength > MAX_BINARY_BYTES) {
                    return@withContext Result.failure(IllegalStateException("Update file exceeds size limit"))
                }
                var downloaded = 0L
                var lastReportMs = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n <= 0) break
                            downloaded += n
                            if (downloaded > MAX_BINARY_BYTES) {
                                throw IllegalStateException("Update file exceeds size limit")
                            }
                            output.write(buffer, 0, n)
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 80L || (contentLength > 0 && downloaded >= contentLength)) {
                                lastReportMs = now
                                onProgress(downloaded, contentLength)
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            val expectedSha = info.expectedSha256
            if (!expectedSha.isNullOrBlank()) {
                val actualSha = computeFileSha256(partFile)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    partFile.delete()
                    return@withContext Result.failure(
                        SecurityException("SHA-256 verification failed for ${asset.name}")
                    )
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            Result.success(targetFile)
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(e)
        }
    }

    private fun fetchTrustedText(
        urlString: String,
        maxBytes: Int,
        currentVersion: String,
        accept: String = "application/vnd.github+json"
    ): String {
        val conn = openTrustedConnection(urlString, currentVersion, accept = accept)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API HTTP $code")
            }
            val bytes = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    if (out.size() + n > maxBytes) throw IllegalStateException("Response exceeds size limit")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun openTrustedConnection(
        initialUrl: String,
        currentVersion: String,
        accept: String = "*/*"
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            if (!isTrustedReleaseUrl(currentUrl)) {
                throw SecurityException("Blocked redirect to untrusted host")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Nebula-VPN/$currentVersion")
                setRequestProperty("Accept", accept)
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
            }
            val code = conn.responseCode
            if (code in 301..308 && code != 304) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IllegalStateException("Redirect without Location")
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
