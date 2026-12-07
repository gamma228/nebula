package app.nebula.vpn.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build

object DeviceCapabilityDetector {

    /**
     * Checks if the device has <= 3GB of total RAM or is flagged as low RAM by the system.
     */
    fun isLowRamDevice(context: Context): Boolean {
        return try {
            val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (actManager?.isLowRamDevice == true) return true

            val memInfo = ActivityManager.MemoryInfo()
            actManager?.getMemoryInfo(memInfo)
            val totalBytes = memInfo.totalMem
            val threeGbBytes = 3L * 1024L * 1024L * 1024L
            totalBytes in 1 until threeGbBytes
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Returns total RAM in Gigabytes (e.g. 3.8, 7.5, 11.2).
     */
    fun getTotalRamGb(context: Context): Double {
        return try {
            val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            actManager?.getMemoryInfo(memInfo)
            memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        } catch (e: Exception) {
            4.0
        }
    }

    /**
     * Compose RenderEffect blurs require Android 12 (API 31)+.
     */
    fun supportsRenderEffect(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

    /**
     * Automatic recommendation for Lite UI Mode:
     * Enabled if device is low RAM or older than API 31 where hardware blur is expensive.
     */
    fun shouldRecommendLiteUi(context: Context): Boolean {
        return isLowRamDevice(context) || !supportsRenderEffect()
    }
}
