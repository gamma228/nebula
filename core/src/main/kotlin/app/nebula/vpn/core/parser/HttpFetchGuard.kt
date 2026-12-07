package app.nebula.vpn.core.parser

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Security guardrails for HTTP subscription fetching:
 * 1. Enforces strictly `http` or `https` schemes (blocks `file://`, `ftp://`, `jar:` confusion).
 * 2. Prevents SSRF via cross-origin HTTP 3xx redirects to loopback, link-local (cloud metadata
 *    169.254.169.254), unspecified, FakeIP, TUN, or RFC1918 private LAN addresses.
 * 3. Enforces a hard decompressed byte cap (default 16 MiB) to defeat GZIP / response bombs.
 */
object HttpFetchGuard {

    const val DEFAULT_MAX_RESPONSE_BYTES: Int = 16 * 1024 * 1024 // 16 MiB

    fun validateInitialUrl(urlStr: String): URL {
        val uri = URI(urlStr)
        val scheme = uri.scheme?.lowercase()
            ?: throw SecurityException("Missing URL scheme")
        if (scheme != "http" && scheme != "https") {
            throw SecurityException("Disallowed URL scheme: $scheme")
        }
        val host = uri.host
        if (host.isNullOrBlank()) {
            throw IllegalArgumentException("Missing URL host")
        }
        return uri.toURL()
    }

    fun validateRedirectUrl(initialHost: String, redirectUrlStr: String): URL {
        val target = validateInitialUrl(redirectUrlStr)
        val targetHost = target.host ?: throw SecurityException("Redirect missing host")
        if (targetHost.equals(initialHost, ignoreCase = true)) {
            return target
        }

        val lower = targetHost.lowercase().removePrefix("[").removeSuffix("]")
        if (lower == "localhost" || lower.endsWith(".localhost") || lower.endsWith(".local") || lower.endsWith(".internal")) {
            throw SecurityException("Blocked redirect to local host: $targetHost")
        }

        val resolved = runCatching { InetAddress.getAllByName(targetHost) }.getOrNull()
        if (resolved != null) {
            for (addr in resolved) {
                if (isPrivateOrSpecialRedirectIp(addr)) {
                    throw SecurityException("Blocked SSRF redirect to non-public address")
                }
            }
        }
        return target
    }

    private fun isPrivateOrSpecialRedirectIp(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isMulticastAddress || addr.isSiteLocalAddress) {
            return true
        }
        if (addr is Inet4Address) {
            val b = addr.address
            val o0 = b[0].toInt() and 0xFF
            val o1 = b[1].toInt() and 0xFF
            // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 198.18.0.0/15 (FakeIP), >=224.0.0.0
            if (o0 == 0 || o0 >= 224) return true
            if (o0 == 100 && o1 in 64..127) return true
            if (o0 == 198 && (o1 == 18 || o1 == 19)) return true
        } else {
            val b = addr.address
            if (b.size == 16) {
                val b0 = b[0].toInt() and 0xFF
                // fc00::/7 Unique Local IPv6
                if ((b0 and 0xFE) == 0xFC) return true
            }
        }
        return false
    }

    fun readBoundedUtf8(stream: InputStream, maxBytes: Int = DEFAULT_MAX_RESPONSE_BYTES): String {
        stream.use { input ->
            val out = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Subscription response exceeds maximum safe size (${maxBytes / (1024 * 1024)} MB)")
                }
                out.write(buffer, 0, read)
            }
            return String(out.toByteArray(), StandardCharsets.UTF_8)
        }
    }
}
