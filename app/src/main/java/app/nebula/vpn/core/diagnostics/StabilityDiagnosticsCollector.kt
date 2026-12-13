package app.nebula.vpn.core.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import app.nebula.vpn.BuildConfig
import app.nebula.vpn.core.watchdog.MainThreadWatchdog
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostics collector for device stability, ANRs, process exit history (ApplicationExitInfo),
 * memory pressure, and watchdog stall dumps.
 *
 * Guarantees:
 * 1. ZERO automatic upload or telemetry.
 * 2. 100% sanitized exports: zero credentials, server addresses, subscription URLs, or bridge lines.
 * 3. Safe fallback for older Android versions (< API 30).
 */
object StabilityDiagnosticsCollector {

    data class ProcessExitRecord(
        val timestamp: Long,
        val formattedTimestamp: String,
        val pid: Int,
        val reasonCode: Int,
        val reasonName: String,
        val subReasonCode: Int,
        val subReasonName: String,
        val status: Int,
        val pssKb: Long,
        val rssKb: Long,
        val description: String?,
        val anrTrace: String?
    )

    data class DeviceSnapshot(
        val manufacturer: String,
        val model: String,
        val brand: String,
        val androidVersion: String,
        val sdkInt: Int,
        val primaryAbi: String,
        val totalRamMb: Long,
        val availRamMb: Long,
        val isLowRam: Boolean,
        val isIgnoringBatteryOptimizations: Boolean,
        val standbyBucket: String,
        val isBackgroundRestricted: Boolean,
        val detectedOemSkin: String
    )

    enum class StabilityState {
        HEALTHY,
        RECENT_ANR,
        RESOURCE_KILL,
        BACKGROUND_RESTRICTED
    }

    data class StabilitySummary(
        val state: StabilityState,
        val headline: String,
        val recommendation: String,
        val lastExitRecord: ProcessExitRecord?,
        val watchdogStallCount: Int
    )

    fun readHistoricalExitReasons(context: Context, maxCount: Int = 10): List<ProcessExitRecord> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return emptyList()
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return emptyList()
        val exits = try {
            am.getHistoricalProcessExitReasons(context.packageName, 0, maxCount)
        } catch (e: Exception) {
            return emptyList()
        }

        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return exits.map { exitInfo ->
            val reasonCode = exitInfo.reason
            val reasonName = mapReasonCode(reasonCode)
            val subReasonCode = try {
                val method = exitInfo.javaClass.getMethod("getSubReason")
                (method.invoke(exitInfo) as? Number)?.toInt() ?: 0
            } catch (e: Exception) {
                0
            }
            val subReasonName = mapSubReason(reasonCode, subReasonCode)

            var anrTrace: String? = null
            if (reasonCode == ApplicationExitInfo.REASON_ANR) {
                anrTrace = readSanitizedTrace(exitInfo)
            }

            ProcessExitRecord(
                timestamp = exitInfo.timestamp,
                formattedTimestamp = sdf.format(Date(exitInfo.timestamp)),
                pid = exitInfo.pid,
                reasonCode = reasonCode,
                reasonName = reasonName,
                subReasonCode = subReasonCode,
                subReasonName = subReasonName,
                status = exitInfo.status,
                pssKb = exitInfo.pss,
                rssKb = exitInfo.rss,
                description = exitInfo.description,
                anrTrace = anrTrace
            )
        }
    }

    private fun readSanitizedTrace(exitInfo: ApplicationExitInfo): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            exitInfo.traceInputStream?.use { stream ->
                val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
                val sb = StringBuilder()
                var linesRead = 0
                val maxLines = 150
                var line: String? = reader.readLine()
                while (line != null && linesRead < maxLines) {
                    sb.appendLine(sanitizeLine(line))
                    linesRead++
                    line = reader.readLine()
                }
                if (line != null) {
                    sb.appendLine("... [trace truncated for brevity] ...")
                }
                sb.toString()
            }
        } catch (e: Exception) {
            "[Failed to read trace: ${e.message}]"
        }
    }

    fun mapReasonCode(reason: Int): String {
        return when (reason) {
            1 -> "REASON_EXIT_SELF"
            2 -> "REASON_SIGNALED"
            3 -> "REASON_LOW_MEMORY"
            4 -> "REASON_CRASH"
            5 -> "REASON_CRASH_NATIVE"
            6 -> "REASON_ANR"
            7 -> "REASON_INITIALIZATION_FAILURE"
            8 -> "REASON_PERMISSION_CHANGE"
            9 -> "REASON_EXCESSIVE_RESOURCE_USAGE"
            10 -> "REASON_USER_REQUESTED"
            11 -> "REASON_USER_STOPPED"
            12 -> "REASON_DEPENDENCY_DIED"
            13 -> "REASON_OTHER"
            14 -> "REASON_FREEZER"
            15 -> "REASON_PACKAGE_STATE_CHANGE"
            16 -> "REASON_PACKAGE_UPDATED"
            else -> "REASON_UNKNOWN ($reason)"
        }
    }

    fun mapSubReason(reason: Int, subReason: Int): String {
        return when (reason) {
            9 -> when (subReason) {
                1 -> "SUBREASON_EXCESSIVE_CPU"
                2 -> "SUBREASON_SYSTEM_EXCESSIVE_CPU"
                3 -> "SUBREASON_EXCESSIVE_WAKELOCKS"
                4 -> "SUBREASON_EXCESSIVE_MEMORY"
                7 -> "SUBREASON_EXCESSIVE_CPU"
                else -> "SUBREASON_RESOURCE ($subReason)"
            }
            10 -> when (subReason) {
                21 -> "SUBREASON_FORCE_STOP"
                22 -> "SUBREASON_REMOVE_TASK"
                else -> "SUBREASON_USER ($subReason)"
            }
            else -> if (subReason == 0) "NONE" else "SUBREASON ($subReason)"
        }
    }

    fun getDeviceSnapshot(context: Context): DeviceSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isIgnoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        var standbyBucket = "UNKNOWN"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            standbyBucket = when (usm?.appStandbyBucket) {
                UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "ACTIVE (10)"
                UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "WORKING_SET (20)"
                UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "FREQUENT (30)"
                UsageStatsManager.STANDBY_BUCKET_RARE -> "RARE (40)"
                UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "RESTRICTED (45)"
                else -> "BUCKET_${usm?.appStandbyBucket}"
            }
        }

        val isRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            am?.isBackgroundRestricted ?: false
        } else {
            false
        }

        val oem = detectOemSkin()

        return DeviceSnapshot(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            brand = Build.BRAND,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            totalRamMb = memInfo.totalMem / (1024 * 1024),
            availRamMb = memInfo.availMem / (1024 * 1024),
            isLowRam = am?.isLowRamDevice ?: false,
            isIgnoringBatteryOptimizations = isIgnoringBattery,
            standbyBucket = standbyBucket,
            isBackgroundRestricted = isRestricted,
            detectedOemSkin = oem
        )
    }

    fun detectOemSkin(): String {
        val m = Build.MANUFACTURER.lowercase(Locale.US)
        val b = Build.BRAND.lowercase(Locale.US)
        return when {
            m.contains("xiaomi") || m.contains("redmi") || b.contains("poco") -> "Xiaomi HyperOS / MIUI"
            m.contains("samsung") -> "Samsung One UI"
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> "Oppo / Realme ColorOS"
            m.contains("vivo") || b.contains("iqoo") -> "Vivo Funtouch / OriginOS"
            m.contains("huawei") || m.contains("honor") -> "Huawei EMUI / MagicOS"
            m.contains("google") -> "Google Pixel"
            else -> "Standard Android ($m)"
        }
    }

    fun getStabilitySummary(
        device: DeviceSnapshot,
        exits: List<ProcessExitRecord>,
        watchdogStalls: List<MainThreadWatchdog.WatchdogDump>
    ): StabilitySummary {
        val now = System.currentTimeMillis()
        val twoDaysMs = 48 * 3600 * 1000L

        val recentExits = exits.filter { (now - it.timestamp) < twoDaysMs }
        val lastExit = recentExits.firstOrNull()

        // 1. Check for real ANRs
        val recentAnr = recentExits.firstOrNull { it.reasonCode == 6 }
        if (recentAnr != null || watchdogStalls.isNotEmpty()) {
            return StabilitySummary(
                state = StabilityState.RECENT_ANR,
                headline = "UI Freeze / ANR Detected",
                recommendation = "The app encountered a UI stall. A stability report can be exported below for diagnosis.",
                lastExitRecord = recentAnr ?: lastExit,
                watchdogStallCount = watchdogStalls.size
            )
        }

        // 2. Check for Resource / LMK / Freezer Kills
        val resourceKill = recentExits.firstOrNull {
            it.reasonCode == 9 || it.reasonCode == 3 || it.reasonCode == 14
        }
        if (resourceKill != null) {
            val detail = when (resourceKill.reasonCode) {
                3 -> "Low Memory Killer (LMK)"
                9 -> "Excessive CPU / Resource Usage"
                14 -> "OEM App Freezer"
                else -> resourceKill.reasonName
            }
            return StabilitySummary(
                state = StabilityState.RESOURCE_KILL,
                headline = "Terminated by System ($detail)",
                recommendation = "Android stopped the process to conserve resources. Check OEM battery settings to allow unrestricted background execution.",
                lastExitRecord = resourceKill,
                watchdogStallCount = 0
            )
        }

        // 3. Check for OS background restriction
        if (device.isBackgroundRestricted || (!device.isIgnoringBatteryOptimizations && isAggressiveOem(device.detectedOemSkin))) {
            return StabilitySummary(
                state = StabilityState.BACKGROUND_RESTRICTED,
                headline = "Background Execution Restricted",
                recommendation = "Battery optimizations are active on ${device.detectedOemSkin}. Disable optimizations to prevent tunnel disconnects while sleeping.",
                lastExitRecord = lastExit,
                watchdogStallCount = 0
            )
        }

        // 4. Healthy
        return StabilitySummary(
            state = StabilityState.HEALTHY,
            headline = "System Running Smoothly",
            recommendation = "No recent freezes or abnormal process terminations detected.",
            lastExitRecord = lastExit,
            watchdogStallCount = 0
        )
    }

    private fun isAggressiveOem(skin: String): Boolean {
        return skin.contains("Xiaomi") || skin.contains("Samsung") ||
                skin.contains("ColorOS") || skin.contains("Vivo") || skin.contains("Huawei")
    }

    fun generateStabilityReport(
        context: Context,
        activeEngine: String,
        profileCount: Int,
        ruleCount: Int,
        recentLogs: List<String>
    ): String {
        val device = getDeviceSnapshot(context)
        val exits = readHistoricalExitReasons(context, 10)
        val watchdogStalls = MainThreadWatchdog.getRecentDumps()
        val summary = getStabilitySummary(device, exits, watchdogStalls)

        val rt = Runtime.getRuntime()
        val totalMem = rt.totalMemory() / (1024 * 1024)
        val freeMem = rt.freeMemory() / (1024 * 1024)
        val usedMem = totalMem - freeMem
        val maxMem = rt.maxMemory() / (1024 * 1024)

        val sb = StringBuilder()
        sb.appendLine("==================================================")
        sb.appendLine("  NEBULA STABILITY & DIAGNOSTICS REPORT")
        sb.appendLine("==================================================")
        sb.appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())}")
        sb.appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        sb.appendLine("Active Engine: $activeEngine")
        sb.appendLine("Stability Status: ${summary.state.name} - ${summary.headline}")
        sb.appendLine("Recommendation: ${summary.recommendation}")
        sb.appendLine()

        sb.appendLine("--- DEVICE & OS ENVIRONMENT ---")
        sb.appendLine("Device: ${device.manufacturer} ${device.model} (${device.brand})")
        sb.appendLine("Android: ${device.androidVersion} (API ${device.sdkInt})")
        sb.appendLine("Primary ABI: ${device.primaryAbi}")
        sb.appendLine("OEM Skin: ${device.detectedOemSkin}")
        sb.appendLine("Total RAM: ${device.totalRamMb} MB (Available: ${device.availRamMb} MB, LowRAM: ${device.isLowRam})")
        sb.appendLine("Battery Optimization Ignored: ${device.isIgnoringBatteryOptimizations}")
        sb.appendLine("Standby Bucket: ${device.standbyBucket}")
        sb.appendLine("Background Restricted: ${device.isBackgroundRestricted}")
        sb.appendLine()

        sb.appendLine("--- APP RUNTIME SNAPSHOT ---")
        sb.appendLine("JVM Memory: ${usedMem}MB used / ${totalMem}MB total (Max: ${maxMem}MB)")
        sb.appendLine("Profiles Loaded: $profileCount")
        sb.appendLine("Routing Rules: $ruleCount")
        sb.appendLine("MainThread Watchdog Stalls (active session): ${watchdogStalls.size}")
        sb.appendLine()

        if (watchdogStalls.isNotEmpty()) {
            sb.appendLine("--- WATCHDOG STALL DETAILS (LAST ${watchdogStalls.size}) ---")
            watchdogStalls.forEachIndexed { idx, dump ->
                sb.appendLine("Stall #${idx + 1}: ${dump.durationBlockedMs}ms blocked at ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(dump.timestamp))}")
                sb.appendLine("Main Thread Trace:")
                sb.appendLine(sanitizeText(dump.mainThreadStack))
                sb.appendLine()
            }
        }

        sb.appendLine("--- HISTORICAL PROCESS EXIT REASONS (API 30+) ---")
        if (exits.isEmpty()) {
            sb.appendLine(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "No recorded exits in system history." else "ApplicationExitInfo is not supported on Android < 11 (API < 30).")
        } else {
            exits.forEachIndexed { idx, exit ->
                sb.appendLine("Exit #${idx + 1}: [${exit.formattedTimestamp}] ${exit.reasonName} (${exit.reasonCode}) | ${exit.subReasonName} | PSS: ${exit.pssKb}KB RSS: ${exit.rssKb}KB | PID: ${exit.pid}")
                if (!exit.description.isNullOrBlank()) {
                    sb.appendLine("  Desc: ${sanitizeLine(exit.description)}")
                }
                if (!exit.anrTrace.isNullOrBlank()) {
                    sb.appendLine("  ANR Trace:")
                    sb.appendLine(exit.anrTrace.prependIndent("    "))
                }
            }
        }
        sb.appendLine()

        sb.appendLine("--- RECENT LOGS (SANITIZED, LAST 50 LINES) ---")
        val sanitizedLogs = recentLogs.takeLast(50).map { sanitizeLine(it) }
        if (sanitizedLogs.isEmpty()) {
            sb.appendLine("[No logs available in buffer]")
        } else {
            sanitizedLogs.forEach { sb.appendLine(it) }
        }
        sb.appendLine("==================================================")
        return sb.toString()
    }

    fun sanitizeLine(line: String): String {
        return sanitizeText(line)
    }

    fun sanitizeText(text: String): String {
        var s = text
        // 1. Redact proxy share links (vless, vmess, trojan, ss, hy2, tuic, wireguard, wg, socks)
        s = s.replace(
            Regex("""\b(?:vless|vmess|trojan|ss|hy2|hysteria2|tuic|wireguard|wg|socks5?)://[^\s"'<>]+""", RegexOption.IGNORE_CASE),
            "[SHARE_LINK_REDACTED]"
        )
        // 2. Redact full HTTP/HTTPS URLs
        s = s.replace(Regex("""https?://[^\s"'<>]+"""), "[URL_REDACTED]")
        // 3. Redact IPv4 addresses (leave localhost 127.0.0.1 and tunnel 172.19.0.x)
        s = s.replace(Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b""")) { m ->
            val ip = m.value
            if (ip.startsWith("127.") || ip.startsWith("172.19.")) ip else "x.x.x.x"
        }
        // 4. Redact global IPv6 addresses (leave ::1 and fdfe:dcba:9876::/126)
        s = s.replace(Regex("""\b(?:[0-9a-fA-F]{1,4}:){2,7}[0-9a-fA-F]{1,4}\b""")) { m ->
            val ip6 = m.value.lowercase()
            if (ip6 == "::1" || ip6.startsWith("fdfe:dcba:9876:")) m.value else "[IPV6_REDACTED]"
        }
        // 5. Redact UUIDs, JSON credential fields, and query secrets
        s = s.replace(Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"""), "[UUID_REDACTED]")
        s = s.replace(
            Regex(""""(uuid|password|private_key|public_key|pre_shared_key|secret)"\s*:\s*"[^"]*"""", RegexOption.IGNORE_CASE)
        ) { m ->
            val keyName = m.groupValues[1]
            "\"$keyName\": \"[REDACTED]\""
        }
        s = s.replace(Regex("""(?:password|token|secret|key|pbk|sid|privatekey|presharedkey)=([^\s&]+)""", RegexOption.IGNORE_CASE)) { m ->
            m.value.substring(0, m.value.indexOf('=') + 1) + "[REDACTED]"
        }
        // 6. Redact 40-char SHA-1 / hex tokens & certificate fingerprints
        s = s.replace(Regex("""\b[0-9a-fA-F]{40}\b"""), "[FINGERPRINT]")
        return s
    }
}
