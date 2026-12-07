package app.nebula.vpn

import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.parser.SplitTunnelApplier
import app.nebula.vpn.core.proxy.ActiveTunnelRegistry
import app.nebula.vpn.core.proxy.LibboxCore
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.core.proxy.TunProvider
import app.nebula.vpn.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

@OptIn(ExperimentalCoroutinesApi::class)
class OptimizationMilestoneO3Test {

    @Test
    fun `testSplitTunnelApplierBypassesBinderWhenKnownPackagesProvided`() {
        val builder = mockk<VpnService.Builder>(relaxed = true)
        val pm = mockk<PackageManager>()
        // If packageManager.getPackageInfo is called, it will throw an AssertionError to prove it is bypassed
        every { pm.getPackageInfo(any<String>(), any<Int>()) } throws AssertionError("getPackageInfo should not be called when knownInstalledPackages is provided")

        val knownPackages = setOf("org.telegram.messenger", "com.google.android.youtube", "app.nebula.vpn")
        val targetList = listOf("org.telegram.messenger", "com.google.android.youtube", "com.not.installed")

        val result = SplitTunnelApplier.apply(
            builder = builder,
            packageManager = pm,
            ownPackageName = "app.nebula.vpn",
            mode = AppRoutingMode.FORWARD_APPS,
            targetPackages = targetList,
            knownInstalledPackages = knownPackages
        )

        verify(exactly = 1) { builder.addAllowedApplication("org.telegram.messenger") }
        verify(exactly = 1) { builder.addAllowedApplication("com.google.android.youtube") }
        verify(exactly = 0) { builder.addAllowedApplication("com.not.installed") }

        assertEquals(listOf("org.telegram.messenger", "com.google.android.youtube"), result.appliedPackages)
        assertEquals(listOf("com.not.installed"), result.missingPackages)
    }

    @Test
    fun `testActiveTunnelRegistry200StateTransitionsWithoutLeak`() = runTest(UnconfinedTestDispatcher()) {
        val registry = ActiveTunnelRegistry()
        for (i in 1..200) {
            if (i % 2 == 1) {
                registry.setActive(
                    profileId = "node-$i",
                    mixedPort = 2080,
                    clashPort = 19090,
                    clashSecret = "sec-$i",
                    autoSelectMode = AutoSelectMode.URL_TEST
                )
                assertTrue(registry.isVpnActive)
                assertEquals("node-$i", registry.activeProfileId)
                assertEquals(19090, registry.clashApiPort)
                assertEquals("sec-$i", registry.clashApiSecret)
            } else {
                registry.clear()
                assertFalse(registry.isVpnActive)
                assertEquals(null, registry.activeProfileId)
                assertEquals(null, registry.clashApiPort)
                assertEquals(null, registry.clashApiSecret)
            }
        }
    }
}
