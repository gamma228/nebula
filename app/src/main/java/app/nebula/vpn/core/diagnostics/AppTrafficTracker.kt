package app.nebula.vpn.core.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class AppTrafficSummary(
    val packageName: String,
    val appLabel: String,
    val uid: Int,
    val protocols: Set<String>,
    val destinationCategory: String,
    val outboundUsed: String,
    val ruleHit: String,
    val result: String,
    val packetCount: Int,
    val lastSeenMs: Long
)

@Singleton
class AppTrafficTracker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    private val eventMap = ConcurrentHashMap<String, AppTrafficSummary>()
    private val _summaries = MutableStateFlow<List<AppTrafficSummary>>(emptyList())
    val summaries: StateFlow<List<AppTrafficSummary>> = _summaries.asStateFlow()

    private val pm: PackageManager = context.packageManager
    private val labelCache = ConcurrentHashMap<Int, Pair<String, String>>()

    fun startCapture(durationSeconds: Int = 60) {
        eventMap.clear()
        _summaries.value = emptyList()
        _isRecording.value = true
        _remainingSeconds.value = durationSeconds

        timerJob?.cancel()
        timerJob = scope.launch {
            for (sec in durationSeconds downTo 1) {
                if (!isActive || !_isRecording.value) break
                _remainingSeconds.value = sec
                delay(1000L)
                if (!isActive || !_isRecording.value) break
                publishSummaries()
            }
            if (_isRecording.value) {
                stopCapture()
            }
        }
    }

    fun stopCapture() {
        val job = timerJob
        timerJob = null
        job?.cancel()
        _isRecording.value = false
        _remainingSeconds.value = 0
        publishSummaries()
    }

    fun recordEvent(
        uid: Int,
        protocol: String,
        destPort: Int,
        destHostOrIp: String,
        ruleHit: String,
        outbound: String,
        result: String
    ) {
        if (!_isRecording.value) return

        val (pkg, label) = resolveAppInfo(uid)
        val category = sanitizeCategory(destHostOrIp, destPort)
        val protoNormalized = protocol.uppercase()

        val groupKey = "$uid:$pkg:$category:$protoNormalized:$outbound:$ruleHit:$result"

        eventMap.compute(groupKey) { _, existing ->
            if (existing != null) {
                existing.copy(
                    protocols = existing.protocols + protoNormalized,
                    packetCount = (existing.packetCount + 1).coerceAtMost(999999),
                    lastSeenMs = System.currentTimeMillis()
                )
            } else {
                if (eventMap.size >= 100) {
                    // Prevent memory unbounded growth: drop entry if capacity reached
                    return@compute null
                }
                AppTrafficSummary(
                    packageName = pkg,
                    appLabel = label,
                    uid = uid,
                    protocols = setOf(protoNormalized),
                    destinationCategory = category,
                    outboundUsed = outbound,
                    ruleHit = ruleHit,
                    result = result,
                    packetCount = 1,
                    lastSeenMs = System.currentTimeMillis()
                )
            }
        }
    }

    fun publishSummaries() {
        val list = eventMap.values.sortedByDescending { it.packetCount }
        _summaries.value = list
    }

    private fun resolveAppInfo(uid: Int): Pair<String, String> {
        val cached = labelCache[uid]
        if (cached != null) return cached

        val resolved = when (uid) {
            0 -> "kernel" to "Forwarded / Bluetooth PAN"
            1000 -> "android.uid.system" to "Android System"
            1002 -> "android.uid.bluetooth" to "Bluetooth Subsystem"
            else -> {
                val packages = try {
                    pm.getPackagesForUid(uid)
                } catch (_: Exception) {
                    null
                }
                val primaryPkg = packages?.firstOrNull() ?: "uid:$uid"
                val primaryLabel = if (primaryPkg == "com.google.android.gms") {
                    "Google Play Services (Wearable Proxy)"
                } else if (primaryPkg.startsWith("com.samsung.accessory") || primaryPkg.contains("watchmanager")) {
                    "Samsung Galaxy Wearable"
                } else if (packages != null && packages.isNotEmpty()) {
                    try {
                        val appInfo = pm.getApplicationInfo(primaryPkg, 0)
                        pm.getApplicationLabel(appInfo).toString()
                    } catch (_: Exception) {
                        primaryPkg
                    }
                } else {
                    "App UID $uid"
                }
                primaryPkg to primaryLabel
            }
        }

        if (labelCache.size < 200) {
            labelCache[uid] = resolved
        }
        return resolved
    }

    fun sanitizeCategory(destHostOrIp: String, destPort: Int): String {
        val lower = destHostOrIp.lowercase()
        return when {
            destPort == 53 -> "DNS (Port 53)"
            destPort == 853 -> "DNS-over-TLS (Port 853)"
            lower.contains("google") || lower.contains("1e100") || lower.contains("gstatic") -> "Search / Google"
            lower.contains("samsung") || lower.contains("sec") -> "Samsung Cloud / Sync"
            lower.contains("telegram") || lower.contains("t.me") -> "Telegram Messenger"
            destHostOrIp.startsWith("127.") || destHostOrIp.startsWith("10.") ||
                    destHostOrIp.startsWith("192.168.") || destHostOrIp.startsWith("172.") -> "Private / LAN"
            destPort == 443 -> "Web HTTPS"
            destPort == 80 -> "Web HTTP"
            else -> "Port $destPort"
        }
    }
}
