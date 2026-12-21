package app.nebula.vpn.core.windows

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.win32.W32APIOptions
import java.io.File
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.concurrent.TimeUnit

interface Shell32AdminNative : Library {
    fun IsUserAnAdmin(): Boolean

    companion object {
        val INSTANCE: Shell32AdminNative? by lazy {
            runCatching {
                Native.load("shell32", Shell32AdminNative::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }.getOrNull()
        }
    }
}

interface Kernel32CtrlNative : Library {
    fun GenerateConsoleCtrlEvent(dwCtrlEvent: Int, dwProcessGroupId: Int): Boolean

    companion object {
        const val CTRL_C_EVENT = 0
        const val CTRL_BREAK_EVENT = 1

        val INSTANCE: Kernel32CtrlNative? by lazy {
            runCatching {
                Native.load("kernel32", Kernel32CtrlNative::class.java, W32APIOptions.DEFAULT_OPTIONS)
            }.getOrNull()
        }
    }
}

data class NetworkRepairStep(
    val id: String,
    val title: String,
    val details: String,
    val ok: Boolean,
    val requiresAdmin: Boolean = false
)

data class NetworkRepairReport(
    val isElevated: Boolean,
    val steps: List<NetworkRepairStep>,
    val internetReachable: Boolean
) {
    val allSucceeded: Boolean get() = steps.all { it.ok }
}

/**
 * Windows networking safety & recovery layer.
 * Prevents orphaned WinINET proxies, stuck FakeDNS cache, and orphaned sing-box TUN NRPT rules
 * that survive process termination or Windows reboots.
 */
object WindowsNetworkGuard {

    private const val NRPT_REG_PATH =
        "SYSTEM\\CurrentControlSet\\Services\\Dnscache\\Parameters\\DnsPolicyConfig"

    fun isWindows(): Boolean =
        System.getProperty("os.name", "").contains("Windows", ignoreCase = true)

    /**
     * Returns true if the current JVM process has Windows Administrator privileges
     * (required for Wintun TUN creation and HKLM NRPT cleanup).
     */
    fun isProcessElevated(): Boolean {
        if (!isWindows()) return false
        return try {
            Shell32AdminNative.INSTANCE?.IsUserAnAdmin() ?: false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Gracefully stops a child process on Windows before falling back to TerminateProcess.
     *
     * CRITICAL: On Windows, Java's `Process.destroy()` calls `TerminateProcess()` (hard SIGKILL),
     * preventing sing-box from cleaning up Wintun routes, adapter DNS, and HKLM NRPT rules!
     * We instead signal graceful termination (CTRL_BREAK_EVENT / isolated AttachConsole CTRL_C_EVENT),
     * wait up to [timeoutMs] for sing-box to run its Go signal teardown, and only force-kill if hung.
     */
    fun gracefulStopProcess(proc: Process, timeoutMs: Long = 4000L): Boolean {
        if (!proc.isAlive) return true
        val pid = runCatching { proc.pid() }.getOrDefault(-1L)

        if (!isWindows()) {
            runCatching { proc.destroy() }
            if (runCatching { proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
                return true
            }
            runCatching { proc.destroyForcibly() }
            runCatching { proc.waitFor(1500L, TimeUnit.MILLISECONDS) }
            return !proc.isAlive
        }

        // 1. Try direct CTRL_BREAK_EVENT for process-group children (safe for parent JVM)
        if (pid > 0) {
            runCatching {
                Kernel32CtrlNative.INSTANCE?.GenerateConsoleCtrlEvent(
                    Kernel32CtrlNative.CTRL_BREAK_EVENT,
                    pid.toInt()
                )
            }
            if (runCatching { proc.waitFor(500L, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
                return true
            }

            // 2. Send CTRL_C_EVENT / CTRL_BREAK_EVENT via an isolated helper process that attaches
            //    to the child's console without touching the parent Nebula JVM process.
            sendConsoleInterruptIsolated(pid)
            val remainingMs = (timeoutMs - 500L).coerceAtLeast(1000L)
            if (runCatching { proc.waitFor(remainingMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
                return true
            }

            // 3. Soft taskkill (WM_CLOSE) as secondary graceful attempt
            runCatching {
                val tk = ProcessBuilder("taskkill", "/PID", pid.toString(), "/T")
                    .redirectErrorStream(true)
                    .start()
                tk.waitFor(1200L, TimeUnit.MILLISECONDS)
            }
            if (runCatching { proc.waitFor(800L, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
                return true
            }
        }

        // 4. Last resort: force terminate if truly hung
        runCatching { proc.destroyForcibly() }
        runCatching { proc.waitFor(1500L, TimeUnit.MILLISECONDS) }
        return !proc.isAlive
    }

    /**
     * Gracefully stops a lingering sing-box process by PID (from a previous crashed session).
     */
    fun gracefulStopByPid(pid: Long, binary: File, startedAt: Long?, timeoutMs: Long = 3000L): Boolean {
        if (pid <= 0) return true
        val handleOpt = ProcessHandle.of(pid)
        if (handleOpt.isEmpty) return true
        val handle = handleOpt.get()
        val info = handle.info()
        if (startedAt == null || info.startInstant().orElse(null)?.toEpochMilli() != startedAt ||
            !info.command().orElse("").equals(binary.absolutePath, ignoreCase = true)) return false

        if (isWindows()) {
            sendConsoleInterruptIsolated(pid)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (handle.isAlive && System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(100L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }

        if (handle.isAlive) {
            runCatching { handle.destroyForcibly() }
        }
        return !handle.isAlive
    }

    private fun sendConsoleInterruptIsolated(pid: Long) {
        if (!isWindows() || pid <= 0) return
        try {
            // Tiny inline PowerShell helper running in its own process so AttachConsole +
            // GenerateConsoleCtrlEvent NEVER affects the parent Nebula JVM.
            val psScript = """
                ${'$'}sig = @'
                using System;
                using System.Runtime.InteropServices;
                public static class CtrlSender {
                    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool FreeConsole();
                    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool AttachConsole(uint dwProcessId);
                    [DllImport("kernel32.dll")] public static extern uint GetConsoleProcessList([Out] uint[] ids, uint count);
                    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool SetConsoleCtrlHandler(IntPtr HandlerRoutine, bool Add);
                    [DllImport("kernel32.dll", SetLastError = true)] public static extern bool GenerateConsoleCtrlEvent(uint dwCtrlEvent, uint dwProcessGroupId);
                    public static void Send(uint pid) {
                        FreeConsole();
                        if (AttachConsole(pid)) {
                            // A console signal targets every attached process. Only signal a private console.
                            uint[] ids = new uint[2];
                            if (GetConsoleProcessList(ids, 2) != 2 || Array.IndexOf(ids, pid) < 0) return;
                            SetConsoleCtrlHandler(IntPtr.Zero, true);
                            GenerateConsoleCtrlEvent(0, 0);
                            System.Threading.Thread.Sleep(150);
                            FreeConsole();
                        }
                    }
                }
'@
                Add-Type -TypeDefinition ${'$'}sig -ErrorAction SilentlyContinue
                [CtrlSender]::Send($pid)
            """.trimIndent()
            val proc = ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-WindowStyle", "Hidden",
                "-Command", psScript
            ).redirectErrorStream(true).start()
            proc.waitFor(1800L, TimeUnit.MILLISECONDS)
            if (proc.isAlive) proc.destroyForcibly()
        } catch (_: Exception) {
            // Ignore helper failures; caller falls back cleanly
        }
    }

    /**
     * Flushes Windows DNS Client cache (`ipconfig /flushdns`) so stale FakeDNS (198.18.x.x)
     * or TUN DNS entries are immediately evicted after disconnect.
     */
    fun flushDnsCache(): Boolean {
        if (!isWindows()) return true
        return try {
            val proc = ProcessBuilder("ipconfig", "/flushdns")
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(3000L, TimeUnit.MILLISECONDS)
            if (!finished) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Detects orphaned sing-box / 172.19.0.* NRPT DNS policy subkeys in HKLM.
     * These rules persist across Windows reboots if sing-box TUN with strict_route was hard-killed.
     */
    fun findOrphanedSingBoxNrptKeys(): List<String> {
        if (!isWindows()) return emptyList()
        return try {
            if (!Advapi32Util.registryKeyExists(WinReg.HKEY_LOCAL_MACHINE, NRPT_REG_PATH)) {
                return emptyList()
            }
            val subkeys = Advapi32Util.registryGetKeys(WinReg.HKEY_LOCAL_MACHINE, NRPT_REG_PATH)
            val orphaned = mutableListOf<String>()
            for (key in subkeys) {
                val full = "$NRPT_REG_PATH\\$key"
                val comment = runCatching {
                    Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, full, "Comment")
                }.getOrDefault("")
                val genericServers = runCatching {
                    Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, full, "GenericDNSServers")
                }.getOrDefault("")
                val nameMatch = key.contains("sing-box", ignoreCase = true) ||
                    key.contains("nebula", ignoreCase = true) ||
                    comment.contains("sing-box", ignoreCase = true) ||
                    genericServers.contains("172.19.0.")
                if (nameMatch) {
                    orphaned.add(key)
                }
            }
            orphaned
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Recovery never assumes a route, DNS policy or WinHTTP proxy belongs to this process. */
    fun repairWindowsNetwork(systemProxy: WindowsSystemProxy = WindowsSystemProxy()): NetworkRepairReport {
        val elevated = isProcessElevated()
        val steps = mutableListOf<NetworkRepairStep>()
        val restored = systemProxy.disableProxy()
        steps.add(NetworkRepairStep(
            "wininet_proxy", "WinINET",
            if (restored) "No pending Nebula proxy changes" else "Check Windows proxy settings",
            restored
        ))
        val possiblePolicies = findOrphanedSingBoxNrptKeys()
        if (possiblePolicies.isNotEmpty()) {
            steps.add(NetworkRepairStep(
                "nrpt_rules", "DNS Policy Table (NRPT)",
                "Review ${possiblePolicies.size} matching DNS policies. Ownership unknown, left unchanged.", false
            ))
        }

        // 5. Flush Windows DNS cache
        val dnsOk = flushDnsCache()
        steps.add(
            NetworkRepairStep(
                id = "dns_flush",
                title = "Windows DNS Cache",
                details = if (dnsOk) "Flushed Windows Dnscache (FakeDNS/stale entries cleared)" else "Could not flush DNS cache",
                ok = dnsOk
            )
        )

        // 6. Verify direct internet connectivity (no proxy)
        val directReachable = checkDirectInternetReachable()
        steps.add(
            NetworkRepairStep(
                id = "direct_internet",
                title = "Direct Internet Connectivity",
                details = if (directReachable) {
                    "Direct HTTPS connectivity verified (HTTP 204)"
                } else {
                    "Direct HTTPS check failed — check your network settings"
                },
                ok = directReachable
            )
        )

        return NetworkRepairReport(
            isElevated = elevated,
            steps = steps,
            internetReachable = directReachable
        )
    }

    private fun checkDirectInternetReachable(): Boolean {
        val urls = listOf(
            "https://cp.cloudflare.com/generate_204",
            "https://www.gstatic.com/generate_204"
        )
        for (target in urls) {
            try {
                val conn = URL(target).openConnection(Proxy.NO_PROXY) as HttpURLConnection
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                conn.requestMethod = "HEAD"
                conn.instanceFollowRedirects = false
                try {
                    if (conn.responseCode == 204) return true
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {}
        }
        return false
    }

}
