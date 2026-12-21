package app.nebula.vpn.core.proxy

import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

class LatencyRegressionTest {

    private fun sampleProfile(
        id: String = "p1",
        server: String = "1.2.3.4",
        port: Int = 443,
        tls: TlsConfig = TlsConfig(),
        transport: TransportConfig = TransportConfig()
    ) = ProxyProfile(
        id = id,
        name = "Node-$id",
        protocol = ProtocolType.VLESS,
        server = server,
        port = port,
        authSecret = "00000000-0000-0000-0000-000000000001",
        tls = tls,
        transport = transport
    )

    @Test
    fun `address validator rejects loopback unspecified FakeIP TUN and multicast while allowing emulator NAT and public IPs`() {
        val rejected = listOf(
            "",
            "   ",
            "0.0.0.0",
            "0.1.2.3",
            "127.0.0.1",
            "127.10.20.30",
            "169.254.1.1",
            "172.19.0.1",
            "172.19.0.2",
            "198.18.0.1",
            "198.19.255.254",
            "224.0.0.1",
            "255.255.255.255",
            "::",
            "::1",
            "fe80::1",
            "ff02::1",
            "localhost",
            "sub.localhost",
            "http://example.com"
        )
        for (host in rejected) {
            assertFalse("Host '$host' must be rejected", AddressValidator.isValidServerHost(host))
        }

        val accepted = listOf(
            "10.0.2.2",
            "1.1.1.1",
            "185.22.14.99",
            "vpn.example.org",
            "dual-node.nebula.test",
            "2001:4860:4860::8888"
        )
        for (host in accepted) {
            assertTrue("Host '$host' should be valid", AddressValidator.isValidServerHost(host))
        }

        assertFalse(AddressValidator.isValidServerPort(0))
        assertFalse(AddressValidator.isValidServerPort(-1))
        assertFalse(AddressValidator.isValidServerPort(65536))
        assertTrue(AddressValidator.isValidServerPort(443))
        assertTrue(AddressValidator.isValidServerPort(65535))
    }

    @Test
    fun `invalid hosts fail loudly with INVALID_ADDRESS and never produce 1-3ms`() = runBlocking {
        val probe = DefaultLatencyProbe(JvmNetworkEnvironment)
        for (badHost in listOf("0.0.0.0", "127.0.0.1", "198.18.0.5", "172.19.0.1", "localhost")) {
            val profile = sampleProfile(server = badHost, port = 443)
            try {
                probe.probe(profile, ProbeMethod.TCP_HANDSHAKE, 2000L)
                fail("Expected LatencyProbeException for $badHost")
            } catch (e: LatencyProbeException) {
                assertEquals("Wrong reason for $badHost", LatencyFailureReason.INVALID_ADDRESS, e.reason)
            }
        }
    }

    @Test
    fun `dns failure FakeIP resolution and verifySocketNotLooping reject invalid targets`() = runBlocking {
        val dnsFailEnv = object : NetworkEnvironment {
            override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> {
                throw UnknownHostException("NXDOMAIN $host")
            }
            override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean) = Socket()
        }
        val probeDnsFail = DefaultLatencyProbe(dnsFailEnv)
        try {
            probeDnsFail.probe(sampleProfile(server = "nonexistent.example"), ProbeMethod.TCP_HANDSHAKE, 2000L)
            fail("Expected DNS_ERROR")
        } catch (e: LatencyProbeException) {
            assertEquals(LatencyFailureReason.DNS_ERROR, e.reason)
        }

        val fakeIpAddr = InetAddress.getByName("198.18.12.34")
        val sock = Socket()
        try {
            dnsFailEnv.verifySocketNotLooping(sock, fakeIpAddr)
            fail("Expected FakeIP rejection in verifySocketNotLooping")
        } catch (e: LatencyProbeException) {
            assertEquals(LatencyFailureReason.INVALID_ADDRESS, e.reason)
        }
    }

    private class RedirectingLoopbackSocket : Socket() {
        private var logicalRemote: SocketAddress? = null
        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            logicalRemote = endpoint
            val port = (endpoint as InetSocketAddress).port
            super.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), timeout)
        }
        override fun getRemoteSocketAddress(): SocketAddress? = logicalRemote ?: super.getRemoteSocketAddress()
    }

    @Test
    fun `unreachable closed port returns Error REFUSED instead of small ms and loopback DNS result is rejected`() = runBlocking {
        // 1. Rogue DNS returning 127.0.0.1 must still be rejected as INVALID_ADDRESS
        val rogueDnsEnv = object : NetworkEnvironment {
            override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> =
                listOf(InetAddress.getByName("127.0.0.1"))
            override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean): Socket = Socket()
        }
        try {
            DefaultLatencyProbe(rogueDnsEnv).probe(sampleProfile(server = "rogue.example.com"), ProbeMethod.TCP_HANDSHAKE, 1000L)
            fail("Rogue loopback DNS result must be rejected")
        } catch (e: LatencyProbeException) {
            assertEquals(LatencyFailureReason.INVALID_ADDRESS, e.reason)
        }

        // 2. Closed port on a valid non-loopback destination must report Error(REFUSED) or Timeout
        val tmp = ServerSocket(0)
        val closedPort = tmp.localPort
        tmp.close()

        val fakeRemoteEnv = object : NetworkEnvironment {
            override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> =
                listOf(InetAddress.getByName("10.0.2.2"))
            override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean): Socket = RedirectingLoopbackSocket()
        }
        val tester = DefaultLatencyTester(
            probe = DefaultLatencyProbe(fakeRemoteEnv),
            dispatcher = kotlinx.coroutines.Dispatchers.IO,
            parallelism = 2,
            perServerTimeoutMs = 2000L,
            globalTimeoutMs = 5000L
        )
        val state = tester.testSingle(
            sampleProfile(id = "closed", server = "node.example.com", port = closedPort),
            ProbeMethod.TCP_HANDSHAKE,
            timeoutMs = 2000L,
            forceRefresh = true
        )
        assertTrue("Closed port must report Error or Timeout, was $state", state is ServerTestState.Error || state is ServerTestState.Timeout)
        if (state is ServerTestState.Error) {
            assertEquals(LatencyFailureReason.REFUSED, state.reason)
        }
    }

    @Test
    fun `delay sensitivity and non-VPN physical socket binding on HTTP_GET and TCP_HANDSHAKE`() = runBlocking {
        // Real local WS/HTTP mock server with 95ms artificial delay on HTTP response
        val wsServer = ServerSocket(0)
        val wsPort = wsServer.localPort
        val wsThread = thread(isDaemon = true) {
            while (!wsServer.isClosed) {
                val client = try { wsServer.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    client.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        Thread.sleep(95)
                        s.getOutputStream().write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\r\n".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }

        // Fake local HTTP proxy inbound on port localProxyPort with 110ms delay simulating through-the-node check
        val proxyServer = ServerSocket(0)
        val proxyPort = proxyServer.localPort
        val proxyHitCount = AtomicInteger(0)
        val proxyThread = thread(isDaemon = true) {
            while (!proxyServer.isClosed) {
                val client = try { proxyServer.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    client.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        val connect = reader.readLine().orEmpty().startsWith("CONNECT ")
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        if (connect) proxyHitCount.incrementAndGet()
                        Thread.sleep(110)
                        s.getOutputStream().write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }

        try {
            val directSocketBindings = AtomicInteger(0)
            val envVpnOn = object : NetworkEnvironment {
                override fun isVpnActive(): Boolean = true
                override fun activeProxyHttpPort(): Int = proxyPort
                override fun activeConnectedProfileId(): String = "active-node"
                override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> =
                    listOf(InetAddress.getByName("10.0.2.2"))
                override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean): Socket {
                    if (preferPhysicalNonVpn) directSocketBindings.incrementAndGet()
                    return RedirectingLoopbackSocket()
                }
            }

            val probe = DefaultLatencyProbe(envVpnOn)

            // 1. Probing a NON-active WS server while VPN is ON must use direct non-VPN bound socket
            // and hit that server directly (NOT ignore profile to hit cp.cloudflare.com!)
            val wsProfile = sampleProfile(
                id = "other-node",
                server = "ws.example.com",
                port = wsPort,
                transport = TransportConfig(type = TransportType.WS, path = "/ws")
            )
            val wsMs = probe.probe(wsProfile, ProbeMethod.HTTP_GET, 3000L)
            assertTrue("Expected non-VPN bound socket creation", directSocketBindings.get() >= 1)
            assertTrue("Expected real HTTP delay >= 75ms, got $wsMs ms", wsMs >= 75L)

            // 2. Probing the ACTIVE node via HTTP_GET while VPN is ON goes through the local proxy inbound
            val activeProfile = sampleProfile(id = "active-node", server = "10.0.2.2", port = wsPort)
            val start = System.nanoTime()
            val failure = runCatching { probe.probe(activeProfile, ProbeMethod.HTTP_GET, 3000L) }.exceptionOrNull()
            val throughMs = (System.nanoTime() - start) / 1_000_000L
            assertTrue("HTTPS probe must CONNECT through the local proxy", proxyHitCount.get() >= 1)
            assertTrue("A plaintext 204 cannot confirm tunnel connectivity", failure is LatencyProbeException)
            assertTrue("Expected through-proxy delay >= 85ms, got $throughMs ms", throughMs >= 85L)
        } finally {
            wsServer.close()
            proxyServer.close()
            wsThread.join(1000)
            proxyThread.join(1000)
        }
    }

    @Test
    fun `ttl cache respects 30s expiration forceRefresh and never caches failures`() = runBlocking {
        val nowMs = AtomicLong(1_000_000L)
        val calls = AtomicInteger(0)
        var shouldFailNext = false

        val fakeProbe = object : LatencyProbe {
            override suspend fun probe(profile: ProxyProfile, method: ProbeMethod, timeoutMs: Long): Long {
                val c = calls.incrementAndGet()
                if (shouldFailNext) throw LatencyProbeException(LatencyFailureReason.TIMEOUT, "timeout")
                return 80L + c
            }
        }

        val tester = DefaultLatencyTester(
            probe = fakeProbe,
            dispatcher = kotlinx.coroutines.Dispatchers.IO,
            parallelism = 2,
            perServerTimeoutMs = 2000L,
            globalTimeoutMs = 5000L,
            cacheTtlMs = 30_000L,
            clockMs = { nowMs.get() }
        )

        val p = sampleProfile(id = "cached-node")
        val s1 = tester.testSingle(p, ProbeMethod.TCP_HANDSHAKE, forceRefresh = false)
        assertTrue(s1 is ServerTestState.Ok)
        assertEquals(1, calls.get())

        // Within 30s TTL with forceRefresh = false -> cache hit
        nowMs.addAndGet(15_000L)
        val s2 = tester.testSingle(p, ProbeMethod.TCP_HANDSHAKE, forceRefresh = false)
        assertEquals(s1, s2)
        assertEquals(1, calls.get())

        // Explicit forceRefresh = true bypasses valid TTL cache
        val s3 = tester.testSingle(p, ProbeMethod.TCP_HANDSHAKE, forceRefresh = true)
        assertTrue(s3 is ServerTestState.Ok)
        assertEquals(2, calls.get())

        // Beyond 30s TTL -> expired cache triggers fresh probe
        nowMs.addAndGet(31_000L)
        val s4 = tester.testSingle(p, ProbeMethod.TCP_HANDSHAKE, forceRefresh = false)
        assertTrue(s4 is ServerTestState.Ok)
        assertEquals(3, calls.get())

        // Failure replaces cached Ok entry cleanly and is not cached
        shouldFailNext = true
        val sFail = tester.testSingle(p, ProbeMethod.TCP_HANDSHAKE, forceRefresh = true)
        assertEquals(ServerTestState.Timeout, sFail)
        assertEquals(4, calls.get())

        shouldFailNext = false
        val sRecover = tester.testSingle(p, ProbeMethod.TCP_HANDSHAKE, forceRefresh = false)
        assertTrue(sRecover is ServerTestState.Ok)
        assertEquals(5, calls.get())
    }
}
