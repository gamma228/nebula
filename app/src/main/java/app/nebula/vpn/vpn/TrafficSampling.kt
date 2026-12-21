package app.nebula.vpn.vpn

import app.nebula.vpn.core.model.PowerProfile
import app.nebula.vpn.core.model.TrafficStats
import kotlinx.coroutines.flow.MutableStateFlow

internal object TrafficDemand {
    // Main-thread activity callbacks. Handle multi-window and overlapping instances.
    private var started = 0
    val visible = MutableStateFlow(false)
    fun onStart() { started++; visible.value = true }
    fun onStop() { started = (started - 1).coerceAtLeast(0); visible.value = started != 0 }
}

internal data class TrafficSampling(
    val interactive: Boolean, val visible: Boolean, val showSpeed: Boolean,
    val profile: PowerProfile, val powerSave: Boolean
) {
    fun interval(idleSamples: Int): Long? = when {
        !interactive || (!visible && !showSpeed) -> null
        visible -> maxOf(profile.interactiveIntervalMs, if (powerSave) 2000L else 0L)
        idleSamples >= 3 -> 30_000L
        powerSave || profile == PowerProfile.BATTERY_SAVER -> 15_000L
        profile == PowerProfile.HIGH_PERFORMANCE -> 5000L
        else -> 7500L
    }
}

/** One meter per VPN session. Never turn bytes transferred during sleep into a speed spike. */
internal class SessionMeter(private var last: Long, private var rx: Long, private var tx: Long) {
    private var down = 0L
    private var up = 0L
    fun sample(now: Long, currentRx: Long, currentTx: Long, resumed: Boolean): TrafficStats {
        val elapsed = (now - last).coerceAtLeast(1L)
        val dr = if (rx >= 0 && currentRx >= rx) currentRx - rx else 0L
        val dt = if (tx >= 0 && currentTx >= tx) currentTx - tx else 0L
        rx = currentRx
        tx = currentTx
        last = now
        down += dr
        up += dt
        return TrafficStats(
            downloadSpeedBps = if (resumed) 0 else (dr * 1000.0 / elapsed).toLong(),
            uploadSpeedBps = if (resumed) 0 else (dt * 1000.0 / elapsed).toLong(),
            totalDownloadBytes = down, totalUploadBytes = up
        )
    }
}
