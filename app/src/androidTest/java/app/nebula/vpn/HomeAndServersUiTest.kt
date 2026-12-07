package app.nebula.vpn

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nebula.vpn.core.connection.DefaultConnectionManager
import app.nebula.vpn.core.connection.DefaultVpnServiceController
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.TrafficStats
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import app.nebula.vpn.core.proxy.DefaultLatencyProbe
import app.nebula.vpn.core.proxy.DefaultLatencyTester
import app.nebula.vpn.core.proxy.NetworkEnvironment
import app.nebula.vpn.core.proxy.PingTester
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.core.proxy.TunProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import app.nebula.vpn.data.database.NebulaDatabase
import app.nebula.vpn.data.datastore.SettingsDataStore
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.SubscriptionRepository
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.ui.home.HomeScreen
import app.nebula.vpn.ui.home.HomeViewModel
import app.nebula.vpn.ui.servers.ServersScreen
import app.nebula.vpn.ui.servers.ServersViewModel
import app.nebula.vpn.ui.theme.NebulaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.UUID
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class HomeAndServersUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: NebulaDatabase
    private lateinit var profileRepo: ProfileRepository
    private lateinit var subRepo: SubscriptionRepository
    private lateinit var themeRepo: ThemeRepository
    private lateinit var vpnRepo: VpnRepository
    private lateinit var demoManager: DemoModeManager
    private lateinit var delayedServer: ServerSocket
    private var delayedPort: Int = 0
    private var closedPort: Int = 0

    companion object {
        @Volatile
        private var cachedSettingsRepo: SettingsRepository? = null

        private fun getSettingsRepo(): SettingsRepository {
            val existing = cachedSettingsRepo
            if (existing != null) return existing
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
            return SettingsRepository(SettingsDataStore(ctx)).also { cachedSettingsRepo = it }
        }
    }

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val settingsRepo = getSettingsRepo()
        db = Room.inMemoryDatabaseBuilder(context, NebulaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        profileRepo = ProfileRepository(db.profileDao())
        subRepo = SubscriptionRepository(db.subscriptionDao(), profileRepo, settingsRepo)
        themeRepo = ThemeRepository(db.themeDao(), settingsRepo)
        val fakeCore = object : ProxyCore {
            override val state: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.Disconnected)
            override val stats: StateFlow<TrafficStats> = MutableStateFlow(TrafficStats())
            override suspend fun start(configJson: String, tunProvider: TunProvider) {}
            override suspend fun stop() {}
            override suspend fun urlTest(groupTag: String) {}
            override suspend fun selectOutbound(groupTag: String, outboundTag: String): Boolean = true
            override suspend fun reloadConfig(configJson: String) {}
            override fun setScreenInteractive(isInteractive: Boolean) {}
        }
        val cm = DefaultConnectionManager(
            profileRepository = profileRepo,
            settingsRepository = settingsRepo,
            proxyCore = fakeCore,
            serviceController = DefaultVpnServiceController(context)
        )
        vpnRepo = VpnRepository(cm)
        demoManager = DemoModeManager()

        delayedServer = ServerSocket(0)
        delayedPort = delayedServer.localPort
        thread(isDaemon = true) {
            while (!delayedServer.isClosed) {
                val client = try { delayedServer.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    client.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        Thread.sleep(160)
                        s.getOutputStream().write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\r\n".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }

        val tmp = ServerSocket(0)
        closedPort = tmp.localPort
        tmp.close()
    }

    @After
    fun tearDown() {
        runCatching { delayedServer.close() }
        runBlocking { getSettingsRepo().setPingMode("TCP") }
        db.close()
    }

    private class RedirectingTestSocket : Socket() {
        private var logicalRemote: SocketAddress? = null
        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            logicalRemote = endpoint
            val port = (endpoint as InetSocketAddress).port
            super.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), timeout)
        }
        override fun getRemoteSocketAddress(): SocketAddress? = logicalRemote ?: super.getRemoteSocketAddress()
    }

    private fun testNetworkEnv(): NetworkEnvironment = object : NetworkEnvironment {
        override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> =
            listOf(InetAddress.getByName("10.0.2.2"))
        override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean): Socket = RedirectingTestSocket()
    }

    @Test
    fun serversScreenDisplaysRealDelayedLatencyAndNoDemoMarkerInNormalMode() {
        val settingsRepo = getSettingsRepo()
        val delayedId = UUID.randomUUID().toString()
        val deadId = UUID.randomUUID().toString()
        val delayedProfile = ProxyProfile(
            id = delayedId,
            name = "UI-Delayed-160ms",
            protocol = ProtocolType.VLESS,
            server = "delayed.example.org",
            port = delayedPort,
            authSecret = "00000000-0000-0000-0000-000000000010",
            transport = TransportConfig(type = TransportType.WS, path = "/ws")
        )
        val deadProfile = ProxyProfile(
            id = deadId,
            name = "UI-Unreachable",
            protocol = ProtocolType.SHADOWSOCKS,
            server = "dead.example.org",
            port = closedPort,
            authSecret = "test-pass",
            encryption = "aes-128-gcm"
        )

        runBlocking {
            settingsRepo.setPingMode("HTTP")
            profileRepo.saveProfiles(listOf(delayedProfile, deadProfile))
            settingsRepo.setSelectedProfileId(delayedId)
        }

        val env = testNetworkEnv()
        val tester = DefaultLatencyTester(
            probe = DefaultLatencyProbe(env),
            dispatcher = Dispatchers.IO,
            parallelism = 4,
            perServerTimeoutMs = 3000L,
            globalTimeoutMs = 8000L
        )
        val serversVm = ServersViewModel(profileRepo, subRepo, settingsRepo, vpnRepo, PingTester(env), tester, demoManager)

        composeRule.setContent {
            NebulaTheme(config = ThemeRepository.DEFAULT_THEME) {
                ServersScreen(viewModel = serversVm, onOpenQrScanner = {})
            }
        }

        composeRule.onNodeWithText("UI-Delayed-160ms").assertExists()
        composeRule.onAllNodesWithText("DEMO").assertCountEquals(0)
        composeRule.onAllNodesWithText("ДЕМО").assertCountEquals(0)

        serversVm.pingAllProfiles()

        var observedDelayedMs = -1L
        composeRule.waitUntil(timeoutMillis = 8000L) {
            val res = serversVm.livePingResults.value[delayedId]
            val deadRes = serversVm.livePingResults.value[deadId]
            if (res != null && res >= 120L && deadRes == -1L) {
                observedDelayedMs = res
                true
            } else {
                false
            }
        }

        assertTrue("Expected real delay >= 120ms, was $observedDelayedMs", observedDelayedMs >= 120L)
        composeRule.onNodeWithText("$observedDelayedMs ms").assertExists()
        composeRule.onNodeWithText("Err").assertExists()
        composeRule.onAllNodesWithText("1 ms").assertCountEquals(0)
        composeRule.onAllNodesWithText("2 ms").assertCountEquals(0)
        composeRule.onAllNodesWithText("3 ms").assertCountEquals(0)
    }

    @Test
    fun homeScreenDisplaysRealDelayedLatencyAndNoDemoMarkerInNormalMode() {
        val settingsRepo = getSettingsRepo()
        val delayedId = UUID.randomUUID().toString()
        val delayedProfile = ProxyProfile(
            id = delayedId,
            name = "Home-Delayed-160ms",
            protocol = ProtocolType.VLESS,
            server = "delayed.example.org",
            port = delayedPort,
            authSecret = "00000000-0000-0000-0000-000000000011",
            transport = TransportConfig(type = TransportType.WS, path = "/ws")
        )

        runBlocking {
            settingsRepo.setPingMode("HTTP")
            profileRepo.saveProfile(delayedProfile)
            settingsRepo.setSelectedProfileId(delayedId)
        }

        val env = testNetworkEnv()
        val tester = DefaultLatencyTester(
            probe = DefaultLatencyProbe(env),
            dispatcher = Dispatchers.IO,
            parallelism = 2,
            perServerTimeoutMs = 3000L,
            globalTimeoutMs = 8000L
        )
        val homeVm = HomeViewModel(vpnRepo, profileRepo, subRepo, settingsRepo, themeRepo, PingTester(env), tester, demoManager)

        composeRule.setContent {
            NebulaTheme(config = ThemeRepository.DEFAULT_THEME) {
                HomeScreen(viewModel = homeVm, onNavigateToServers = {})
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000L) {
            homeVm.selectedProfile.value?.id == delayedId
        }
        composeRule.onNodeWithText("Home-Delayed-160ms").assertExists()
        composeRule.onAllNodesWithText("DEMO").assertCountEquals(0)
        composeRule.onAllNodesWithText("ДЕМО").assertCountEquals(0)

        homeVm.pingActiveServer()

        var observedHomeMs = -1L
        composeRule.waitUntil(timeoutMillis = 8000L) {
            val ms = homeVm.selectedProfile.value?.lastPingMs
            if (ms != null && ms >= 120L) {
                observedHomeMs = ms
                true
            } else {
                false
            }
        }

        assertTrue("Expected real delay >= 120ms on HomeScreen, was $observedHomeMs", observedHomeMs >= 120L)
        composeRule.onNodeWithText("$observedHomeMs ms").assertExists()
        composeRule.onAllNodesWithText("DEMO").assertCountEquals(0)
    }
}
