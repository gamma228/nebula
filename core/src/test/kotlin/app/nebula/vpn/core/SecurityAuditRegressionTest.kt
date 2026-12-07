package app.nebula.vpn.core

import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.WireGuardConfig
import app.nebula.vpn.core.parser.ClashYamlParser
import app.nebula.vpn.core.parser.HttpFetchGuard
import app.nebula.vpn.core.storage.BackupManager
import app.nebula.vpn.core.storage.DesktopStorageRepository
import app.nebula.vpn.core.storage.NebulaBackupEnvelope
import app.nebula.vpn.core.storage.NebulaBackupPayload
import app.nebula.vpn.core.storage.SecretCipher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.io.path.createTempDirectory

class SecurityAuditRegressionTest {

    @Test
    fun `HttpFetchGuard blocks non-http schemes and SSRF redirects to loopback metadata and private LAN`() {
        for (badUrl in listOf("file:///etc/passwd", "ftp://example.com/sub", "jar:http://example.com!/a")) {
            try {
                HttpFetchGuard.validateInitialUrl(badUrl)
                fail("Expected scheme rejection for $badUrl")
            } catch (_: SecurityException) {
            }
        }

        val ssrfTargets = listOf(
            "http://127.0.0.1:19090/connections",
            "http://localhost:9090/proxies",
            "http://169.254.169.254/latest/meta-data/",
            "http://192.168.1.1/admin",
            "http://10.0.0.1/internal",
            "http://198.18.0.1/fakeip",
            "file:///data/data/app.nebula.vpn/databases/nebula.db"
        )
        for (target in ssrfTargets) {
            try {
                HttpFetchGuard.validateRedirectUrl("sub.provider.example", target)
                fail("Expected SSRF redirect block for $target")
            } catch (_: SecurityException) {
            }
        }

        // Same-host HTTPS redirect remains permitted
        val allowed = HttpFetchGuard.validateRedirectUrl("sub.provider.example", "https://sub.provider.example/v2/sub")
        assertEquals("https", allowed.protocol)
    }

    @Test
    fun `HttpFetchGuard aborts oversized stream before OOM`() {
        val oversized = ByteArray(2048) { 'A'.code.toByte() }
        try {
            HttpFetchGuard.readBoundedUtf8(ByteArrayInputStream(oversized), maxBytes = 1024)
            fail("Expected size cap enforcement")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("exceeds maximum safe size") == true)
        }
    }

    @Test
    fun `ClashYamlParser contains alias expansion bomb safely`() {
        val sb = StringBuilder()
        sb.appendLine("a0: &a0 [\"x\", \"x\"]")
        for (i in 1..9) {
            val prev = "a${i - 1}"
            sb.appendLine("a$i: &a$i [*$prev, *$prev, *$prev, *$prev, *$prev, *$prev, *$prev, *$prev]")
        }
        sb.appendLine("proxies: *a9")
        val res = ClashYamlParser.parse(sb.toString())
        assertTrue("YAML alias bomb must return Result.Error safely", res is Result.Error)
    }

    @Test
    fun `BackupManager enforces KDF iteration bounds against downgrade and CPU DoS`() {
        val validBackup = BackupManager.exportBackup(NebulaBackupPayload(), password = "StrongPassword!123")
        val json = Json { ignoreUnknownKeys = true }
        val env = json.decodeFromString<NebulaBackupEnvelope>(validBackup)

        val downgraded = json.encodeToString(env.copy(iterations = 100))
        try {
            BackupManager.importBackup(downgraded, password = "StrongPassword!123")
            fail("Expected rejection of weak iteration count")
        } catch (_: IllegalArgumentException) {
        }

        val dosIterations = json.encodeToString(env.copy(iterations = 50_000_000))
        try {
            BackupManager.importBackup(dosIterations, password = "StrongPassword!123")
            fail("Expected rejection of excessive KDF iteration count")
        } catch (_: IllegalArgumentException) {
        }

        val restored = BackupManager.importBackup(validBackup, password = "StrongPassword!123")
        assertEquals(1, restored.schemaVersion)
    }

    @Test
    fun `DesktopStorageRepository encrypts WireGuard PSK, Reality PBK, obfsPassword, and authSecret at rest`() = runBlocking {
        val tempDir = createTempDirectory("nebula_sec_storage_").toFile()
        try {
            val testCipher = object : SecretCipher {
                override fun encrypt(plainText: String): String = if (plainText.isEmpty()) "" else "ENC(${plainText.reversed()})"
                override fun decrypt(cipherText: String): String =
                    if (cipherText.startsWith("ENC(") && cipherText.endsWith(")")) {
                        cipherText.removePrefix("ENC(").removeSuffix(")").reversed()
                    } else cipherText
            }
            val repo = DesktopStorageRepository(baseDir = tempDir, cipher = testCipher)
            val profile = ProxyProfile(
                id = "wg-sec",
                name = "Secure WG",
                protocol = ProtocolType.WIREGUARD,
                server = "198.51.100.40",
                port = 51820,
                authSecret = "MY_RAW_WG_PRIVATE_KEY",
                obfsPassword = "MY_RAW_OBFS_PASSWORD",
                tls = TlsConfig(enabled = true, realityPublicKey = "MY_RAW_REALITY_PBK"),
                wireGuard = WireGuardConfig(
                    localAddresses = listOf("10.0.0.2/32"),
                    peerPublicKey = "PEER_PUB",
                    preSharedKey = "MY_RAW_WG_PSK"
                )
            )
            repo.saveProfile(profile)

            val onDisk = File(tempDir, "profiles.json").readText()
            assertFalse("authSecret leaked in plaintext", onDisk.contains("MY_RAW_WG_PRIVATE_KEY"))
            assertFalse("obfsPassword leaked in plaintext", onDisk.contains("MY_RAW_OBFS_PASSWORD"))
            assertFalse("realityPublicKey leaked in plaintext", onDisk.contains("MY_RAW_REALITY_PBK"))
            assertFalse("preSharedKey leaked in plaintext", onDisk.contains("MY_RAW_WG_PSK"))

            val loaded = repo.getProfileById("wg-sec")!!
            assertEquals("MY_RAW_WG_PRIVATE_KEY", loaded.authSecret)
            assertEquals("MY_RAW_OBFS_PASSWORD", loaded.obfsPassword)
            assertEquals("MY_RAW_REALITY_PBK", loaded.tls.realityPublicKey)
            assertEquals("MY_RAW_WG_PSK", loaded.wireGuard.preSharedKey)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
