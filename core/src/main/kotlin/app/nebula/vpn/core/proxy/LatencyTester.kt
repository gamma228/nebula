package app.nebula.vpn.core.proxy

import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TransportType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

sealed interface ServerTestState {
    data object Pending : ServerTestState
    data object Testing : ServerTestState
    data class Ok(val latencyMs: Long, val method: ProbeMethod) : ServerTestState
    data object Timeout : ServerTestState
    data class Error(
        val message: String,
        val reason: LatencyFailureReason = LatencyFailureReason.PROXY_ERROR
    ) : ServerTestState
}

enum class ProbeMethod {
    TCP_HANDSHAKE,
    TLS_HANDSHAKE,
    HTTP_GET
}

data class BatchTestProgress(
    val completed: Int = 0,
    val total: Int = 0,
    val isRunning: Boolean = false,
    val currentServerStates: Map<String, ServerTestState> = emptyMap()
)

interface LatencyProbe {
    suspend fun probe(profile: ProxyProfile, method: ProbeMethod, timeoutMs: Long): Long
}

@Singleton
class DefaultLatencyProbe @Inject constructor(
    private val networkEnvironment: NetworkEnvironment
) : LatencyProbe {

    constructor() : this(JvmNetworkEnvironment)

    override suspend fun probe(profile: ProxyProfile, method: ProbeMethod, timeoutMs: Long): Long = withContext(Dispatchers.IO) {
        val tMs = timeoutMs.toInt().coerceAtLeast(100)

        if (!AddressValidator.isValidServerHost(profile.server) || !AddressValidator.isValidServerPort(profile.port)) {
            throw LatencyProbeException(
                LatencyFailureReason.INVALID_ADDRESS,
                "Invalid server address ${AddressValidator.maskHost(profile.server)}:${profile.port}"
            )
        }

        // When VPN is ON and user probes the active node using HTTP_GET, run the end-to-end
        // through-the-node HTTP check via the local mixed/HTTP inbound rather than bypassing TUN.
        if (method == ProbeMethod.HTTP_GET &&
            networkEnvironment.isVpnActive() &&
            profile.id == networkEnvironment.activeConnectedProfileId()
        ) {
            val proxyPort = networkEnvironment.activeProxyHttpPort()
            if (proxyPort != null) {
                return@withContext probeThroughLocalProxy(proxyPort, tMs)
            }
        }

        val candidates = try {
            networkEnvironment.resolveOutsideVpn(profile.server, preferIpv4 = true)
        } catch (e: LatencyProbeException) {
            throw e
        } catch (e: UnknownHostException) {
            throw LatencyProbeException(
                LatencyFailureReason.DNS_ERROR,
                "DNS resolution failed for ${AddressValidator.maskHost(profile.server)}",
                e
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw LatencyProbeException(
                LatencyFailureReason.DNS_ERROR,
                e.message ?: "DNS error",
                e
            )
        }

        var lastError: Throwable? = null
        val deadlineNs = System.nanoTime() + tMs * 1_000_000L

        for (candidate in candidates) {
            val remainingMs = ((deadlineNs - System.nanoTime()) / 1_000_000L).toInt()
            if (remainingMs <= 0) {
                throw LatencyProbeException(LatencyFailureReason.TIMEOUT, "Probe timed out")
            }

            try {
                return@withContext probeCandidate(candidate, profile, method, remainingMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                // Only fall back to another resolved IP (e.g. IPv6/IPv4 mismatch) for transport errors;
                // invalid/looping/policy addresses must fail immediately.
                if (e is LatencyProbeException &&
                    (e.reason == LatencyFailureReason.INVALID_ADDRESS ||
                        e.reason == LatencyFailureReason.TLS_ERROR ||
                        e.reason == LatencyFailureReason.POLICY_BLOCKED)
                ) {
                    throw e
                }
            }
        }

        throw mapProbeException(lastError ?: LatencyProbeException(LatencyFailureReason.UNREACHABLE, "Unreachable"))
    }

    private suspend fun probeCandidate(
        candidate: InetAddress,
        profile: ProxyProfile,
        method: ProbeMethod,
        timeoutMs: Int
    ): Long {
        if (!AddressValidator.isValidResolvedIp(candidate)) {
            throw LatencyProbeException(
                LatencyFailureReason.INVALID_ADDRESS,
                "Rejected non-routable resolved IP ${AddressValidator.maskHost(candidate.hostAddress.orEmpty())}"
            )
        }

        val socket = networkEnvironment.createDirectSocket(preferPhysicalNonVpn = true)
        return socket.use { rawSocket ->
            rawSocket.tcpNoDelay = true
            rawSocket.soTimeout = timeoutMs

            val startNs = System.nanoTime()
            rawSocket.connect(InetSocketAddress(candidate, profile.port), timeoutMs)
            networkEnvironment.verifySocketNotLooping(rawSocket, candidate)

            when (method) {
                ProbeMethod.TCP_HANDSHAKE -> elapsedMs(startNs)

                ProbeMethod.TLS_HANDSHAKE -> {
                    if (!profile.tls.enabled) {
                        elapsedMs(startNs)
                    } else {
                        performTlsHandshake(rawSocket, profile, timeoutMs).use {
                            elapsedMs(startNs)
                        }
                    }
                }

                ProbeMethod.HTTP_GET -> {
                    if (profile.tls.enabled) {
                        performTlsHandshake(rawSocket, profile, timeoutMs).use { sslSock ->
                            if (profile.transport.type == TransportType.WS ||
                                profile.transport.type == TransportType.HTTP_UPGRADE
                            ) {
                                sendDirectHttpProbe(sslSock, profile)
                            }
                            elapsedMs(startNs)
                        }
                    } else if (profile.transport.type == TransportType.WS ||
                        profile.transport.type == TransportType.HTTP_UPGRADE
                    ) {
                        sendDirectHttpProbe(rawSocket, profile)
                        elapsedMs(startNs)
                    } else {
                        elapsedMs(startNs)
                    }
                }
            }
        }
    }

    private fun performTlsHandshake(rawSocket: Socket, profile: ProxyProfile, timeoutMs: Int): SSLSocket {
        val rawSni = profile.tls.serverName.ifEmpty { profile.server }.trim()
        val sniHost = if (AddressValidator.isNumericIp(rawSni)) "" else rawSni
        val allowUnverified = isUnverifiedTlsAllowed(profile, sniHost)
        val factory = createSslSocketFactory(allowUnverified)
        val sslSocket = factory.createSocket(
            rawSocket,
            sniHost.ifEmpty { profile.server },
            profile.port,
            true
        ) as SSLSocket
        sslSocket.soTimeout = timeoutMs
        try {
            val params = sslSocket.sslParameters ?: SSLParameters()
            if (sniHost.isNotEmpty()) {
                params.serverNames = listOf(SNIHostName(sniHost))
            }
            if (!allowUnverified) {
                params.endpointIdentificationAlgorithm = "HTTPS"
            }
            sslSocket.sslParameters = params
        } catch (_: Exception) {
            // Best effort SNI assignment for exotic hostnames
        }
        sslSocket.startHandshake()
        if (!sslSocket.session.isValid) {
            throw LatencyProbeException(LatencyFailureReason.TLS_ERROR, "Invalid TLS session")
        }
        return sslSocket
    }

    private fun sendDirectHttpProbe(socket: Socket, profile: ProxyProfile) {
        val rawHost = profile.transport.host.ifBlank {
            profile.tls.serverName.ifBlank { profile.server }
        }
        val hostHeader = rawHost.filterNot { it == '\r' || it == '\n' || it.isISOControl() }.trim()
        val rawPath = profile.transport.path.filterNot { it == '\r' || it == '\n' || it.isWhitespace() || it.isISOControl() }
        val path = rawPath.ifBlank { "/" }.let {
            if (it.startsWith("/")) it else "/$it"
        }
        val req = buildString {
            append("GET ").append(path).append(" HTTP/1.1\r\n")
            append("Host: ").append(hostHeader).append("\r\n")
            if (profile.transport.type == TransportType.WS) {
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
            } else {
                append("Connection: close\r\n")
            }
            append("User-Agent: Nebula-Probe/1.0\r\n\r\n")
        }
        val out = socket.getOutputStream()
        out.write(req.toByteArray(Charsets.US_ASCII))
        out.flush()

        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
        val statusLine = reader.readLine()
            ?: throw LatencyProbeException(LatencyFailureReason.PROXY_ERROR, "Empty HTTP response from server")
        if (!statusLine.startsWith("HTTP/")) {
            throw LatencyProbeException(LatencyFailureReason.PROXY_ERROR, "Unexpected HTTP response: $statusLine")
        }
    }

    private fun probeThroughLocalProxy(proxyPort: Int, timeoutMs: Int): Long {
        val urls = listOf(
            "http://cp.cloudflare.com/generate_204",
            "http://connectivitycheck.gstatic.com/generate_204"
        )
        var lastError: Throwable? = null
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
        for (target in urls) {
            val startNs = System.nanoTime()
            val conn = (URL(target).openConnection(proxy) as HttpURLConnection)
            try {
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.instanceFollowRedirects = false
                conn.requestMethod = "GET"
                conn.connect()
                val code = conn.responseCode
                if (code in 200..399) {
                    return elapsedMs(startNs)
                }
                lastError = LatencyProbeException(LatencyFailureReason.PROXY_ERROR, "Through-proxy HTTP $code")
            } catch (e: Exception) {
                lastError = mapProbeException(e)
            } finally {
                conn.disconnect()
            }
        }
        throw mapProbeException(lastError ?: LatencyProbeException(LatencyFailureReason.UNREACHABLE, "Through-proxy probe failed"))
    }

    private fun isUnverifiedTlsAllowed(profile: ProxyProfile, sniHost: String): Boolean {
        return profile.tls.insecure ||
            profile.tls.realityPublicKey.isNotEmpty() ||
            (AddressValidator.isNumericIp(profile.server) && sniHost.isNotEmpty())
    }

    private fun createSslSocketFactory(allowUnverified: Boolean): SSLSocketFactory {
        if (!allowUnverified) {
            return SSLSocketFactory.getDefault() as SSLSocketFactory
        }
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
        )
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, trustAll, SecureRandom())
        return ctx.socketFactory
    }

    private fun elapsedMs(startNs: Long): Long {
        val diffNs = System.nanoTime() - startNs
        return (diffNs / 1_000_000L).coerceAtLeast(1L)
    }

    private fun mapProbeException(t: Throwable): Throwable {
        return when (t) {
            is CancellationException -> t
            is LatencyProbeException -> t
            is SocketTimeoutException -> LatencyProbeException(LatencyFailureReason.TIMEOUT, t.message ?: "Timed out", t)
            is UnknownHostException -> LatencyProbeException(LatencyFailureReason.DNS_ERROR, t.message ?: "DNS error", t)
            is SSLException -> LatencyProbeException(LatencyFailureReason.TLS_ERROR, t.message ?: "TLS handshake failed", t)
            is ConnectException -> {
                val msg = t.message.orEmpty().lowercase()
                val reason = if ("refused" in msg) LatencyFailureReason.REFUSED else LatencyFailureReason.UNREACHABLE
                LatencyProbeException(reason, t.message ?: "Connection failed", t)
            }
            else -> LatencyProbeException(LatencyFailureReason.UNREACHABLE, t.message ?: "Probe failed", t)
        }
    }
}

interface LatencyTester {
    val progress: StateFlow<BatchTestProgress>

    suspend fun testBatch(
        profiles: List<ProxyProfile>,
        method: ProbeMethod = ProbeMethod.TCP_HANDSHAKE,
        perServerTimeoutMs: Long = 5000L,
        globalTimeoutMs: Long = 30000L,
        forceRefresh: Boolean = true
    )

    suspend fun testSingle(
        profile: ProxyProfile,
        method: ProbeMethod = ProbeMethod.TCP_HANDSHAKE,
        timeoutMs: Long = 5000L,
        forceRefresh: Boolean = true
    ): ServerTestState {
        testBatch(
            profiles = listOf(profile),
            method = method,
            perServerTimeoutMs = timeoutMs,
            globalTimeoutMs = (timeoutMs + 2000L).coerceAtLeast(5000L),
            forceRefresh = forceRefresh
        )
        return progress.value.currentServerStates[profile.id] ?: ServerTestState.Timeout
    }

    fun cancel()
}

@Singleton
class DefaultLatencyTester(
    private val probe: LatencyProbe,
    private val dispatcher: CoroutineDispatcher,
    private val parallelism: Int,
    private val perServerTimeoutMs: Long,
    private val globalTimeoutMs: Long,
    private val cacheTtlMs: Long = 30_000L,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L }
) : LatencyTester {

    @Inject
    constructor(probe: LatencyProbe) : this(
        probe = probe,
        dispatcher = Dispatchers.IO,
        parallelism = 6,
        perServerTimeoutMs = 5000L,
        globalTimeoutMs = 45000L,
        cacheTtlMs = 30_000L
    )

    private data class CachedProbeResult(
        val state: ServerTestState.Ok,
        val server: String,
        val port: Int,
        val timestampMs: Long
    )

    private val _progress = MutableStateFlow(BatchTestProgress())
    override val progress: StateFlow<BatchTestProgress> = _progress.asStateFlow()
    private val resultCache = ConcurrentHashMap<String, CachedProbeResult>()

    private var activeBatchJob: Job? = null

    override suspend fun testBatch(
        profiles: List<ProxyProfile>,
        method: ProbeMethod,
        perServerTimeoutMs: Long,
        globalTimeoutMs: Long,
        forceRefresh: Boolean
    ): Unit = withContext(dispatcher) {
        cancel()

        val initialStates: MutableMap<String, ServerTestState> = profiles.associate {
            it.id to (ServerTestState.Pending as ServerTestState)
        }.toMutableMap()
        _progress.value = BatchTestProgress(
            completed = 0,
            total = profiles.size,
            isRunning = true,
            currentServerStates = HashMap(initialStates)
        )

        val semaphore = Semaphore(parallelism)
        var completedCount = 0
        var lastEmitTime = 0L

        fun maybeEmitProgress(force: Boolean = false) {
            val now = clockMs()
            if (force || now - lastEmitTime >= 150L) {
                lastEmitTime = now
                _progress.value = BatchTestProgress(
                    completed = completedCount,
                    total = profiles.size,
                    isRunning = true,
                    currentServerStates = HashMap(initialStates)
                )
            }
        }

        val job = coroutineContext[Job]
        activeBatchJob = job

        try {
            withTimeoutOrNull(globalTimeoutMs) {
                profiles.map { profile ->
                    async(dispatcher) {
                        if (!isActive) return@async
                        val cacheKey = "${profile.id}:${method.name}"
                        if (!forceRefresh && cacheTtlMs > 0L) {
                            val cached = resultCache[cacheKey]
                            val ageMs = if (cached != null) clockMs() - cached.timestampMs else Long.MAX_VALUE
                            if (cached != null &&
                                cached.server == profile.server &&
                                cached.port == profile.port &&
                                ageMs in 0L until cacheTtlMs
                            ) {
                                synchronized(initialStates) {
                                    initialStates[profile.id] = cached.state
                                    completedCount++
                                    maybeEmitProgress(force = false)
                                }
                                return@async
                            }
                        }

                        semaphore.withPermit {
                            if (!isActive) return@withPermit
                            synchronized(initialStates) {
                                initialStates[profile.id] = ServerTestState.Testing
                                maybeEmitProgress(force = false)
                            }

                            val state = try {
                                withTimeout(perServerTimeoutMs) {
                                    val ms = probe.probe(profile, method, perServerTimeoutMs)
                                    if (ms >= 0) {
                                        val okState = ServerTestState.Ok(ms, method)
                                        if (cacheTtlMs > 0L) {
                                            resultCache[cacheKey] = CachedProbeResult(
                                                state = okState,
                                                server = profile.server,
                                                port = profile.port,
                                                timestampMs = clockMs()
                                            )
                                        }
                                        okState
                                    } else {
                                        resultCache.remove(cacheKey)
                                        ServerTestState.Timeout
                                    }
                                }
                            } catch (e: TimeoutCancellationException) {
                                resultCache.remove(cacheKey)
                                ServerTestState.Timeout
                            } catch (e: LatencyProbeException) {
                                resultCache.remove(cacheKey)
                                if (e.reason == LatencyFailureReason.TIMEOUT) {
                                    ServerTestState.Timeout
                                } else {
                                    ServerTestState.Error(e.message ?: e.reason.name, e.reason)
                                }
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                resultCache.remove(cacheKey)
                                when (e) {
                                    is SocketTimeoutException -> ServerTestState.Timeout
                                    is UnknownHostException -> ServerTestState.Error(e.message ?: "DNS error", LatencyFailureReason.DNS_ERROR)
                                    is SSLException -> ServerTestState.Error(e.message ?: "TLS handshake failed", LatencyFailureReason.TLS_ERROR)
                                    is ConnectException -> ServerTestState.Error(e.message ?: "Connection refused", LatencyFailureReason.REFUSED)
                                    else -> ServerTestState.Error(e.message ?: "Failed", LatencyFailureReason.PROXY_ERROR)
                                }
                            }

                            synchronized(initialStates) {
                                initialStates[profile.id] = state
                                completedCount++
                                maybeEmitProgress(force = false)
                            }
                        }
                    }
                }.awaitAll()
            }
        } finally {
            synchronized(initialStates) {
                initialStates.forEach { (id, state) ->
                    if (state is ServerTestState.Testing || state is ServerTestState.Pending) {
                        initialStates[id] = ServerTestState.Timeout
                    }
                }
                _progress.value = _progress.value.copy(
                    isRunning = false,
                    completed = completedCount,
                    currentServerStates = HashMap(initialStates)
                )
            }
            activeBatchJob = null
        }
        Unit
    }

    override fun cancel() {
        activeBatchJob?.cancel()
        activeBatchJob = null
        val current = _progress.value
        val cleaned = current.currentServerStates.mapValues { (_, state) ->
            if (state is ServerTestState.Testing) ServerTestState.Timeout else state
        }
        _progress.value = current.copy(isRunning = false, currentServerStates = cleaned)
    }
}
