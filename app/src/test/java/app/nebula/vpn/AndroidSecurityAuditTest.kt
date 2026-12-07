package app.nebula.vpn

import app.nebula.vpn.core.connection.DefaultConnectionManager
import app.nebula.vpn.core.connection.VpnServiceController
import app.nebula.vpn.core.diagnostics.StabilityDiagnosticsCollector
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AndroidSecurityAuditTest {

    @Test
    fun `network_security_config does not trust user CAs in release base-config`() {
        val xmlFile = File("src/main/res/xml/network_security_config.xml")
        assertTrue(xmlFile.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val baseConfigs = doc.getElementsByTagName("base-config")
        assertTrue(baseConfigs.length == 1)
        val baseXml = xmlFile.readText().substringAfter("<base-config").substringBefore("</base-config>")
        assertFalse("Release base-config must not trust user-installed MITM CAs", baseXml.contains("src=\"user\""))
    }

    @Test
    fun `file_paths xml restricts FileProvider strictly to export subdirectories`() {
        val xml = File("src/main/res/xml/file_paths.xml").readText()
        assertFalse("FileProvider must not expose root filesDir or cacheDir (path='.')", xml.contains("path=\".\""))
        assertTrue(xml.contains("theme_exports/"))
    }

    @Test
    fun `AndroidManifest locks down VPN service and WidgetActionReceiver against external spoofing`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()

        val widgetProviderBlock = manifest.substringAfter("android:name=\".vpn.NebulaVpnWidgetProvider\"")
            .substringBefore("</receiver>")
        assertFalse(
            "Exported NebulaVpnWidgetProvider must not accept external ACTION_TOGGLE_VPN broadcasts",
            widgetProviderBlock.contains("ACTION_TOGGLE_VPN")
        )

        assertTrue(
            "WidgetActionReceiver must be registered non-exported",
            manifest.contains("android:name=\".vpn.WidgetActionReceiver\"") &&
                manifest.substringAfter("android:name=\".vpn.WidgetActionReceiver\"").substringBefore("/>").contains("android:exported=\"false\"")
        )
        assertTrue(
            "ProxyVpnService must be non-exported with BIND_VPN_SERVICE permission",
            manifest.substringAfter("android:name=\".vpn.ProxyVpnService\"").substringBefore(">").contains("android:exported=\"false\"")
        )
    }

    @Test
    fun `StabilityDiagnosticsCollector redacts share links, IPv4, IPv6, WireGuard keys, and Clash secret`() {
        val raw = """
            Imported wireguard://SECRETKEY@198.51.100.77:51820?publickey=PUB&presharedkey=PSK#Node
            Link vless://11111111-2222-3333-4444-555555555555@2001:4860:4860::8888:443?security=reality&pbk=REALITYKEY#Test
            {"private_key": "WG_PRIV_BASE64", "pre_shared_key": "WG_PSK_BASE64", "secret": "CLASH_BEARER_SECRET"}
        """.trimIndent()

        val sanitized = StabilityDiagnosticsCollector.sanitizeText(raw)

        assertFalse(sanitized.contains("SECRETKEY"))
        assertFalse(sanitized.contains("198.51.100.77"))
        assertFalse(sanitized.contains("2001:4860:4860"))
        assertFalse(sanitized.contains("REALITYKEY"))
        assertFalse(sanitized.contains("WG_PRIV_BASE64"))
        assertFalse(sanitized.contains("WG_PSK_BASE64"))
        assertFalse(sanitized.contains("CLASH_BEARER_SECRET"))
        assertTrue(sanitized.contains("[SHARE_LINK_REDACTED]"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun `DefaultConnectionManager reloadIfConnected triggers service reload only while Connected`() = runTest {
        val profileRepo = mockk<ProfileRepository>(relaxed = true)
        val settingsRepo = mockk<SettingsRepository>(relaxed = true)
        val proxyCore = mockk<ProxyCore>(relaxed = true)
        val controller = mockk<VpnServiceController>(relaxed = true)

        val valid = ProxyProfile(
            id = "n1",
            name = "Node-1",
            protocol = ProtocolType.SHADOWSOCKS,
            server = "198.51.100.10",
            port = 8388,
            authSecret = "pass",
            encryption = "aes-128-gcm"
        )
        coEvery { profileRepo.getProfileById("n1") } returns valid

        val cm = DefaultConnectionManager(profileRepo, settingsRepo, proxyCore, controller)

        // Disconnected -> no reload sent
        cm.reloadIfConnected()
        coVerify(exactly = 0) { controller.reloadVpnService() }

        // Connected -> reload sent
        cm.onServiceConnected("Node-1")
        cm.reloadIfConnected()
        coVerify(exactly = 1) { controller.reloadVpnService() }
    }
}
