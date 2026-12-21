package app.nebula.vpn.desktop

import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.storage.DesktopStorageRepository
import app.nebula.vpn.core.windows.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.*
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Explicit integration test on a disposable Windows VM, never enabled by a normal build.
 * Uses the VM's selected profile, never a hard-coded endpoint or credential. Avoid remote
 * desktop sessions. The test deliberately interrupts the VM's external connections.
 */
class WindowsTunRecoveryTest {
    private fun port() = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    private fun tcp(ip: String) = runCatching {
        Socket(Proxy.NO_PROXY).use { it.connect(InetSocketAddress(ip, 443), 2200) }
    }.isSuccess

    private fun exitAddress(): String? = runCatching {
        val url = URL("https://api4.ipify.org/?probe=" + UUID.randomUUID())
        val conn = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 5000
            conn.readTimeout = 7000
            conn.setRequestProperty("Connection", "close")
            conn.inputStream.use { it.readNBytes(64).decodeToString().trim() }
                .takeIf { it.matches(Regex("[0-9.]+")) }
        } finally { conn.disconnect() }
    }.getOrNull()

    @Test(timeout = 180000) fun blockOnCoreExitThenRestore() {
        assumeTrue(System.getenv("NEBULA_DISPOSABLE_VM_TUN") == "1")
        check(WindowsNetworkGuard.isWindows() && WindowsNetworkGuard.isProcessElevated())
        val source = File(System.getenv("APPDATA"), "Nebula")
        check(!File(source, "active_session.json").exists())
        val temp = Files.createTempDirectory("nebula-tun-check-").toFile()
        val copy = File(temp, "profiles.json")
        val core = WindowsCoreController(workingDir = temp)
        val v4 = "1.1.1.1"
        val v6 = "2606:4700:4700::1111"
        try {
            File(source, "profiles.json").copyTo(copy)
            val storage = DesktopStorageRepository(temp)
            val profile = runBlocking {
                val id = checkNotNull(storage.getSelectedProfileId()) { "Select a VM test profile first" }
                checkNotNull(storage.getProfileById(id))
            }
            copy.delete()
            check(tcp(v4))
            val direct = checkNotNull(exitAddress())
            val before6 = tcp(v6)
            val mixed = port()
            val api = generateSequence { port() }.first { it != mixed }
            fun start() {
                val config = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(
                    activeProfile = profile, isTunEnabled = true, autoDetectInterface = true,
                    killSwitchEnabled = true, ipv6Enabled = true, fakeDnsEnabled = false,
                    localPortMixedInbound = mixed, clashApiPort = api, clashApiSecret = UUID.randomUUID().toString()
                ))
                check(runBlocking { core.start(profile, config) }.isSuccess)
                check(core.protectionState.value == ProtectionState.ACTIVE)
                check(checkNotNull(exitAddress()) != direct) { "VPN IPv4 exit not verified" }
            }
            fun disconnect() {
                check(runBlocking { core.stop() }.isSuccess)
                check(core.protectionState.value == ProtectionState.OFF)
                check(!core.isRunning() && !core.sessionFile.exists())
                check(tcp(v4) && exitAddress() == direct)
                if (before6) check(tcp(v6))
            }
            start()
            println("IPv6 available before=$before6 viaTunnel=${tcp(v6)}")
            disconnect()
            start()
            val pid = Json.parseToJsonElement(core.sessionFile.readText()).jsonObject.getValue("pid").jsonPrimitive.long
            val owned = ProcessHandle.current().children().use { children ->
                children.filter { it.pid() == pid }.findFirst().orElseThrow()
            }
            check(File(owned.info().command().orElseThrow()).canonicalFile == core.singBoxBinary.canonicalFile)
            check(owned.destroyForcibly())
            owned.onExit().get(6, TimeUnit.SECONDS)
            repeat(3) {
                check(!tcp(v4) && !tcp(v6)) { "Unexpected direct connection during lock" }
                Thread.sleep(150)
            }
            runBlocking { withTimeout(12000) { core.connectionState.first { it is ConnectionState.Failed } } }
            check(core.protectionState.value == ProtectionState.LOCKED)
            start()
            disconnect()
        } finally {
            runBlocking { core.stop() }
            copy.delete()
            temp.delete()
        }
    }
}
