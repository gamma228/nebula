package app.nebula.vpn.core.parser

import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

object SubscriptionFetcher {

    const val DEFAULT_USER_AGENT = "v2rayN/6.23 sing-box/1.14.4 ClashMeta/1.18.0"
    data class SubscriptionFetchResult(
        val profiles: List<ProxyProfile>,
        val title: String,
        val uploadBytes: Long? = null,
        val downloadBytes: Long? = null,
        val totalBytes: Long? = null,
        val expireEpochSeconds: Long? = null,
        val updateIntervalHours: Int = 24,
        val supportUrl: String? = null,
        val webPageUrl: String? = null,
        val rawContent: String = "",
        val isHwidRequired: Boolean = false,
        val hasStubNodesOnly: Boolean = false
    )

    data class SubscriptionLadderResult(
        val winningPreset: UserAgentPreset,
        val fetchResult: SubscriptionFetchResult,
        val attemptsCount: Int
    )

    suspend fun fetch(
        urlStr: String,
        customUserAgent: String? = null,
        extraHeaders: Map<String, String>? = null
    ): Result<SubscriptionFetchResult> = withContext(Dispatchers.IO) {
        try {
            val response = SubscriptionTransport.get(
                urlStr, customUserAgent?.ifBlank { null } ?: DEFAULT_USER_AGENT, extraHeaders.orEmpty()
            )
            val headers = response.headers
            val body = response.body
            if (body.isBlank()) {
                return@withContext Result.Error(Exception("Subscription returned empty body"))
            }

            // Extract metadata from headers
            var title: String? = null
            var uploadBytes: Long? = null
            var downloadBytes: Long? = null
            var totalBytes: Long? = null
            var expireEpochSeconds: Long? = null
            var updateIntervalHours = 24
            var supportUrl: String? = null
            var webPageUrl: String? = null

            headers["profile-title"]?.let {
                title = decodeProfileTitle(it)
            }
            if (title == null) {
                headers["content-disposition"]?.let { disp ->
                    val match = Regex("""filename[*]?=(?:UTF-8'')?["']?([^"';]+)["']?""").find(disp)
                    match?.groupValues?.get(1)?.let { filename ->
                        title = try {
                            URLDecoder.decode(filename, "UTF-8")
                        } catch (e: Exception) {
                            filename
                        }
                    }
                }
            }

            headers["subscription-userinfo"]?.let { info ->
                for (part in info.split(";")) {
                    val kv = part.trim().split("=")
                    if (kv.size == 2) {
                        val k = kv[0].trim().lowercase()
                        val v = kv[1].trim().toLongOrNull() ?: continue
                        when (k) {
                            "upload" -> uploadBytes = v
                            "download" -> downloadBytes = v
                            "total" -> totalBytes = v
                            "expire" -> expireEpochSeconds = v
                        }
                    }
                }
            }

            headers["profile-update-interval"]?.let { interval ->
                val hours = interval.trim().toIntOrNull()
                if (hours != null && hours > 0) {
                    updateIntervalHours = hours
                }
            }

            supportUrl = headers["support-url"]
            webPageUrl = headers["web-page-url"]

            // Decode profiles from body
            when (val decoded = SubscriptionDecoder.decode(body, headers)) {
                is Result.Success -> {
                    val finalTitle = title
                        ?: decoded.data.title
                        ?: extractHostAsTitle(urlStr)

                    val profiles = decoded.data.profiles
                    val hwidActive = headers["x-hwid-active"]?.equals("true", ignoreCase = true) == true
                    val hwidNotSupported = headers["x-hwid-not-supported"]?.equals("true", ignoreCase = true) == true

                    val isStub = { p: ProxyProfile ->
                        p.server == "0.0.0.0" || p.name.contains("HWID", ignoreCase = true) || p.name.contains("⚠️")
                    }
                    val hasStubNodesOnly = profiles.isNotEmpty() && profiles.all(isStub)
                    val isHwidRequired = hwidNotSupported || (hwidActive && hasStubNodesOnly) || (profiles.isEmpty() && hwidActive)

                    val result = SubscriptionFetchResult(
                        profiles = profiles,
                        title = finalTitle,
                        uploadBytes = uploadBytes ?: decoded.data.uploadBytes,
                        downloadBytes = downloadBytes ?: decoded.data.downloadBytes,
                        totalBytes = totalBytes ?: decoded.data.totalBytes,
                        expireEpochSeconds = expireEpochSeconds ?: decoded.data.expireEpochSeconds,
                        updateIntervalHours = updateIntervalHours,
                        supportUrl = supportUrl,
                        webPageUrl = webPageUrl,
                        rawContent = body,
                        isHwidRequired = isHwidRequired,
                        hasStubNodesOnly = hasStubNodesOnly
                    )
                    Result.Success(result)
                }
                is Result.Error -> decoded
            }
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    suspend fun fetchWithLadder(
        urlStr: String,
        initialPreset: UserAgentPreset = UserAgentPreset.NEBULA,
        extraHeaders: Map<String, String>? = null
    ): Result<SubscriptionLadderResult> = withContext(Dispatchers.IO) {
        val ladderPresets = mutableListOf<UserAgentPreset>()
        ladderPresets.add(initialPreset)
        for (preset in listOf(UserAgentPreset.SING_BOX, UserAgentPreset.CLASH_META, UserAgentPreset.V2RAY_NG, UserAgentPreset.NEBULA)) {
            if (!ladderPresets.contains(preset)) {
                ladderPresets.add(preset)
            }
        }

        var attempts = 0
        var lastError: Throwable? = null

        for (preset in ladderPresets) {
            attempts++
            when (val res = fetch(urlStr, customUserAgent = preset.headerValue, extraHeaders = extraHeaders)) {
                is Result.Success -> {
                    if (res.data.profiles.isNotEmpty() && !res.data.hasStubNodesOnly) {
                        return@withContext Result.Success(
                            SubscriptionLadderResult(
                                winningPreset = preset,
                                fetchResult = res.data,
                                attemptsCount = attempts
                            )
                        )
                    } else if (res.data.isHwidRequired) {
                        return@withContext Result.Success(
                            SubscriptionLadderResult(
                                winningPreset = preset,
                                fetchResult = res.data,
                                attemptsCount = attempts
                            )
                        )
                    } else {
                        lastError = SubscriptionException.EmptySubscription()
                    }
                }
                is Result.Error -> {
                    if (res.exception is SecurityException || res.exception is IllegalArgumentException) {
                        return@withContext res
                    }
                    lastError = res.exception
                }
            }
        }

        Result.Error(lastError ?: SubscriptionException.EmptySubscription())
    }

    private fun decodeProfileTitle(headerVal: String): String {
        val trimmed = headerVal.trim()
        if (trimmed.startsWith("base64:", ignoreCase = true)) {
            val b64 = trimmed.substring(7).trim()
            try {
                return String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8)
            } catch (ignored: Exception) {}
        }
        return try {
            URLDecoder.decode(trimmed, "UTF-8")
        } catch (e: Exception) {
            trimmed
        }
    }

    private fun extractHostAsTitle(urlStr: String): String {
        return try {
            val uri = URI(if ("://" in urlStr) urlStr else "https://$urlStr")
            val host = uri.host ?: "Subscription"
            host.removePrefix("www.")
        } catch (e: Exception) {
            "Subscription"
        }
    }
}
