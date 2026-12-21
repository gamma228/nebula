package app.nebula.vpn.core.windows

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

interface WininetNative : StdCallLibrary {
    fun InternetSetOption(hInternet: Pointer?, dwOption: Int, lpBuffer: Pointer?, dwBufferLength: Int): Boolean

    companion object {
        val INSTANCE: WininetNative by lazy {
            Native.load("wininet", WininetNative::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }
    }
}

@Serializable
data class SystemProxyBackup(
    val proxyEnable: Int,
    val proxyServer: String,
    val proxyOverride: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/** Injected so the lifecycle can be exercised without touching the user's registry. */
interface ProxySettingsStore {
    fun read(): SystemProxyBackup
    fun write(settings: SystemProxyBackup)
}

private object WinInetSettings : ProxySettingsStore {
    private const val KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings"
    private val user get() = WinReg.HKEY_CURRENT_USER

    override fun read(): SystemProxyBackup {
        fun exists(name: String) = Advapi32Util.registryValueExists(user, KEY, name)
        fun text(name: String) = if (exists(name)) Advapi32Util.registryGetStringValue(user, KEY, name) else ""
        return SystemProxyBackup(
            if (exists("ProxyEnable")) Advapi32Util.registryGetIntValue(user, KEY, "ProxyEnable") else 0,
            text("ProxyServer"), text("ProxyOverride")
        )
    }

    override fun write(settings: SystemProxyBackup) {
        // Set the address first on activation and disable first on restoration to direct mode.
        if (settings.proxyEnable == 0) Advapi32Util.registrySetIntValue(user, KEY, "ProxyEnable", 0)
        Advapi32Util.registrySetStringValue(user, KEY, "ProxyServer", settings.proxyServer)
        Advapi32Util.registrySetStringValue(user, KEY, "ProxyOverride", settings.proxyOverride)
        if (settings.proxyEnable == 1) Advapi32Util.registrySetIntValue(user, KEY, "ProxyEnable", 1)
        WininetNative.INSTANCE.InternetSetOption(null, 39, null, 0)
        WininetNative.INSTANCE.InternetSetOption(null, 37, null, 0)
    }
}

@Serializable
private data class ProxySession(val original: SystemProxyBackup, val applied: SystemProxyBackup)

class WindowsSystemProxy(
    private val stateDir: File = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Nebula"),
    private val store: ProxySettingsStore = WinInetSettings
) {
    companion object {
        const val DEFAULT_BYPASS =
            "<local>;localhost;127.*;10.*;172.16.*;172.17.*;172.18.*;172.19.*;172.20.*;172.21.*;172.22.*;172.23.*;172.24.*;172.25.*;172.26.*;172.27.*;172.28.*;172.29.*;172.30.*;172.31.*;192.168.*"

        fun isLoopbackProxyServer(proxyServer: String): Boolean {
            val s = proxyServer.trim().lowercase()
            if (s.isEmpty()) return false
            return s.startsWith("127.0.0.1:") ||
                s.startsWith("http://127.0.0.1:") ||
                s.startsWith("https://127.0.0.1:") ||
                s.startsWith("http=127.0.0.1:") ||
                s.startsWith("localhost:") ||
                s.startsWith("http://localhost:") ||
                s.startsWith("[::1]:") ||
                s == "127.0.0.1" ||
                s == "localhost"
        }

    }

    private val json = Json { ignoreUnknownKeys = true }
    private val backupFile = File(stateDir, "system_proxy_state.json")

    fun getCurrentSettings(): SystemProxyBackup = store.read()

    @Synchronized
    fun enableProxy(host: String = "127.0.0.1", port: Int, bypass: String = DEFAULT_BYPASS): Boolean {
        require(host == "127.0.0.1" && port in 1..65535)
        if (!disableProxy()) return false
        return try {
            stateDir.mkdirs()
            val applied = SystemProxyBackup(1, "$host:$port", bypass)
            val original = store.read()
            // If an older version left this exact listener enabled, never restore it to a dead port.
            val previous = if (original.proxyServer == applied.proxyServer && original.proxyEnable == 1) {
                original.copy(proxyEnable = 0, proxyServer = "")
            } else original
            val tmp = File.createTempFile("proxy-", ".tmp", stateDir)
            try {
                tmp.writeText(json.encodeToString(ProxySession(previous, applied)))
                java.nio.file.Files.move(tmp.toPath(), backupFile.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } finally {
                tmp.delete()
            }
            store.write(applied)
            check(store.read().matches(applied))
            true
        } catch (_: Exception) {
            disableProxy()
            false
        }
    }

    private fun SystemProxyBackup.matches(other: SystemProxyBackup) =
        proxyServer == other.proxyServer && proxyEnable == other.proxyEnable && proxyOverride == other.proxyOverride

    private fun loadSession(): ProxySession {
        val raw = backupFile.readText()
        val session = try {
            json.decodeFromString<ProxySession>(raw)
        } catch (_: kotlinx.serialization.SerializationException) {
            // Legacy journals stored just the original settings. Match the old port and bypass list.
            val original = json.decodeFromString<SystemProxyBackup>(raw)
            val settingsFile = File(stateDir, "settings.json")
            val port = if (settingsFile.exists()) {
                json.decodeFromString<app.nebula.vpn.core.storage.DesktopSettings>(settingsFile.readText()).mixedInboundPort
            } else 2080
            val current = store.read()
            require(current.proxyServer == "127.0.0.1:$port" && current.proxyOverride == DEFAULT_BYPASS)
            ProxySession(if (original.proxyServer == current.proxyServer)
                original.copy(proxyEnable = 0, proxyServer = "") else original, current)
        }
        val server = session.applied.proxyServer
        require(server.startsWith("127.0.0.1:") && server.substringAfter(':').toInt() in 1..65535)
        require(session.original.proxyEnable in 0..1 && session.applied.proxyEnable == 1)
        return session
    }

    @Synchronized
    fun disableProxy(): Boolean {
        if (!backupFile.exists()) return true
        return try {
            val current = store.read()
            val session = loadSession()
            // A user or another app may have changed WinINET while Nebula was running.
            if (current.proxyServer == session.applied.proxyServer) {
                val restore = session.original.copy(
                    proxyEnable = if (current.proxyEnable == 0) 0 else session.original.proxyEnable,
                    proxyOverride = if (current.proxyOverride == session.applied.proxyOverride)
                        session.original.proxyOverride else current.proxyOverride
                )
                store.write(restore)
                check(store.read().matches(restore))
            }
            backupFile.delete()
        } catch (_: Exception) {
            // Keep the journal on I/O errors for the next recovery attempt.
            false
        }
    }

    @Synchronized
    fun cleanupStaleState(): Boolean = backupFile.exists() && disableProxy()

    fun isProxyEnabled(): Boolean = runCatching { store.read().proxyEnable == 1 }.getOrDefault(false)

    fun hasPendingRestore(): Boolean = backupFile.exists()
}
