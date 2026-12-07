package app.nebula.vpn

import android.content.Context
import android.content.pm.PackageManager
import app.nebula.vpn.core.diagnostics.AppTrafficTracker
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppTrafficTrackerTest {

    private lateinit var context: Context
    private lateinit var packageManager: PackageManager
    private lateinit var tracker: AppTrafficTracker

    @Before
    fun setUp() {
        context = mockk(relaxed = true)
        packageManager = mockk(relaxed = true)
        every { context.packageManager } returns packageManager
        tracker = AppTrafficTracker(context)
    }

    @Test
    fun testRecordingLifecycle() {
        assertFalse(tracker.isRecording.value)
        assertEquals(0, tracker.remainingSeconds.value)

        tracker.startCapture(10)
        assertTrue(tracker.isRecording.value)
        assertEquals(10, tracker.remainingSeconds.value)

        tracker.stopCapture()
        assertFalse(tracker.isRecording.value)
        assertEquals(0, tracker.remainingSeconds.value)
    }

    @Test
    fun testEventIgnoredWhenNotRecording() {
        tracker.recordEvent(
            uid = 1000,
            protocol = "UDP",
            destPort = 443,
            destHostOrIp = "www.google.com",
            ruleHit = "default",
            outbound = "proxy",
            result = "connected"
        )
        assertTrue(tracker.summaries.value.isEmpty())
    }

    @Test
    fun testEventRecordingAndCategorization() {
        tracker.startCapture(60)

        // Record Google search UDP 443
        tracker.recordEvent(
            uid = 1000,
            protocol = "UDP",
            destPort = 443,
            destHostOrIp = "www.google.com",
            ruleHit = "direct",
            outbound = "direct",
            result = "connected"
        )

        // Record again to verify packetCount increment
        tracker.recordEvent(
            uid = 1000,
            protocol = "UDP",
            destPort = 443,
            destHostOrIp = "www.google.com",
            ruleHit = "direct",
            outbound = "direct",
            result = "connected"
        )

        tracker.publishSummaries()
        val summaries = tracker.summaries.value
        assertEquals(1, summaries.size)
        val item = summaries[0]
        assertEquals("Search / Google", item.destinationCategory)
        assertEquals(2, item.packetCount)
        assertEquals("UDP", item.protocols.first())
        assertEquals("direct", item.outboundUsed)

        tracker.stopCapture()
    }

    @Test
    fun testBoundedMemoryCapAt100Entries() {
        tracker.startCapture(60)

        for (i in 1..150) {
            tracker.recordEvent(
                uid = 2000 + i,
                protocol = "TCP",
                destPort = 1000 + i,
                destHostOrIp = "domain$i.example.com",
                ruleHit = "rule$i",
                outbound = "proxy",
                result = "connected"
            )
        }

        tracker.publishSummaries()
        val summaries = tracker.summaries.value
        assertTrue("Tracker must bound entries to maximum 100, got: ${summaries.size}", summaries.size <= 100)
        tracker.stopCapture()
    }

    @Test
    fun testSanitizeCategory() {
        assertEquals("DNS (Port 53)", tracker.sanitizeCategory("8.8.8.8", 53))
        assertEquals("DNS-over-TLS (Port 853)", tracker.sanitizeCategory("1.1.1.1", 853))
        assertEquals("Search / Google", tracker.sanitizeCategory("connectivitycheck.gstatic.com", 443))
        assertEquals("Samsung Cloud / Sync", tracker.sanitizeCategory("api.samsung.com", 443))
        assertEquals("Telegram Messenger", tracker.sanitizeCategory("core.telegram.org", 443))
        assertEquals("Private / LAN", tracker.sanitizeCategory("192.168.1.1", 8080))
        assertEquals("Web HTTPS", tracker.sanitizeCategory("example.org", 443))
        assertEquals("Web HTTP", tracker.sanitizeCategory("example.org", 80))
        assertEquals("Port 9050", tracker.sanitizeCategory("unknown.host", 9050))
    }
}
