package app.nebula.vpn.desktop

import app.nebula.vpn.core.windows.SingBoxBinaryVerifier
import app.nebula.vpn.core.windows.WindowsCoreController
import app.nebula.vpn.core.windows.WindowsNetworkGuard
import com.sun.jna.NativeLibrary
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class GuardPackagingTest {
    @Test fun loadsVerifiedExportsWithoutChangingHostFilters() {
        assumeTrue(WindowsNetworkGuard.isWindows())
        val binary = WindowsCoreController.resolveDefaultSingBoxBinary()
        val module = File(binary.parentFile, "NebulaGuard.dll")
        val expected = WindowsCoreController::class.java.getResourceAsStream("/nebula-guard.sha256")!!
            .bufferedReader().use { it.readText().trim().uppercase() }
        assertEquals(expected, SingBoxBinaryVerifier.calculateSha256(module))
        NativeLibrary.getInstance(module.absolutePath).use { api ->
            listOf("GuardOpen", "GuardAllow", "GuardSeal", "GuardClose").forEach { api.getFunction(it) }
            // A null output pointer must be rejected before the WFP engine is opened.
            assertEquals(87, api.getFunction("GuardOpen").invokeInt(arrayOf<Any?>(null)))
        }
    }
}
