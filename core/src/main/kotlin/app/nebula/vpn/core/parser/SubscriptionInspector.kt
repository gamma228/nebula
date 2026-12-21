package app.nebula.vpn.core.parser

import app.nebula.vpn.core.model.Result
import java.nio.charset.StandardCharsets

object SubscriptionInspector {

    data class InspectionReport(
        val httpStatus: Int,
        val httpMessage: String,
        val redirectsFollowed: Int,
        val selectedHeaders: Map<String, String>,
        val bodySizeBytes: Int,
        val detectedFormat: String,
        val parsedProxiesByProtocol: Map<String, Int>,
        val totalParsedCount: Int,
        val totalSkippedCount: Int,
        val maskedBodySnippet: String,
        val rawBody: String = ""
    ) {
        fun formatReport(): String {
            val sb = StringBuilder()
            sb.appendLine("=== Subscription Inspection Report ===")
            sb.appendLine("HTTP Status: $httpStatus $httpMessage")
            sb.appendLine("Redirects Followed: $redirectsFollowed")
            sb.appendLine("Selected Response Headers:")
            if (selectedHeaders.isEmpty()) {
                sb.appendLine("  (None found)")
            } else {
                selectedHeaders.forEach { (k, v) ->
                    sb.appendLine("  $k: $v")
                }
            }
            sb.appendLine("Body Size: $bodySizeBytes bytes")
            sb.appendLine("Detected Format: $detectedFormat")
            sb.appendLine("Parsed Proxies per Protocol:")
            if (parsedProxiesByProtocol.isEmpty()) {
                sb.appendLine("  (None)")
            } else {
                parsedProxiesByProtocol.forEach { (proto, count) ->
                    sb.appendLine("  $proto: $count")
                }
            }
            sb.appendLine("Total Parsed: $totalParsedCount, Skipped: $totalSkippedCount")
            sb.appendLine("First 200 Characters (Sanitized):")
            sb.appendLine("--- BEGIN SNIPPET ---")
            sb.appendLine(maskedBodySnippet)
            sb.appendLine("--- END SNIPPET ---")
            return sb.toString()
        }
    }

    fun inspect(
        urlStr: String,
        userAgent: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): Result<InspectionReport> {
        return try {
            val response = SubscriptionTransport.get(urlStr, userAgent, extraHeaders, inspectErrors = true)
            val selectedHeaders = response.headers.filterKeys {
                it in setOf("content-type", "content-encoding", "content-length", "subscription-userinfo",
                    "profile-title", "profile-update-interval", "support-url") || "hwid" in it || "device" in it
            }.mapValues { (name, value) ->
                if ("hwid" in name || "device" in name || name == "support-url") "present" else value
            }
            val rawBody = response.body
            val bodyBytes = rawBody.toByteArray(StandardCharsets.UTF_8).size
            val detectedFormat = detectFormat(rawBody)

            val parsedCounts = mutableMapOf<String, Int>()
            var totalParsed = 0
            var totalSkipped = 0

            // Try decoding to count parsed vs skipped
            when (val decodeResult = SubscriptionDecoder.decode(rawBody, selectedHeaders)) {
                is Result.Success -> {
                    totalParsed = decodeResult.data.profiles.size
                    decodeResult.data.profiles.forEach { p ->
                        val proto = p.protocol.name
                        parsedCounts[proto] = (parsedCounts[proto] ?: 0) + 1
                    }
                }
                is Result.Error -> {
                    totalParsed = 0
                }
            }

            val snippet = maskSensitiveData(rawBody).take(200)

            Result.Success(
                InspectionReport(
                    httpStatus = response.status,
                    httpMessage = response.message,
                    redirectsFollowed = response.redirects,
                    selectedHeaders = selectedHeaders,
                    bodySizeBytes = bodyBytes,
                    detectedFormat = detectedFormat,
                    parsedProxiesByProtocol = parsedCounts,
                    totalParsedCount = totalParsed,
                    totalSkippedCount = totalSkipped,
                    maskedBodySnippet = snippet,
                    rawBody = rawBody
                )
            )
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    fun detectFormat(body: String): String {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return "EMPTY"
        if (trimmed.startsWith("<!DOCTYPE html", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            trimmed.contains("<head>", ignoreCase = true)
        ) {
            return "HTML_PAGE"
        }
        if (trimmed.startsWith("proxies:") || trimmed.contains("\nproxies:") || trimmed.contains("proxy-groups:")) {
            return "CLASH_YAML"
        }
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            if (trimmed.contains("\"outbounds\"")) {
                return if (trimmed.contains("\"inbounds\"") || trimmed.contains("\"route\"")) "SING_BOX_JSON" else "XRAY_JSON"
            }
            if (trimmed.contains("\"servers\"")) {
                return "SIP008_SHADOWSOCKS_JSON"
            }
            return "GENERIC_JSON"
        }
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            return "JSON_ARRAY"
        }
        val isBase64 = isBase64String(trimmed)
        if (isBase64) {
            return "BASE64_SHARE_LINKS"
        }
        if (trimmed.contains("vless://") || trimmed.contains("vmess://") || trimmed.contains("trojan://") ||
            trimmed.contains("ss://") || trimmed.contains("hy2://") || trimmed.contains("hysteria2://")
        ) {
            return "PLAIN_SHARE_LINKS"
        }
        return "UNKNOWN_TEXT"
    }

    private fun isBase64String(input: String): Boolean {
        val cleaned = input.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        if (cleaned.length < 16) return false
        val base64Pattern = Regex("^[A-Za-z0-9+/=_-]+$")
        return base64Pattern.matches(cleaned)
    }

    fun maskSensitiveData(input: String): String {
        var s = input
        // Mask full HTTP/HTTPS URLs to guarantee tokens, paths, and domains never leak
        s = s.replace(Regex("https?://[^\\s\"']+"), "[URL_REDACTED]")
        // Mask UUIDs
        s = s.replace(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"), "[UUID]")
        // Mask IPv4
        s = s.replace(Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b"), "[IPV4]")
        // Mask IPv6
        s = s.replace(Regex("\\b(?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}\\b"), "[IPV6]")
        // Mask passwords in URLs (e.g. trojan://pass@host:port or vless://uuid@host:port)
        s = s.replace(Regex("://([^@:]+)(:[^@]+)?@([^:/?#]+)"), "://[AUTH]@\$3")
        // Mask secret parameters in query strings
        s = s.replace(Regex("(pbk|sid|password|secret|key|uuid|token)=([^&\\s#]+)"), "\$1=****")
        // Mask potential domain names (2+ labels with common TLDs)
        s = s.replace(Regex("([a-zA-Z0-9-]+\\.)+(live|com|net|org|xyz|online|site|ru|io|me|app)"), "[DOMAIN]")
        return s
    }
}
