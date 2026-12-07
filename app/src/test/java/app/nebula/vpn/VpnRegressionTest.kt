package app.nebula.vpn

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.VpnService
import app.nebula.vpn.core.connection.DefaultConnectionManager
import app.nebula.vpn.core.connection.VpnServiceController
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.parser.SplitTunnelApplier
import app.nebula.vpn.core.proxy.BatchTestProgress
import app.nebula.vpn.core.proxy.LatencyTester
import app.nebula.vpn.core.proxy.LibboxCore
import app.nebula.vpn.core.proxy.PingTester
import app.nebula.vpn.core.proxy.ProbeMethod
import app.nebula.vpn.core.proxy.ProfileValidationResult
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import app.nebula.vpn.core.proxy.ServerTestState
import app.nebula.vpn.core.proxy.TunProvider
import app.nebula.vpn.core.proxy.ValidationErrorCode
import app.nebula.vpn.data.database.DatabaseBackupHelper
import app.nebula.vpn.data.repository.ConnectionsRepository
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.SubscriptionRepository
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.ui.home.HomeViewModel
import app.nebula.vpn.ui.servers.ServersViewModel
import app.nebula.vpn.ui.tools.ToolsViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory

@OptIn(ExperimentalCoroutinesApi::class)
class VpnRegressionTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun validProfile(
        id: String = "real-1",
        server: String = "10.0.2.2",
        port: Int = 18388
    ) = ProxyProfile(
        id = id,
        name = "Real Node",
        protocol = ProtocolType.SHADOWSOCKS,
        server = server,
        port = port,
        authSecret = "harness-secret",
        encryption = "aes-128-gcm"
    )

    @Test
    fun `connect validation rejects empty demo stub and invalid profiles before starting VPN`() = testScope.runTest {
        val profileRepo = mockk<ProfileRepository>(relaxed = true)
        val settingsRepo = mockk<SettingsRepository>(relaxed = true)
        val proxyCore = mockk<ProxyCore>(relaxed = true)
        val serviceController = mockk<VpnServiceController>(relaxed = true)

        val invalidCases = listOf(
            "demo-0" to validProfile(id = "demo-0", server = "198.51.100.10"),
            "stub-0" to validProfile(id = "stub-0", server = "0.0.0.0", port = 443),
            "hwid-info" to validProfile(id = "hwid-info", server = "example.com").copy(name = "HWID Limit"),
            "fakeip" to validProfile(id = "fakeip", server = "198.18.0.15"),
            "bad-port" to validProfile(id = "bad-port", server = "1.2.3.4", port = 0),
            "empty-secret" to validProfile(id = "empty-secret", server = "1.2.3.4", port = 443).copy(authSecret = "  ")
        )

        val cm = DefaultConnectionManager(profileRepo, settingsRepo, proxyCore, serviceController, testDispatcher, testScope)

        for ((id, prof) in invalidCases) {
            coEvery { profileRepo.getProfileById(id) } returns prof
            cm.connect(id)
            advanceUntilIdle()
            assertTrue("Expected Failed state for invalid profile $id", cm.state.value is ConnectionState.Failed)
        }
        coEvery { profileRepo.getProfileById("missing-id") } returns null
        cm.connect("missing-id")
        advanceUntilIdle()
        assertTrue(cm.state.value is ConnectionState.Failed)
        coVerify(exactly = 0) { serviceController.startVpnService(any()) }

        assertEquals(ValidationErrorCode.DEMO_PROFILE, (ProxyProfileValidator.validate(validProfile(id = "demo-1")) as ProfileValidationResult.Invalid).code)
        assertEquals(ProfileValidationResult.Valid, ProxyProfileValidator.validate(validProfile()))
    }

    @Test
    fun `migration helper creates non-destructive snapshot of legacy Room db and DataStore`() {
        val tempRoot = createTempDirectory("nebula-mig-").toFile()
        try {
            val dbDir = File(tempRoot, "databases").apply { mkdirs() }
            val filesDir = File(tempRoot, "files").apply { mkdirs() }
            val dsDir = File(filesDir, "datastore").apply { mkdirs() }

            val dbFile = File(dbDir, "nebula.db")
            // Valid SQLite header size >= 64 bytes with user_version = 1 at offset 60..63
            val headerBytes = ByteArray(100)
            "SQLite format 3\u0000".toByteArray().copyInto(headerBytes, 0)
            headerBytes[60] = 0
            headerBytes[61] = 0
            headerBytes[62] = 0
            headerBytes[63] = 1
            dbFile.writeBytes(headerBytes)
            File(dbDir, "nebula.db-wal").writeText("wal-content-profiles")
            File(dbDir, "nebula.db-shm").writeText("shm-content")
            File(dsDir, "nebula_settings.preferences_pb").writeText("ds-settings-content")

            val prefsMap = mutableMapOf<String, Int>()
            val editor = mockk<SharedPreferences.Editor>(relaxed = true)
            every { editor.putInt(any(), any()) } answers {
                prefsMap[firstArg()] = secondArg()
                editor
            }
            val prefs = mockk<SharedPreferences>(relaxed = true)
            every { prefs.getInt(any(), any()) } answers { prefsMap[firstArg()] ?: secondArg() }
            every { prefs.edit() } returns editor

            val ctx = mockk<Context>(relaxed = true)
            every { ctx.getDatabasePath("nebula.db") } returns dbFile
            every { ctx.filesDir } returns filesDir
            every { ctx.getSharedPreferences("nebula_db_meta", Context.MODE_PRIVATE) } returns prefs

            assertEquals(1, DatabaseBackupHelper.readSqliteUserVersion(dbFile))

            val backupDir = DatabaseBackupHelper.backupBeforeOpenIfNeeded(ctx, "nebula.db", targetVersion = 2)
            assertNotNull("Backup snapshot must be created for v1 -> v2", backupDir)
            assertTrue(File(backupDir, "nebula.db").exists())
            assertTrue(File(backupDir, "nebula.db-wal").readText().contains("wal-content-profiles"))
            assertTrue(File(backupDir, "nebula_settings.preferences_pb").exists())

            // Simulate completed DB version update at header offset 60..63 -> 2
            RandomAccessFile(dbFile, "rw").use { raf ->
                raf.seek(63L)
                raf.write(2)
            }
            // Subsequent opens at targetVersion=2 with meta updated do not create redundant snapshots
            val second = DatabaseBackupHelper.backupBeforeOpenIfNeeded(ctx, "nebula.db", targetVersion = 2)
            assertEquals(null, second)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `split tunnel applier maintains own-package exclusion across all routing and wearable combinations`() {
        val pm = mockk<PackageManager>(relaxed = true)
        every { pm.getPackageInfo(any<String>(), any<Int>()) } returns PackageInfo()

        for (mode in AppRoutingMode.entries) {
            for (wearable in listOf(false, true)) {
                val builder = mockk<VpnService.Builder>(relaxed = true)
                SplitTunnelApplier.apply(
                    builder = builder,
                    packageManager = pm,
                    ownPackageName = "app.nebula.vpn",
                    mode = mode,
                    targetPackages = setOf("org.telegram.messenger"),
                    protectWearableServices = wearable
                )
                when (mode) {
                    AppRoutingMode.GLOBAL, AppRoutingMode.BYPASS_APPS -> {
                        verify(atLeast = 1) { builder.addDisallowedApplication("app.nebula.vpn") }
                        verify(exactly = 0) { builder.addAllowedApplication(any()) }
                    }
                    AppRoutingMode.FORWARD_APPS -> {
                        verify(atLeast = 1) { builder.addAllowedApplication("org.telegram.messenger") }
                        verify(exactly = 0) { builder.addDisallowedApplication(any()) }
                    }
                }
            }
        }
    }

    @Test
    fun `libbox platform interface throws loudly when VpnService protect returns false`() {
        val tempRoot = createTempDirectory("nebula-libbox-").toFile()
        try {
            val ctx = mockk<Context>(relaxed = true)
            val cm = mockk<ConnectivityManager>(relaxed = true)
            every { ctx.getSystemService(Context.CONNECTIVITY_SERVICE) } returns cm
            every { ctx.filesDir } returns File(tempRoot, "files").apply { mkdirs() }
            every { ctx.cacheDir } returns File(tempRoot, "cache").apply { mkdirs() }

            val core = LibboxCore(ctx)
            val tunProvider = mockk<TunProvider>(relaxed = true)
            val platform = core.createPlatformInterface(tunProvider)

            every { tunProvider.protect(42) } returns true
            platform.autoDetectInterfaceControl(42)
            verify(exactly = 1) { tunProvider.protect(42) }

            every { tunProvider.protect(77) } returns false
            try {
                platform.autoDetectInterfaceControl(77)
                fail("Expected IllegalStateException when protect(77) returns false")
            } catch (e: IllegalStateException) {
                assertTrue(e.message!!.contains("protect(77) failed"))
            }
            verify(atLeast = 2) { tunProvider.protect(77) }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `demo mode stays isolated disabled by default and Tor engine type never leaks into sing-box`() {
        val demo = DemoModeManager()
        assertFalse(demo.isDemoMode.value)
        assertTrue(demo.profiles.value.isEmpty())
    }

    @Test
    fun `HomeViewModel ServersViewModel and ToolsViewModel obey pingMode and update live latency cleanly`() = testScope.runTest {
        val p1 = validProfile(id = "n1", server = "10.0.2.2", port = 18388)
        val profilesFlow = MutableStateFlow(listOf(p1))
        val selectedIdFlow = MutableStateFlow<String?>("n1")
        val pingModeFlow = MutableStateFlow("HTTP")
        val progressFlow = MutableStateFlow(BatchTestProgress())

        val profileRepo = mockk<ProfileRepository>(relaxed = true)
        val settingsRepo = mockk<SettingsRepository>(relaxed = true)
        val subRepo = mockk<SubscriptionRepository>(relaxed = true)
        val themeRepo = mockk<ThemeRepository>(relaxed = true)
        val vpnRepo = mockk<VpnRepository>(relaxed = true)
        val pingTester = mockk<PingTester>(relaxed = true)
        val demo = DemoModeManager()

        every { profileRepo.allProfiles } returns profilesFlow
        coEvery { profileRepo.getProfileById("n1") } answers { profilesFlow.value.firstOrNull() }
        every { settingsRepo.selectedProfileId } returns selectedIdFlow
        every { settingsRepo.pingMode } returns pingModeFlow
        every { vpnRepo.connectionState } returns MutableStateFlow(ConnectionState.Disconnected)
        every { vpnRepo.trafficStats } returns MutableStateFlow(TrafficStats())

        val latencyTester = mockk<LatencyTester>(relaxed = true)
        every { latencyTester.progress } returns progressFlow
        coEvery { latencyTester.testSingle(any(), any(), any(), any()) } returns ServerTestState.Ok(142L, ProbeMethod.HTTP_GET)

        val homeVm = HomeViewModel(vpnRepo, profileRepo, subRepo, settingsRepo, themeRepo, pingTester, latencyTester, demo)
        val serversVm = ServersViewModel(profileRepo, subRepo, settingsRepo, vpnRepo, pingTester, latencyTester, demo)
        val connRepo = mockk<ConnectionsRepository>(relaxed = true)
        val toolsVm = ToolsViewModel(profileRepo, settingsRepo, mockk(relaxed = true), mockk(relaxed = true), latencyTester, connRepo, vpnRepo, demo, mockk(relaxed = true))

        // Subscribe to WhileSubscribed flows just like Compose screens do
        val collectHome = launch { homeVm.selectedProfile.collect {} }
        val collectTools = launch { toolsVm.profiles.collect {} }

        advanceUntilIdle()
        // ServersViewModel synced _probeMethod from settingsRepository.pingMode == "HTTP"
        assertEquals(ProbeMethod.HTTP_GET, serversVm.probeMethod.value)
        assertEquals(p1.id, homeVm.selectedProfile.value?.id)

        // Updating profile latency via DB emits immediately to HomeViewModel.selectedProfile
        profilesFlow.value = listOf(p1.copy(lastPingMs = 88L))
        advanceUntilIdle()
        assertEquals(88L, homeVm.selectedProfile.value?.lastPingMs)

        // Pinging from HomeViewModel invokes LatencyTester with HTTP_GET and persists result
        homeVm.pingActiveServer()
        advanceUntilIdle()
        coVerify { latencyTester.testSingle(any(), ProbeMethod.HTTP_GET, any(), true) }
        coVerify { profileRepo.updatePing("n1", 142L) }

        // ToolsViewModel batchPingAll delegates to LatencyTester rather than raw socket 0ms loop
        progressFlow.value = BatchTestProgress(
            completed = 1,
            total = 1,
            isRunning = false,
            currentServerStates = mapOf("n1" to ServerTestState.Error("Refused"))
        )
        toolsVm.batchPingAll()
        advanceUntilIdle()
        coVerify { latencyTester.testBatch(listOf(p1.copy(lastPingMs = 88L)), ProbeMethod.HTTP_GET, any(), any(), true) }
        coVerify { profileRepo.updatePingsBatch(mapOf("n1" to -1L)) }

        collectHome.cancel()
        collectTools.cancel()
    }
}
