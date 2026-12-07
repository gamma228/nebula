package app.nebula.vpn.core

import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.clash.ClashApiClient
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.WireGuardConfig
import app.nebula.vpn.core.parser.LinkParser
import app.nebula.vpn.core.proxy.ProfileValidationResult
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlin.concurrent.thread

class CoreV2ArchitectureTest {

    private fun validateWithSingBoxIfAvailable(configJson: String) {
        val candidates = listOf(
            File(System.getProperty("user.home"), "tools/sing-box.exe"),
            File("C:/Users/User/tools/sing-box.exe")
        )
        val binary = candidates.firstOrNull { it.exists() && it.isFile } ?: return
        val tempFile = File.createTempFile("nebula_v2_core_test_", ".json")
        try {
            tempFile.writeText(configJson)
            val proc = ProcessBuilder(binary.absolutePath, "check", "-c", tempFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().use { it.readText() }
            val exit = proc.waitFor()
            assertEquals("sing-box check failed:\n$output\n$configJson", 0, exit)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `parses and validates WireGuard, SOCKS5, HTTP, and Hysteria2 obfs share links`() {
        val wgUrl = "wireguard://AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA%3D@198.51.100.20:51820" +
            "?publickey=BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB%3D&address=10.0.0.2/32&mtu=1280#WG-Node"
        val wgRes = LinkParser.parse(wgUrl)
        assertTrue(wgRes is Result.Success)
        val wg = (wgRes as Result.Success).data
        assertEquals(ProtocolType.WIREGUARD, wg.protocol)
        assertEquals("198.51.100.20", wg.server)
        assertEquals(51820, wg.port)
        assertEquals("BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=", wg.wireGuard.peerPublicKey)
        assertEquals(listOf("10.0.0.2/32"), wg.wireGuard.localAddresses)
        assertTrue(ProxyProfileValidator.validate(wg) is ProfileValidationResult.Valid)
        assertTrue(wg.toShareLink().startsWith("wireguard://"))

        val socksRes = LinkParser.parse("socks5://user:pass@198.51.100.21:1080#Socks-Node")
        assertTrue(socksRes is Result.Success)
        val socks = (socksRes as Result.Success).data
        assertEquals(ProtocolType.SOCKS, socks.protocol)
        assertEquals("user:pass", socks.authSecret)
        assertTrue(ProxyProfileValidator.validate(socks) is ProfileValidationResult.Valid)

        val httpRes = LinkParser.parse("http://198.51.100.22:8080#Open-HTTP")
        assertTrue(httpRes is Result.Success)
        val http = (httpRes as Result.Success).data
        assertEquals(ProtocolType.HTTP, http.protocol)
        assertTrue(ProxyProfileValidator.validate(http) is ProfileValidationResult.Valid)

        val hy2Res = LinkParser.parse("hy2://secret@198.51.100.23:443?sni=example.com&obfs=salamander&obfs-password=obfspass&upmbps=100&downmbps=200#Hy2-Obfs")
        assertTrue(hy2Res is Result.Success)
        val hy2 = (hy2Res as Result.Success).data
        assertEquals(ProtocolType.HYSTERIA2, hy2.protocol)
        assertEquals("salamander", hy2.encryption)
        assertEquals("obfspass", hy2.obfsPassword)
        assertEquals(100, hy2.upMbps)
        assertEquals(200, hy2.downMbps)
    }

    @Test
    fun `SingBoxConfigBuilder builds valid v1_14 multi-node URL_TEST config with WireGuard, SOCKS, HTTP, and rule_sets`() {
        val wgProfile = ProxyProfile(
            id = "wg-1",
            name = "WG-1",
            protocol = ProtocolType.WIREGUARD,
            server = "198.51.100.20",
            port = 51820,
            authSecret = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            wireGuard = WireGuardConfig(
                localAddresses = listOf("10.0.0.2/32"),
                peerPublicKey = "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=",
                mtu = 1280
            )
        )
        val socksProfile = ProxyProfile(
            id = "socks-1",
            name = "SOCKS-1",
            protocol = ProtocolType.SOCKS,
            server = "198.51.100.21",
            port = 1080,
            authSecret = "user:pass"
        )
        val httpProfile = ProxyProfile(
            id = "http-1",
            name = "HTTP-1",
            protocol = ProtocolType.HTTP,
            server = "198.51.100.22",
            port = 8080,
            authSecret = ""
        )

        val configJson = SingBoxConfigBuilder.build(
            SingBoxConfigBuilder.BuildConfig(
                activeProfile = wgProfile,
                allProfiles = listOf(wgProfile, socksProfile, httpProfile),
                autoSelectMode = AutoSelectMode.URL_TEST,
                clashApiPort = 19090,
                clashApiSecret = "unit-test-secret",
                localPortMixedInbound = 2080,
                customRules = listOf(
                    RoutingRule(id = "r1", type = RuleType.RULE_SET, value = "geosite-youtube", action = RuleAction.PROXY),
                    RoutingRule(id = "r2", type = RuleType.RULE_SET, value = "geoip-ru", action = RuleAction.DIRECT)
                )
            )
        )

        val root = Json.parseToJsonElement(configJson).jsonObject
        val endpoints = root["endpoints"]?.jsonArray
        assertNotNull("WireGuard should emit top-level endpoints array", endpoints)
        assertEquals(1, endpoints!!.size)
        assertEquals("wireguard", endpoints[0].jsonObject["type"]?.jsonPrimitive?.content)

        val outbounds = root["outbounds"]!!.jsonArray
        val tags = outbounds.map { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertTrue("Expected urltest 'auto' outbound", "auto" in tags)
        assertTrue("Expected selector 'proxy' outbound", "proxy" in tags)

        val ruleSets = root["route"]!!.jsonObject["rule_set"]!!.jsonArray
        val urlsByTag = ruleSets.associate {
            it.jsonObject["tag"]!!.jsonPrimitive.content to it.jsonObject["url"]!!.jsonPrimitive.content
        }
        assertEquals("https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/geosite-youtube.srs", urlsByTag["geosite-youtube"])
        assertEquals("https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/geoip-ru.srs", urlsByTag["geoip-ru"])

        validateWithSingBoxIfAvailable(configJson)
    }

    @Test
    fun `ClashApiClient authenticates with Bearer secret for connections and proxy switching`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        var receivedAuth: String? = null
        var receivedSelectPath: String? = null

        val worker = thread {
            try {
                repeat(2) {
                    val socket = server.accept()
                    socket.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        val requestLine = reader.readLine().orEmpty()
                        var authHeader: String? = null
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Authorization:", ignoreCase = true)) {
                                authHeader = line.substringAfter(":").trim()
                            }
                        }
                        receivedAuth = authHeader
                        val body = if (requestLine.startsWith("GET /connections")) {
                            """{"downloadTotal":1024,"uploadTotal":512,"connections":[{"id":"c1","metadata":{"host":"example.com","destinationPort":"443","network":"tcp"},"upload":100,"download":200,"chains":["proxy"],"rule":"final"}]}"""
                        } else {
                            receivedSelectPath = requestLine
                            "{}"
                        }
                        val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                        s.getOutputStream().write(resp.toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            } finally {
                runCatching { server.close() }
            }
        }

        val snap = ClashApiClient.fetchConnections(port = port, secret = "s3cr3t")
        assertNotNull(snap)
        assertEquals(1024L, snap!!.downloadTotal)
        assertEquals(1, snap.connections.size)
        assertEquals("example.com:443", snap.connections[0].metadata.displayTarget)
        assertEquals("Bearer s3cr3t", receivedAuth)

        val switched = ClashApiClient.selectProxy(groupTag = "proxy", proxyTag = "node-1", port = port, secret = "s3cr3t")
        assertTrue(switched)
        assertTrue(receivedSelectPath?.startsWith("PUT /proxies/proxy") == true)
        worker.join(3000)
    }
}
