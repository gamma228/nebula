package app.nebula.vpn.core.proxy

import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Structured classification of latency probe failures so UI and callers never
 * treat an invalid host, DNS failure, timeout, or routing loop as "1–3 ms".
 */
enum class LatencyFailureReason {
    INVALID_ADDRESS,
    DNS_ERROR,
    TIMEOUT,
    REFUSED,
    UNREACHABLE,
    TLS_ERROR,
    PROXY_ERROR,
    POLICY_BLOCKED
}

class LatencyProbeException(
    val reason: LatencyFailureReason,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Validates server hosts, ports, and resolved IP addresses against bogus local,
 * unspecified, FakeIP, TUN subnet, link-local, and multicast ranges.
 */
object AddressValidator {

    private val ipv4Regex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
    private val domainLabelRegex = Regex("""^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$""")

    fun isValidServerPort(port: Int): Boolean = port in 1..65535

    fun isValidServerHost(host: String): Boolean {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || trimmed.length > 253) return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        if ("://" in trimmed || "/" in trimmed || "?" in trimmed || "#" in trimmed) return false

        val clean = trimmed.removePrefix("[").removeSuffix("]")
        if (clean.isEmpty()) return false

        val lower = clean.lowercase()
        if (lower == "localhost" || lower.endsWith(".localhost") || lower == "localhost.localdomain") {
            return false
        }

        if (isNumericIp(clean)) {
            val addr = parseNumericIpOrNull(clean) ?: return false
            return isValidResolvedIp(addr)
        }

        if (clean.startsWith('.') || clean.endsWith('.')) return false
        val labels = clean.split('.')
        if (labels.any { it.isEmpty() }) return false

        // Non-ASCII internationalized domain names are allowed if non-empty and whitespace-free;
        // pure ASCII labels must obey LDH rules.
        return labels.all { label ->
            if (label.all { it.code < 128 }) {
                domainLabelRegex.matches(label)
            } else {
                label.length <= 63
            }
        }
    }

    fun isNumericIp(host: String): Boolean {
        val clean = host.trim().removePrefix("[").removeSuffix("]")
        if (clean.isEmpty()) return false
        val m = ipv4Regex.matchEntire(clean)
        if (m != null) {
            return m.groupValues.drop(1).all { it.toIntOrNull() in 0..255 }
        }
        return clean.contains(':')
    }

    fun parseNumericIpOrNull(host: String): InetAddress? {
        val clean = host.trim().removePrefix("[").removeSuffix("]").substringBefore('%')
        if (!isNumericIp(clean)) return null
        return try {
            val m = ipv4Regex.matchEntire(clean)
            if (m != null) {
                val bytes = ByteArray(4) { idx -> m.groupValues[idx + 1].toInt().toByte() }
                InetAddress.getByAddress(bytes)
            } else {
                InetAddress.getByName(clean)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns true iff [address] is a plausible remote proxy endpoint or resolved peer IP.
     * Rejects 0.0.0.0/8, 127.0.0.0/8, 169.254.0.0/16, TUN local 172.19.0.0/30,
     * sing-box FakeIP 198.18.0.0/15, multicast >= 224.0.0.0, ::, ::1, fe80::/10, ff00::/8.
     */
    fun isValidResolvedIp(address: InetAddress, allowLoopback: Boolean = false): Boolean {
        if (!allowLoopback && address.isLoopbackAddress) return false
        if (address.isAnyLocalAddress || address.isLinkLocalAddress || address.isMulticastAddress) return false

        val bytes = address.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF

            if (b0 == 0) return false // 0.0.0.0/8
            if (!allowLoopback && b0 == 127) return false // 127.0.0.0/8
            if (b0 == 169 && b1 == 254) return false // Link-local
            if (b0 == 172 && b1 == 19 && b2 == 0 && b3 in 0..3) return false // TUN subnet 172.19.0.0/30
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return false // FakeIP 198.18.0.0/15
            if (b0 >= 224) return false // Multicast / reserved / broadcast
            return true
        }

        if (bytes.size == 16) {
            if (bytes.all { it.toInt() == 0 }) return false // ::
            val isLoopbackV6 = (0..14).all { bytes[it].toInt() == 0 } && bytes[15].toInt() == 1
            if (!allowLoopback && isLoopbackV6) return false

            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return false // fe80::/10 link-local
            if (b0 == 0xFF) return false // ff00::/8 multicast

            // IPv4-mapped IPv6 ::ffff:a.b.c.d
            val isV4Mapped = (0..9).all { bytes[it].toInt() == 0 } &&
                (bytes[10].toInt() and 0xFF) == 0xFF &&
                (bytes[11].toInt() and 0xFF) == 0xFF
            if (isV4Mapped) {
                val v4 = InetAddress.getByAddress(bytes.copyOfRange(12, 16))
                return isValidResolvedIp(v4, allowLoopback = allowLoopback)
            }
            return true
        }

        return false
    }

    fun maskHost(host: String): String {
        val clean = host.trim()
        if (clean.isEmpty()) return "<empty>"
        val m = ipv4Regex.matchEntire(clean)
        if (m != null) {
            return "${m.groupValues[1]}.x.x.${m.groupValues[4]}"
        }
        val dot = clean.indexOf('.')
        return if (dot > 1) {
            clean.take(2) + "***" + clean.substring(dot)
        } else {
            clean.take(1) + "***"
        }
    }
}

/**
 * Abstraction over OS networking so probes work cleanly both on Android (with non-VPN physical
 * network binding via ConnectivityManager when TUN is active) and on JVM/Desktop tests.
 */
interface NetworkEnvironment {
    fun isVpnActive(): Boolean = false
    fun activeProxyHttpPort(): Int? = null
    fun activeConnectedProfileId(): String? = null

    /**
     * Resolves [host] to validated IP addresses, preferring a non-VPN physical network
     * when VPN is active so direct server probes do not resolve through FakeDNS/TUN.
     */
    suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean = true): List<InetAddress>

    /**
     * Creates a socket bound to a physical non-VPN network when available/required.
     */
    suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean = true): Socket

    /**
     * Post-connect sanity check confirming the socket did not get routed to a local,
     * loopback, FakeIP, or TUN interface address.
     */
    fun verifySocketNotLooping(socket: Socket, expectedAddress: InetAddress) {
        val remote = (socket.remoteSocketAddress as? InetSocketAddress)?.address ?: expectedAddress
        if (!AddressValidator.isValidResolvedIp(remote)) {
            throw LatencyProbeException(
                LatencyFailureReason.INVALID_ADDRESS,
                "Resolved peer IP ${AddressValidator.maskHost(remote.hostAddress.orEmpty())} rejected as local/FakeIP"
            )
        }
        val local = socket.localAddress
        if (local != null) {
            val localBytes = local.address
            val isTunLocal = localBytes.size == 4 &&
                (localBytes[0].toInt() and 0xFF) == 172 &&
                (localBytes[1].toInt() and 0xFF) == 19 &&
                (localBytes[2].toInt() and 0xFF) == 0 &&
                (localBytes[3].toInt() and 0xFF) in 0..3
            if (isTunLocal) {
                throw LatencyProbeException(
                    LatencyFailureReason.UNREACHABLE,
                    "Direct probe socket routed via TUN interface instead of physical network"
                )
            }
        }
    }
}

object JvmNetworkEnvironment : NetworkEnvironment {
    override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> {
        val numeric = AddressValidator.parseNumericIpOrNull(host)
        val raw = if (numeric != null) {
            listOf(numeric)
        } else {
            InetAddress.getAllByName(host).toList()
        }
        val valid = raw.filter { AddressValidator.isValidResolvedIp(it) }
        if (valid.isEmpty()) {
            throw LatencyProbeException(
                LatencyFailureReason.INVALID_ADDRESS,
                "No valid routable address resolved for ${AddressValidator.maskHost(host)}"
            )
        }
        return if (preferIpv4) {
            valid.sortedBy { if (it is Inet4Address) 0 else 1 }
        } else {
            valid.sortedBy { if (it is Inet6Address) 0 else 1 }
        }
    }

    override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean): Socket = Socket()
}
