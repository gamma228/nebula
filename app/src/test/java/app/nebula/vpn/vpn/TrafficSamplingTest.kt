package app.nebula.vpn.vpn

import app.nebula.vpn.core.model.PowerProfile
import org.junit.Assert.*
import org.junit.Test

class TrafficSamplingTest {
    @Test fun hiddenAndScreenOffDoNotWakeForInvisibleStats() {
        for (profile in PowerProfile.entries) {
            val policy = TrafficSampling(true, true, true, profile, false)
            assertNull(policy.copy(interactive = false).interval(0))
            assertNull(policy.copy(visible = false, showSpeed = false).interval(0))
            assertEquals(profile.interactiveIntervalMs, policy.interval(0))
            assertTrue(policy.copy(visible = false).interval(0)!! >= 5000L)
            assertEquals(30_000L, policy.copy(visible = false).interval(3))
            assertEquals(15_000L, policy.copy(visible = false, powerSave = true).interval(0))
        }
    }

    @Test fun wakePreservesTotalsWithoutShowingSleepTrafficAsASpike() {
        val meter = SessionMeter(10L, 200, 300)
        val active = meter.sample(1010L, 400, 450, false)
        assertEquals(200L, active.downloadSpeedBps)
        val wake = meter.sample(61010L, 20400, 10450, true)
        assertEquals(20200L, wake.totalDownloadBytes)
        assertEquals(10150L, wake.totalUploadBytes)
        assertEquals(0L, wake.downloadSpeedBps)
        assertEquals(0L, wake.uploadSpeedBps)
        assertEquals(100L, meter.sample(62010L, 20500, 10450, false).downloadSpeedBps)
    }

    @Test fun counterResetOrUnsupportedTrafficStatsDoesNotLosePriorBytes() {
        val meter = SessionMeter(0, 100, -1)
        meter.sample(1000, 230, -1, false)
        val reset = meter.sample(2000, 20, 200000, false)
        assertEquals(130L, reset.totalDownloadBytes)
        assertEquals(0L, reset.totalUploadBytes)
        assertEquals(135L, meter.sample(3000, 25, 200010, false).totalDownloadBytes)
    }
}
