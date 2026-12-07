package app.nebula.vpn.core.proxy

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

enum class PingType {
    TCP,
    HTTP
}

@Singleton
class PingTester @Inject constructor(
    private val networkEnvironment: NetworkEnvironment
) {
    constructor() : this(JvmNetworkEnvironment)

    /**
     * Measures round-trip latency to a server's TCP socket port over the physical non-VPN
     * network when available, validating resolved addresses against local/FakeIP/TUN ranges.
     * Returns latency in milliseconds, or -1 if invalid/unreachable/timeout.
     */
    suspend fun pingTcp(host: String, port: Int, timeoutMs: Int = 2500): Long = withContext(Dispatchers.IO) {
        try {
            if (!AddressValidator.isValidServerHost(host) || !AddressValidator.isValidServerPort(port)) {
                return@withContext -1L
            }

            val resolved = networkEnvironment.resolveOutsideVpn(host, preferIpv4 = true)
            for (addr in resolved) {
                if (!AddressValidator.isValidResolvedIp(addr)) continue
                try {
                    val socket = networkEnvironment.createDirectSocket(preferPhysicalNonVpn = true)
                    return@withContext socket.use { s ->
                        s.tcpNoDelay = true
                        s.soTimeout = timeoutMs
                        val startNs = System.nanoTime()
                        s.connect(InetSocketAddress(addr, port), timeoutMs)
                        networkEnvironment.verifySocketNotLooping(s, addr)
                        ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Try next resolved IP candidate
                }
            }
            -1L
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            -1L
        }
    }

    /**
     * Measures HTTP response latency to a generate_204 endpoint.
     * When the VPN tunnel is active and exposes a local HTTP/mixed proxy port, tests THROUGH
     * that proxy rather than bypassing it directly.
     * Returns latency in milliseconds, or -1 if unreachable/timeout.
     */
    suspend fun pingHttp(
        urlStr: String = "https://cp.cloudflare.com/generate_204",
        timeoutMs: Int = 3000
    ): Long = withContext(Dispatchers.IO) {
        try {
            val url = URL(urlStr)

            val proxyPort = if (networkEnvironment.isVpnActive()) networkEnvironment.activeProxyHttpPort() else null
            val proxy = proxyPort?.let { Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", it)) }

            val startNs = System.nanoTime()
            val conn = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
            try {
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.instanceFollowRedirects = false
                conn.requestMethod = "GET"
                conn.connect()
                val code = conn.responseCode
                if (code in 200..399) {
                    ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                } else {
                    -1L
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            -1L
        }
    }
}
