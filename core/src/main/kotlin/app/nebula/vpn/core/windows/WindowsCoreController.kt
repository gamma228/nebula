package app.nebula.vpn.core.windows

import app.nebula.vpn.core.contract.CoreController
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TrafficStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.TimeUnit
import app.nebula.vpn.core.clash.ClashApiClient
import app.nebula.vpn.core.parser.HttpFetchGuard

@Serializable
data class SessionLock(
    val pid: Long,
    val profileId: String,
    val mode: String,
    val startTimeMs: Long = System.currentTimeMillis(),
    val processStartedAt: Long? = null
)

class WindowsCoreController(
    val singBoxBinary: File = resolveDefaultSingBoxBinary(),
    val workingDir: File = resolveDefaultWorkingDir(),
    val systemProxy: WindowsSystemProxy = WindowsSystemProxy(workingDir),
    @Volatile var clashApiPort: Int = 9090,
    @Volatile var clashApiSecret: String = ""
) : CoreController {

    companion object {
        fun resolveDefaultWorkingDir(): File {
            val appData = System.getenv("APPDATA") ?: System.getProperty("user.home")
            val dir = File(appData, "Nebula")
            dir.mkdirs()
            return dir
        }

        fun resolveDefaultSingBoxBinary(): File {
            // The packaged application layout takes precedence over user data and the current directory.
            System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let {
                return File(it, "sing-box.exe")
            }
            return listOf(
                File("desktop/resources/windows-x64/sing-box.exe"),
                File("resources/windows-x64/sing-box.exe"),
                File("../desktop/resources/windows-x64/sing-box.exe"),
                File("app/resources/sing-box.exe"),
                File(resolveDefaultWorkingDir(), "sing-box.exe")
            ).firstOrNull { it.isFile }?.absoluteFile ?: File(resolveDefaultWorkingDir(), "sing-box.exe")
        }
    }

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()
    private val guard = WindowsKillSwitch({ WindowsFilters.open(singBoxBinary) })
    val protectionState = guard.state

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    override val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _logsFlow = MutableStateFlow<List<String>>(emptyList())
    val logsFlow: StateFlow<List<String>> = _logsFlow.asStateFlow()

    @Volatile private var childProcess: Process? = null
    private var statsJob: Job? = null
    @Volatile var activeProxyPort: Int? = null
        private set
    @Volatile private var lastStartedProfile: ProxyProfile? = null
    @Volatile private var lastStartedWasTun: Boolean = false
    @Volatile var repairedStaleStateOnInit: Boolean = false
        private set

    private val logBufferLock = Any()
    private val logRingBuffer = ArrayDeque<String>(240)

    val activeConfigFile: File = File(workingDir, "active_config.json")
    val sessionFile: File = File(workingDir, "active_session.json")

    init {
        repairedStaleStateOnInit = cleanupStaleSession()
    }

    fun getRecentLogs(): List<String> {
        synchronized(logBufferLock) {
            return logRingBuffer.toList()
        }
    }

    fun clearLogs() {
        synchronized(logBufferLock) {
            logRingBuffer.clear()
            _logsFlow.value = emptyList()
        }
    }

    private fun appendLog(line: String) {
        synchronized(logBufferLock) {
            if (logRingBuffer.size >= 200) {
                logRingBuffer.removeFirst()
            }
            logRingBuffer.addLast(DiagnosticPrivacy.redact(line))
            _logsFlow.value = logRingBuffer.toList()
        }
    }

    override fun isRunning(): Boolean {
        return childProcess?.isAlive == true
    }

    override suspend fun start(profile: ProxyProfile, configJson: String): Result<Unit> {
        return lifecycleMutex.withLock {
            startInternal(profile, configJson)
        }
    }

    private suspend fun startInternal(profile: ProxyProfile, configJson: String): Result<Unit> {
        val previouslyProtected = guard.held
        if (childProcess != null) {
            val stopped = stopInternal(keepLocked = previouslyProtected)
            if (stopped.isFailure) return stopped
        }
        var spawnedProc: Process? = null
        return try {
            _connectionState.value = ConnectionState.Connecting
            val root = json.parseToJsonElement(configJson).jsonObject
            val inbounds = root.getValue("inbounds").jsonArray.map { it.jsonObject }
            val isTun = inbounds.any { it["type"]?.jsonPrimitive?.content == "tun" }
            val modeStr = if (isTun) "TUN" else "SYSTEM_PROXY"
            val mixed = inbounds.firstOrNull {
                it["type"]?.jsonPrimitive?.content == "mixed" && it["listen"]?.jsonPrimitive?.content == "127.0.0.1"
            }
            val parsedPort = requireNotNull(mixed?.get("listen_port")?.jsonPrimitive?.content?.toIntOrNull()) {
                "A local mixed inbound is required"
            }
            val api = root["experimental"]?.jsonObject?.get("clash_api")?.jsonObject
            val controller = api?.get("external_controller")?.jsonPrimitive?.content.orEmpty()
            val secret = api?.get("secret")?.jsonPrimitive?.content.orEmpty()
            require(controller.startsWith("127.0.0.1:") && secret.isNotBlank()) { "Authenticated local API required" }
            val apiPort = controller.substringAfter(':').toInt()
            require(apiPort in 1024..65535 && parsedPort in 1024..65535 && parsedPort != apiPort) {
                "Choose distinct local API and proxy ports"
            }

            // 1. Fail fast if TUN mode requested without Administrator privileges on Windows
            if (isTun && WindowsNetworkGuard.isWindows() && !WindowsNetworkGuard.isProcessElevated()) {
                throw IllegalStateException(
                    "TUN mode requires Administrator privileges on Windows. Run Nebula as Administrator or switch to System Proxy mode."
                )
            }

            if (isTun) {
                val driver = File(singBoxBinary.parentFile, "wintun.dll")
                check(SingBoxBinaryVerifier.verifyWintun(driver)) { "Wintun verification failed" }
            }
            val plan = guard.prepare(root, profile)
            val actualConfig = plan?.config ?: configJson
            checkConfig(actualConfig)
            // Refuse to probe an existing listener or send the new session token to it.
            for (port in listOf(parsedPort, apiPort)) {
                java.net.ServerSocket().use { socket ->
                    socket.reuseAddress = false
                    socket.bind(InetSocketAddress("127.0.0.1", port))
                }
            }
            clearLogs()
            lastStartedProfile = profile
            lastStartedWasTun = isTun
            clashApiPort = apiPort
            clashApiSecret = secret
            activeProxyPort = parsedPort

            // sing-box accepts -c stdin. No profile secrets in arguments or temporary files.
            if (plan != null) guard.arm(plan)
            val proc = ProcessBuilder(singBoxBinary.absolutePath, "run", "-c", "stdin")
                .directory(workingDir).redirectErrorStream(true).start()
            spawnedProc = proc
            childProcess = proc
            val pid = proc.pid()
            val startedAt = proc.info().startInstant().orElse(null)?.toEpochMilli()
            sessionFile.writeText(json.encodeToString(SessionLock(pid, profile.id, modeStr, processStartedAt = startedAt)))

            // 5. Log stream reader thread
            Thread({
                try {
                    val reader = BufferedReader(InputStreamReader(proc.inputStream))
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        line?.let { appendLog(it) }
                    }
                } catch (_: Exception) {}
            }, "SingBox-LogReader-$pid").start()

            proc.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(actualConfig) }
            check(waitForCoreReadiness(proc, parsedPort) && proc.isAlive) {
                "Local proxy or control API did not start. Check the configured ports."
            }
            if (plan != null) {
                guard.attach(plan)
                check(proc.isAlive) { "VPN core stopped during tunnel initialization" }
            }
            if (!isTun) {
                check(systemProxy.enableProxy(port = parsedPort)) { "Windows could not apply the system proxy" }
            }

            // Serialize crash cleanup with start/stop so an old process cannot undo a new session.
            proc.onExit().thenAccept { deadProc ->
                scope.launch {
                    lifecycleMutex.withLock {
                        if (childProcess === deadProc) {
                            stopInternal(keepLocked = true)
                            val message = "Connection terminated unexpectedly (code " + deadProc.exitValue() + ")"
                            appendLog(message)
                            _connectionState.value = ConnectionState.Failed(message)
                        }
                    }
                }
            }

            // 9. Start traffic stats polling
            startStatsPolling()

            _connectionState.value = ConnectionState.Connected(profileName = profile.name)
            Result.success(Unit)
        } catch (e: Exception) {
            if (spawnedProc != null || guard.held) {
                // Once the new core has been launched, even an early crash is fail-closed.
                stopInternal(keepLocked = previouslyProtected || spawnedProc != null)
            } else {
                activeProxyPort = null
                lastStartedProfile = null
                lastStartedWasTun = false
                clashApiSecret = ""
            }
            _connectionState.value = ConnectionState.Failed(e.message ?: "Failed to start sing-box")
            Result.failure(e)
        }
    }

    private fun checkConfig(configJson: String) {
        check(SingBoxBinaryVerifier.verifySingBox(singBoxBinary)) { "sing-box verification failed" }
        val checker = ProcessBuilder(singBoxBinary.absolutePath, "check", "-c", "stdin")
            .directory(workingDir).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            checker.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(configJson) }
            check(checker.waitFor(15, TimeUnit.SECONDS) && checker.exitValue() == 0) {
                "sing-box rejected the configuration. Check profile and routing settings."
            }
        } finally {
            if (checker.isAlive) checker.destroyForcibly()
        }
    }

    private suspend fun waitForCoreReadiness(proc: Process, mixedPort: Int): Boolean {
        val deadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < deadline && proc.isAlive) {
            val listening = try {
                Socket().use { s ->
                    s.connect(InetSocketAddress("127.0.0.1", mixedPort), 200)
                    true
                }
            } catch (_: Exception) {
                false
            }
            if (listening && ClashApiClient.isReachable(clashApiPort, clashApiSecret)) return true
            delay(100L)
        }
        return false
    }

    override suspend fun stop(): Result<Unit> {
        return lifecycleMutex.withLock {
            stopInternal()
        }
    }

    private fun stopInternal(keepLocked: Boolean = false): Result<Unit> {
        _connectionState.value = ConnectionState.Disconnecting
        statsJob?.cancel()
        val result = runCatching {
            val restored = systemProxy.disableProxy()
            val proc = childProcess
            if (proc != null && proc.isAlive) {
                check(WindowsNetworkGuard.gracefulStopProcess(proc)) { "Could not stop the VPN process" }
            }
            childProcess = null
            if (keepLocked) guard.finish(keepLocked = true)
            sessionFile.delete()
            if (lastStartedWasTun) runCatching { WindowsNetworkGuard.flushDnsCache() }
            if (!keepLocked) guard.finish(keepLocked = false)
            lastStartedWasTun = false
            lastStartedProfile = null
            clashApiSecret = ""
            activeProxyPort = null
            _trafficStats.value = TrafficStats()
            check(restored) { "Could not restore the system proxy. Check Windows proxy settings." }
        }
        _connectionState.value = result.exceptionOrNull()?.let { ConnectionState.Failed(it.message.orEmpty()) }
            ?: ConnectionState.Disconnected
        return result
    }

    override suspend fun reloadConfig(newConfigJson: String): Result<Unit> {
        return lifecycleMutex.withLock {
            try {
                checkConfig(newConfigJson)
                // Stop current process and restart preserving active profile metadata
                val currentProfile = lastStartedProfile ?: ProxyProfile(
                    id = "reloaded",
                    name = "Nebula",
                    protocol = app.nebula.vpn.core.model.ProtocolType.VLESS,
                    server = "127.0.0.1",
                    port = 443,
                    authSecret = "00000000-0000-0000-0000-000000000000"
                )
                startInternal(currentProfile, newConfigJson)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        val port = clashApiPort
        val secret = clashApiSecret
        statsJob = scope.launch {
            var lastDownload: Long = 0
            var lastUpload: Long = 0
            var lastTimeMs: Long = System.currentTimeMillis()

            while (isActive && isRunning()) {
                try {
                    val url = URL("http://127.0.0.1:$port/connections")
                    val conn = url.openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.useCaches = false
                    conn.connectTimeout = 800
                    conn.readTimeout = 800
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("Authorization", "Bearer $secret")
                    try {
                        if (conn.responseCode != 200) throw java.io.IOException("Local API unavailable")

                        val body = HttpFetchGuard.readBoundedUtf8(conn.inputStream)
                        val root = json.decodeFromString<JsonObject>(body)
                        val dlTotal = root["downloadTotal"]?.jsonPrimitive?.longOrNull ?: 0L
                        val ulTotal = root["uploadTotal"]?.jsonPrimitive?.longOrNull ?: 0L
                        val connsArray = root["connections"]?.jsonArray
                        val activeCount = connsArray?.size ?: 0

                        val now = System.currentTimeMillis()
                        val elapsedSec = ((now - lastTimeMs) / 1000.0).coerceAtLeast(0.5)

                        val dlSpeed = if (lastDownload > 0 && dlTotal >= lastDownload) {
                            ((dlTotal - lastDownload) / elapsedSec).toLong()
                        } else 0L

                        val ulSpeed = if (lastUpload > 0 && ulTotal >= lastUpload) {
                            ((ulTotal - lastUpload) / elapsedSec).toLong()
                        } else 0L

                        lastDownload = dlTotal
                        lastUpload = ulTotal
                        lastTimeMs = now

                        if (!isActive) return@launch
                        _trafficStats.value = TrafficStats(
                            uploadSpeedBps = ulSpeed,
                            downloadSpeedBps = dlSpeed,
                            totalUploadBytes = ulTotal,
                            totalDownloadBytes = dlTotal,
                            memoryUsageBytes = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(),
                            activeConnections = activeCount
                        )
                    } finally {
                        conn.disconnect()
                    }
                } catch (_: Exception) {
                    // Ignore transient network poll failures
                }
                delay(1000)
            }
        }
    }

    /**
     * Restore only a recorded proxy session and processes with a matching path and start time.
     * Returns true if any stale state was detected and automatically repaired.
     */
    @Synchronized
    fun cleanupStaleSession(): Boolean {
        var repaired = false
        try {
            if (sessionFile.exists()) {
                val lock = try {
                    json.decodeFromString<SessionLock>(sessionFile.readText())
                } catch (_: Exception) { null }

                if (lock != null && lock.pid > 0) {
                    repaired = WindowsNetworkGuard.gracefulStopByPid(lock.pid, singBoxBinary, lock.processStartedAt)
                    if (repaired && lock.mode == "TUN") WindowsNetworkGuard.flushDnsCache()
                }
                sessionFile.delete()
            }
            if (activeConfigFile.exists()) {
                scrubAndDeleteFile(activeConfigFile)
            }
        } catch (e: Exception) {
            System.err.println("Warning: Error during stale session cleanup: ${e.message}")
        }
        return systemProxy.cleanupStaleState() || repaired
    }

    private fun scrubAndDeleteFile(file: File) {
        // Old releases persisted the active configuration. Delete the entry without following links.
        java.nio.file.Files.deleteIfExists(file.toPath())
    }
}
