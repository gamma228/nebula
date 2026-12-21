package app.nebula.vpn.core.windows

import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.TimeUnit

class WindowsKillSwitchTest {
    private val profile = ProxyProfile(
        id = "test", name = "test", protocol = ProtocolType.VLESS, server = "vpn.example.org",
        port = 443, authSecret = "cbd273c7-8bda-4a2d-84a8-efbb1d8b6324",
        tls = TlsConfig(enabled = true, serverName = "vpn.example.org")
    )
    private val ip = InetAddress.getByName("192.0.2.7")
    private fun config(strict: Boolean = true, ipv6: Boolean = true, fake: Boolean = false) =
        Json.parseToJsonElement(SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(
            activeProfile = profile, killSwitchEnabled = strict, isTunEnabled = true, ipv6Enabled = ipv6,
            fakeDnsEnabled = fake, autoDetectInterface = true, localPortMixedInbound = 2080,
            clashApiSecret = "test-only", clashApiPort = 9090
        ))).jsonObject

    private class FakeSession : FilterSession {
        val events = mutableListOf<String>()
        var fail = false
        override fun permit(address: ByteArray, port: Int, adapter: String?) {
            assertEquals(443, port)
            assertEquals("192.0.2.7", InetAddress.getByAddress(address).hostAddress)
            check(!fail)
            events += adapter ?: "server"
        }
        override fun seal() { events += "sealed" }
        override fun close() { check(!fail); events += "closed" }
    }

    @Test fun crashAndReconnectNeverReleaseBeforeExplicitDisconnect() {
        var lookups = 0
        val fake = FakeSession()
        val guard = WindowsKillSwitch({ fake }) { lookups++; ip }
        val plan = guard.prepare(config(), profile)!!
        guard.arm(plan)
        assertEquals(ProtectionState.LOCKED, guard.state.value)
        guard.attach(plan)
        assertEquals(ProtectionState.ACTIVE, guard.state.value)
        guard.finish(true)
        assertEquals(ProtectionState.LOCKED, guard.state.value)
        assertTrue(runCatching { guard.prepare(config(strict = false), profile) }.isFailure)
        val again = guard.prepare(config(), profile)!!
        assertNotEquals(again.adapter, plan.adapter)
        assertEquals(1, lookups)
        guard.arm(again)
        guard.attach(again)
        guard.finish(false)
        guard.finish(false)
        assertEquals(ProtectionState.OFF, guard.state.value)
        assertEquals(listOf("server", plan.adapter, "sealed", "server", again.adapter, "closed"), fake.events)
    }

    @Test fun failedReconnectAndFailedReleaseKeepHandleForRecovery() {
        val fake = FakeSession()
        val guard = WindowsKillSwitch({ fake }) { ip }
        val plan = guard.prepare(config(), profile)!!
        guard.arm(plan)
        guard.finish(true)
        fake.fail = true
        assertTrue(runCatching { guard.arm(plan) }.isFailure)
        guard.finish(true)
        assertEquals(ProtectionState.LOCKED, guard.state.value)
        assertTrue(runCatching { guard.finish(false) }.isFailure)
        assertEquals(ProtectionState.ERROR, guard.state.value)
        assertTrue(guard.held)
        fake.fail = false
        guard.finish(false)
        assertFalse(guard.held)
    }

    @Test fun numericEndpointsDoNotDisableTlsVerification() {
        for (name in listOf("", "vpn.example.org")) {
            val server = profile.copy(server = "192.0.2.7", tls = TlsConfig(enabled = true, serverName = name))
            val cfg = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = server))
            val proxy = Json.parseToJsonElement(cfg).jsonObject.getValue("outbounds").jsonArray.first().jsonObject
            val tls = proxy.getValue("tls").jsonObject
            assertNull(tls["insecure"])
            assertEquals(name.ifEmpty { server.server }, tls["server_name"]?.jsonPrimitive?.content)
        }
        val guard = WindowsKillSwitch({ error("unused") }) { ip }
        assertTrue(runCatching { guard.prepare(config(), profile.copy(tls = profile.tls.copy(insecure = true))) }.isFailure)
    }

    @Test fun noSilentDowngradeOnMissingFilterEngine() {
        val guard = WindowsKillSwitch({ error("engine") }) { ip }
        assertNull(guard.prepare(config(false), profile))
        val plan = guard.prepare(config(), profile)!!
        assertTrue(runCatching { guard.arm(plan) }.isFailure)
        assertFalse(guard.held)
    }

    @Test fun strictConfigPinsTheEndpointPreservesSniAndHasNoDirectDnsOrRouting() {
        val guard = WindowsKillSwitch({ error("unused") }) { ip }
        val binary = WindowsCoreController.resolveDefaultSingBoxBinary()
        for (v6 in listOf(false, true)) for (fake in listOf(false, true)) {
            val plan = guard.prepare(config(ipv6 = v6, fake = fake), profile)!!
            val json = plan.config
            assertFalse(json.contains("dns-local"))
            assertFalse(json.contains("dns-direct"))
            assertFalse(json.contains("\"direct\""))
            assertTrue(json.contains("\"server\":\"192.0.2.7\""))
            assertTrue(json.contains("\"server_name\":\"vpn.example.org\""))
            assertTrue(json.contains("\"final\":\"dns-remote-doh\""))
            assertTrue(json.contains(plan.adapter))
            assertEquals(v6, json.contains("fdfe:"))
            assertEquals(fake, json.contains("dns-fakeip"))
            if (WindowsNetworkGuard.isWindows() && binary.isFile) {
                check(SingBoxBinaryVerifier.verifySingBox(binary))
                val checker = ProcessBuilder(binary.absolutePath, "check", "-c", "stdin")
                    .redirectErrorStream(true).start()
                try {
                    checker.outputStream.bufferedWriter().use { it.write(json) }
                    assertTrue(checker.waitFor(10, TimeUnit.SECONDS))
                    assertEquals(checker.inputStream.bufferedReader().readText(), 0, checker.exitValue())
                } finally { checker.destroyForcibly() }
            }
        }
    }
}
