package app.nebula.vpn.core.windows

import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.storage.DesktopSettings
import app.nebula.vpn.core.storage.DesktopStorageRepository
import app.nebula.vpn.core.storage.SecretCipher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.file.Files

private object NoOpCipher : SecretCipher {
    override fun encrypt(plainText: String): String = plainText
    override fun decrypt(cipherText: String): String = cipherText
}

class WindowsNetworkSafetyTest {

    @Test
    fun loopbackProxyIsDetectedAndNeverBackedUpAsOriginal() {
        assertTrue(WindowsSystemProxy.isLoopbackProxyServer("127.0.0.1:2080"))
        assertTrue(WindowsSystemProxy.isLoopbackProxyServer("http://127.0.0.1:2080"))
        assertTrue(WindowsSystemProxy.isLoopbackProxyServer("localhost:10808"))
        assertTrue(WindowsSystemProxy.isLoopbackProxyServer("[::1]:2080"))
        assertFalse(WindowsSystemProxy.isLoopbackProxyServer("192.168.1.10:3128"))
        assertFalse(WindowsSystemProxy.isLoopbackProxyServer("proxy.corp.local:8080"))
        assertFalse(WindowsSystemProxy.isLoopbackProxyServer(""))

    }

    @Test
    fun logsRemoveSecretsAndAddresses() {
        val safe = DiagnosticPrivacy.redact(
            "WARN https://example.net/private-link vless://secret-id@server.test " +
                "Bearer private-secret sid=private-sid 192.0.2.1 [2001:db8::1] user.private.net"
        )
        assertTrue(safe.startsWith("WARN"))
        for (sensitive in listOf("private", "secret-id", "192.0", "db8", "example.net")) {
            assertFalse(sensitive in safe)
        }
    }

    @Test
    fun restoreOnlyTheEndpointOwnedByThisSession() {
        val dir = Files.createTempDirectory("nebula-proxy").toFile()
        val original = SystemProxyBackup(1, "localhost:3128", "corporate")
        val store = object : ProxySettingsStore {
            var current = original
            var writable = true
            override fun read() = current
            override fun write(settings: SystemProxyBackup) {
                check(writable)
                current = settings
            }
        }
        try {
            val proxy = WindowsSystemProxy(dir, store)
            assertFalse(proxy.cleanupStaleState())
            assertTrue(proxy.disableProxy())
            assertEquals(original, store.current)
            assertTrue(proxy.enableProxy(port = 2080))
            store.writable = false
            assertFalse(proxy.disableProxy())
            assertTrue(proxy.hasPendingRestore())
            store.writable = true
            assertTrue(WindowsSystemProxy(dir, store).cleanupStaleState())
            assertEquals(original, store.current)
            assertTrue(proxy.enableProxy(port = 2080))
            val userChange = SystemProxyBackup(1, "proxy.example:8080", "")
            store.current = userChange
            assertTrue(proxy.disableProxy())
            assertEquals(userChange, store.current)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun windowsDesktopConfigAvoidsFakeDnsOnMixedAndAndroidPackageRules() {
        val sampleProfile = ProxyProfile(
            id = "win-test-1",
            name = "Test Node",
            protocol = ProtocolType.SHADOWSOCKS,
            server = "example.com",
            port = 8388,
            authSecret = "test-password",
            encryption = "aes-256-gcm"
        )

        // 1. System Proxy mode: fakeDnsEnabled = true must still NOT emit dns-fakeip when isTunEnabled = false
        val proxyJson = SingBoxConfigBuilder.build(
            SingBoxConfigBuilder.BuildConfig(
                activeProfile = sampleProfile,
                isTunEnabled = false,
                localPortMixedInbound = 2080,
                fakeDnsEnabled = true,
                blockQuic = true,
                exemptWearableQuic = false,
                autoDetectInterface = false
            )
        )
        assertFalse("System Proxy mode must never emit dns-fakeip", proxyJson.contains("dns-fakeip"))
        assertFalse("Desktop config must not emit Android package_name rules", proxyJson.contains("com.google.android.gms"))
        assertTrue("System Proxy config must include mixed-in", proxyJson.contains("\"tag\": \"mixed-in\""))

        // 2. Windows TUN mode: uses direct IP bootstrap resolver to prevent Wintun DNS recursion
        val tunJson = SingBoxConfigBuilder.build(
            SingBoxConfigBuilder.BuildConfig(
                activeProfile = sampleProfile,
                isTunEnabled = true,
                localPortMixedInbound = 2080,
                fakeDnsEnabled = false,
                blockQuic = true,
                exemptWearableQuic = false,
                autoDetectInterface = true
            )
        )
        assertTrue("Windows TUN must set auto_detect_interface", tunJson.contains("\"auto_detect_interface\": true"))
        assertTrue("Windows TUN must use dns-direct-google as default_domain_resolver", tunJson.contains("\"default_domain_resolver\": \"dns-direct-google\""))
        assertFalse("Windows TUN with fakeDns=false must not emit dns-fakeip", tunJson.contains("dns-fakeip"))
        assertFalse("Desktop TUN config must not emit Android package_name rules", tunJson.contains("com.google.android.gms"))

        // Validate both configs with real sing-box.exe if present on host
        val singBox = locateSingBoxForTest()
        if (singBox != null) {
            listOf(proxyJson, tunJson).forEach { cfg ->
                val tmp = File.createTempFile("sb_win_safety_", ".json")
                try {
                    tmp.writeText(cfg)
                    val p = ProcessBuilder(singBox.absolutePath, "check", "-c", tmp.absolutePath)
                        .redirectErrorStream(true)
                        .start()
                    val out = p.inputStream.bufferedReader().readText()
                    assertEquals("sing-box check failed: $out", 0, p.waitFor())
                } finally {
                    tmp.delete()
                }
            }
        }
    }

    @Test
    fun storageSchemaV4MigrationDisablesFakeDnsAndReplaceAllDeletesProfiles() = runBlocking {
        val tempDir = Files.createTempDirectory("nebula_storage_safety_").toFile()
        try {
            // Seed legacy v3 settings with fakeDnsEnabled = true
            val legacyJson = Json { prettyPrint = true }.encodeToString(
                DesktopSettings(schemaVersion = 3, fakeDnsEnabled = true)
            )
            File(tempDir, "settings.json").writeText(legacyJson)

            val repo = DesktopStorageRepository(baseDir = tempDir, cipher = NoOpCipher)
            val migrated = repo.getSettings()
            assertEquals("Settings must migrate to schema v4", 4, migrated.schemaVersion)
            assertFalse("Legacy fakeDnsEnabled=true must migrate to false on Windows", migrated.fakeDnsEnabled)

            // Verify replaceAllProfiles genuinely removes deleted profiles (unlike merging saveProfiles)
            val p1 = ProxyProfile(id = "p1", name = "One", protocol = ProtocolType.VLESS, server = "1.1.1.1", port = 443, authSecret = "11111111-1111-1111-1111-111111111111")
            val p2 = ProxyProfile(id = "p2", name = "Two", protocol = ProtocolType.VLESS, server = "2.2.2.2", port = 443, authSecret = "22222222-2222-2222-2222-222222222222")
            repo.saveProfiles(listOf(p1, p2))
            assertEquals(2, repo.getAllProfiles().size)

            repo.replaceAllProfiles(listOf(p1))
            val remaining = repo.getAllProfiles()
            assertEquals("replaceAllProfiles must remove excluded profiles", 1, remaining.size)
            assertEquals("p1", remaining.first().id)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun realSingBoxProcessStartsAcceptsPortAndGracefullyStopsWithoutZombie() {
        val singBox = locateSingBoxForTest() ?: return // Skip only if binary absent in CI
        val tempDir = Files.createTempDirectory("nebula_singbox_graceful_").toFile()
        val testPort = 29084
        var proc: Process? = null
        try {
            val cfgJson = SingBoxConfigBuilder.build(
                SingBoxConfigBuilder.BuildConfig(
                    activeProfile = ProxyProfile(
                        id = "graceful-1",
                        name = "Graceful Test",
                        protocol = ProtocolType.SHADOWSOCKS,
                        server = "198.51.100.1",
                        port = 8388,
                        authSecret = "test-secret-1234",
                        encryption = "aes-256-gcm"
                    ),
                    isTunEnabled = false,
                    localPortMixedInbound = testPort,
                    fakeDnsEnabled = false,
                    exemptWearableQuic = false,
                    clashApiPort = 29094,
                    clashApiSecret = "test-secret"
                )
            )
            val cfgFile = File(tempDir, "test_graceful.json")
            cfgFile.writeText(cfgJson)

            proc = ProcessBuilder(singBox.absolutePath, "run", "-c", cfgFile.absolutePath)
                .directory(tempDir)
                .redirectErrorStream(true)
                .start()

            // Wait up to 3s for mixed inbound to open
            var portOpen = false
            val deadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline && proc.isAlive) {
                portOpen = try {
                    Socket().use { s ->
                        s.connect(InetSocketAddress("127.0.0.1", testPort), 200)
                        true
                    }
                } catch (_: Exception) {
                    false
                }
                if (portOpen) break
                Thread.sleep(100)
            }
            assertTrue("sing-box.exe must stay alive", proc.isAlive)
            assertTrue("sing-box.exe must listen on 127.0.0.1:$testPort", portOpen)

            // Stop gracefully via WindowsNetworkGuard
            val stopped = WindowsNetworkGuard.gracefulStopProcess(proc, timeoutMs = 4000L)
            assertTrue("sing-box.exe must terminate cleanly via WindowsNetworkGuard", stopped)
            assertFalse("sing-box.exe must not remain alive as a zombie", proc.isAlive)
        } finally {
            proc?.let { if (it.isAlive) it.destroyForcibly() }
            tempDir.deleteRecursively()
        }
    }

    private fun locateSingBoxForTest(): File? {
        val candidates = listOf(
            File("desktop/resources/windows-x64/sing-box.exe"),
            File("../desktop/resources/windows-x64/sing-box.exe"),
            File("C:/Users/User/tools/sing-box.exe")
        )
        return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 1000 }
    }
}
