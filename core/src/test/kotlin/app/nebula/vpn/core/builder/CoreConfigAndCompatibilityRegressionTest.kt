package app.nebula.vpn.core.builder

import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import app.nebula.vpn.core.parser.LinkParser
import app.nebula.vpn.core.parser.SingBoxJsonParser
import app.nebula.vpn.core.parser.Sip008ShadowsocksParser
import app.nebula.vpn.core.parser.SubscriptionDecoder
import app.nebula.vpn.core.parser.XrayJsonParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CoreConfigAndCompatibilityRegressionTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun resolveSingBoxBinary(): File {
        val candidates = listOf(
            File("desktop/resources/windows-x64/sing-box.exe"),
            File("../desktop/resources/windows-x64/sing-box.exe"),
            File("desktop/resources/sing-box.exe"),
            File("../desktop/resources/sing-box.exe"),
            File("C:/Users/User/tools/sing-box.exe")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("sing-box.exe not found in expected paths: $candidates")
    }

    private fun assertValidSingBoxConfig(configJson: String, label: String) {
        val bin = resolveSingBoxBinary()
        val tmp = File.createTempFile("nebula-reg-", "-$label.json")
        try {
            tmp.writeText(configJson, Charsets.UTF_8)
            val proc = ProcessBuilder(bin.absolutePath, "check", "-c", tmp.absolutePath)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            assertEquals("sing-box check failed for $label:\n$out", 0, code)
            assertFalse("sing-box check emitted deprecation warning for $label:\n$out", out.contains("deprecated", ignoreCase = true))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `all compatibility option combinations generate valid sing-box config with safe rules and detours`() {
        val profile = ProxyProfile(
            id = "node-compat",
            name = "Compat-VLESS",
            protocol = ProtocolType.VLESS,
            server = "vpn.example.org",
            port = 443,
            authSecret = "00000000-0000-0000-0000-000000000001",
            tls = TlsConfig(enabled = true, serverName = "vpn.example.org", alpn = listOf("h2")),
            transport = TransportConfig(type = TransportType.WS, path = "/ws", host = "vpn.example.org")
        )
        val rules = listOf(
            RoutingRule(id = "r1", type = RuleType.DOMAIN_SUFFIX, value = ".ru", action = RuleAction.DIRECT, priority = 1),
            RoutingRule(id = "r2", type = RuleType.DOMAIN_SUFFIX, value = "direct.example.com", action = RuleAction.DIRECT, priority = 2),
            RoutingRule(id = "r3", type = RuleType.DOMAIN, value = "exact.example.com", action = RuleAction.DIRECT, priority = 3),
            RoutingRule(id = "r4", type = RuleType.IP_CIDR, value = "198.51.100.0/24", action = RuleAction.DIRECT, priority = 4),
            RoutingRule(id = "r5", type = RuleType.DOMAIN_SUFFIX, value = "ads.example.com", action = RuleAction.BLOCK, priority = 5)
        )

        val routingModes = listOf(AppRoutingMode.GLOBAL, AppRoutingMode.FORWARD_APPS, AppRoutingMode.BYPASS_APPS)
        val ipv6Modes = listOf("OFF", "ON", "FOLLOW_NETWORK")
        var comboIndex = 0

        for (mode in routingModes) {
            for (blockQuic in listOf(false, true)) {
                for (exemptWearable in listOf(false, true)) {
                    for (ipv6Mode in ipv6Modes) {
                        for (fakeDns in listOf(false, true)) {
                            comboIndex++
                            val cfgJson = SingBoxConfigBuilder.build(
                                SingBoxConfigBuilder.BuildConfig(
                                    activeProfile = profile,
                                    customRules = rules,
                                    routingMode = mode,
                                    targetPackages = setOf("org.telegram.messenger"),
                                    fakeDnsEnabled = fakeDns,
                                    ipv6Enabled = (ipv6Mode == "ON"),
                                    ipv6Mode = ipv6Mode,
                                    blockQuic = blockQuic,
                                    exemptWearableQuic = exemptWearable,
                                    lanSharingEnabled = (comboIndex % 2 == 0),
                                    lanSharingPort = 2081,
                                    lanSharingPassword = "lan"
                                )
                            )

                            val root = json.parseToJsonElement(cfgJson).jsonObject
                            val route = root["route"]!!.jsonObject
                            assertEquals("proxy", route["final"]!!.jsonPrimitive.content)

                            val routeRules = route["rules"]!!.jsonArray
                            val hijackIdx = routeRules.indexOfFirst {
                                it.jsonObject["action"]?.jsonPrimitive?.content == "hijack-dns"
                            }
                            assertTrue("DNS hijack must exist in route.rules", hijackIdx >= 0)

                            if (blockQuic) {
                                val firstRejectIdx = routeRules.indexOfFirst {
                                    it.jsonObject["action"]?.jsonPrimitive?.content == "reject"
                                }
                                assertTrue("DNS hijack must precede QUIC reject rules", hijackIdx < firstRejectIdx)

                                if (exemptWearable) {
                                    val logicalRejects = routeRules.filter {
                                        it.jsonObject["type"]?.jsonPrimitive?.content == "logical" &&
                                            it.jsonObject["mode"]?.jsonPrimitive?.content == "and" &&
                                            it.jsonObject["action"]?.jsonPrimitive?.content == "reject"
                                    }
                                    assertEquals(2, logicalRejects.size)
                                    // Must NOT route com.google.android.gms straight to proxy before DNS/direct rules!
                                    val earlyGmsProxyRule = routeRules.take(firstRejectIdx).any {
                                        val pkgArr = it.jsonObject["package_name"] as? JsonArray
                                        pkgArr?.any { p -> p.jsonPrimitive.content == "com.google.android.gms" } == true &&
                                            it.jsonObject["outbound"]?.jsonPrimitive?.content == "proxy"
                                    }
                                    assertFalse("Wearable package rule must not bypass DNS/custom rules", earlyGmsProxyRule)
                                }
                            }

                            // Verify DNS rules do not put IP_CIDR into domain_suffix and do not duplicate .ru
                            val dns = root["dns"]!!.jsonObject
                            val dnsServers = dns["servers"]!!.jsonArray.map { it.jsonObject }
                            val remoteDoh = dnsServers.first { it["tag"]?.jsonPrimitive?.content == "dns-remote-doh" }
                            assertEquals("proxy", remoteDoh["detour"]?.jsonPrimitive?.content)

                            val dnsRules = dns["rules"]!!.jsonArray.map { it.jsonObject }
                            val allSuffixes = dnsRules.flatMap { r ->
                                (r["domain_suffix"] as? JsonArray)?.map { it.jsonPrimitive.content } ?: emptyList()
                            }
                            assertFalse("IP_CIDR must not enter DNS domain_suffix", "198.51.100.0/24" in allSuffixes)
                            assertEquals("ru suffix must appear exactly once", 1, allSuffixes.count { it == "ru" })

                            // Validate actual syntax against real sing-box binary
                            assertValidSingBoxConfig(cfgJson, "combo-$comboIndex")
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `parsers extract raw shadowsocks password and builder cleans legacy method prefix`() {
        val singBoxJson = """
            {
              "outbounds": [
                {
                  "type": "shadowsocks",
                  "tag": "ss-node",
                  "server": "185.10.20.30",
                  "server_port": 8388,
                  "method": "chacha20-ietf-poly1305",
                  "password": "raw-password-without-prefix"
                }
              ]
            }
        """.trimIndent()
        val sbParsed = SingBoxJsonParser.parse(singBoxJson)
        assertTrue(sbParsed is Result.Success)
        val sbProfile = (sbParsed as Result.Success).data.profiles.single()
        assertEquals("raw-password-without-prefix", sbProfile.authSecret)
        assertEquals("chacha20-ietf-poly1305", sbProfile.encryption)

        val xrayJson = """
            {
              "outbounds": [
                {
                  "protocol": "shadowsocks",
                  "settings": {
                    "servers": [
                      {
                        "address": "185.10.20.31",
                        "port": 8388,
                        "method": "aes-256-gcm",
                        "password": "xray-raw-password"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val xrayParsed = XrayJsonParser.parse(xrayJson)
        assertTrue(xrayParsed is Result.Success)
        val xrayProfile = (xrayParsed as Result.Success).data.profiles.single()
        assertEquals("xray-raw-password", xrayProfile.authSecret)
        assertEquals("aes-256-gcm", xrayProfile.encryption)

        val sip008Json = """
            {
              "version": 1,
              "servers": [
                {
                  "remarks": "SIP008-SS",
                  "server": "185.10.20.32",
                  "server_port": 8388,
                  "method": "aes-128-gcm",
                  "password": "sip008-raw-password"
                }
              ]
            }
        """.trimIndent()
        val sipParsed = Sip008ShadowsocksParser.parse(sip008Json)
        assertTrue(sipParsed is Result.Success)
        val sipProfile = (sipParsed as Result.Success).data.profiles.single()
        assertEquals("sip008-raw-password", sipProfile.authSecret)

        // Legacy stored profile with "$method:$password" prefix in authSecret must be cleaned by builder
        val legacyStored = ProxyProfile(
            id = "legacy-ss",
            name = "Legacy SS",
            protocol = ProtocolType.SHADOWSOCKS,
            server = "185.10.20.33",
            port = 8388,
            authSecret = "aes-128-gcm:legacyPass99",
            encryption = "aes-128-gcm"
        )
        val cfg = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = legacyStored))
        val root = Json.parseToJsonElement(cfg).jsonObject
        val out = root["outbounds"]!!.jsonArray.first { it.jsonObject["tag"]?.jsonPrimitive?.content == "proxy" }.jsonObject
        assertEquals("legacyPass99", out["password"]?.jsonPrimitive?.content)
        assertValidSingBoxConfig(cfg, "legacy-ss-cleaned")
    }

    @Test
    fun `no deprecated block outbound and block rules use modern reject action`() {
        val profile = ProxyProfile(
            id = "modern-block",
            name = "VLESS",
            protocol = ProtocolType.VLESS,
            server = "vpn.example.org",
            port = 443,
            authSecret = "00000000-0000-0000-0000-000000000001",
            tls = TlsConfig(enabled = true, serverName = "vpn.example.org")
        )
        val cfg = SingBoxConfigBuilder.build(
            SingBoxConfigBuilder.BuildConfig(
                activeProfile = profile,
                customRules = listOf(
                    RoutingRule(id = "blk", type = RuleType.DOMAIN_SUFFIX, value = "ads.example.com", action = RuleAction.BLOCK)
                )
            )
        )
        val root = json.parseToJsonElement(cfg).jsonObject
        val outbounds = root["outbounds"]!!.jsonArray.map { it.jsonObject }
        assertFalse("Deprecated block outbound must not be emitted", outbounds.any { it["type"]?.jsonPrimitive?.content == "block" })
        val rules = root["route"]!!.jsonObject["rules"]!!.jsonArray.map { it.jsonObject }
        val adsRule = rules.first { r ->
            (r["domain_suffix"] as? JsonArray)?.any { it.jsonPrimitive.content == "ads.example.com" } == true
        }
        assertEquals("reject", adsRule["action"]?.jsonPrimitive?.content)
        assertFalse("Block rule must not reference deprecated outbound", adsRule.containsKey("outbound"))
        assertValidSingBoxConfig(cfg, "modern-reject-action")
    }

    @Test
    fun `xray vless vision-udp443 and http transports convert cleanly to valid sing-box configs`() {
        val visionUdp443 = "vless://11111111-2222-3333-4444-555555555555@198.51.100.10:443?security=reality&sni=www.microsoft.com&pbk=GDlASyCCKyp6r1oFWNITgVAZFHUzTQfdjbk49JHP9m8&sid=abcd&fp=chrome&flow=xtls-rprx-vision-udp443&type=tcp#VisionUDP443"
        val parsedVision = LinkParser.parse(visionUdp443)
        assertTrue(parsedVision is Result.Success)
        val visionProfile = (parsedVision as Result.Success).data
        assertEquals("xtls-rprx-vision", visionProfile.tls.flow)
        val visionCfg = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = visionProfile))
        assertValidSingBoxConfig(visionCfg, "vless-vision-udp443-normalized")

        val tcpHttpHeader = "vless://11111111-2222-3333-4444-555555555555@198.51.100.11:80?security=none&type=tcp&headerType=http&host=cdn.example.com&path=%2Fdownload#TCP-HTTP"
        val parsedHttp = LinkParser.parse(tcpHttpHeader)
        assertTrue(parsedHttp is Result.Success)
        val httpProfile = (parsedHttp as Result.Success).data
        assertEquals(TransportType.HTTP, httpProfile.transport.type)
        val httpCfg = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = httpProfile))
        assertTrue(httpCfg.contains("\"type\": \"http\""))
        assertValidSingBoxConfig(httpCfg, "vless-tcp-http-header")
    }

    @Test
    fun `shadowsocks sip002 plugin query preserves real port and hy2 tuic advanced params pass sing-box check`() {
        val authB64 = java.util.Base64.getEncoder().encodeToString("chacha20-ietf-poly1305:mysecret".toByteArray())
        val ssLink = "ss://$authB64@198.51.100.20:10443/?plugin=obfs-local%3Bobfs%3Dhttp#SS-Plugin"
        val ssParsed = LinkParser.parse(ssLink)
        assertTrue(ssParsed is Result.Success)
        val ssProfile = (ssParsed as Result.Success).data
        assertEquals(10443, ssProfile.port)
        assertEquals("198.51.100.20", ssProfile.server)
        assertValidSingBoxConfig(SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = ssProfile)), "ss-sip002-plugin")

        val hy2Link = "hy2://pass123@hy2.example.com:443?sni=hy2.example.com&mport=20000-30000,40000-45000&obfs=salamander&obfs-password=salam&pinSHA256=deadbeef#Hy2-Hop"
        val hy2Parsed = LinkParser.parse(hy2Link)
        assertTrue(hy2Parsed is Result.Success)
        val hy2Profile = (hy2Parsed as Result.Success).data
        assertEquals(listOf("20000:30000", "40000:45000"), hy2Profile.transport.serverPorts)
        val hy2Cfg = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = hy2Profile))
        assertTrue(hy2Cfg.contains("\"server_ports\""))
        assertTrue(hy2Cfg.contains("20000:30000"))
        assertValidSingBoxConfig(hy2Cfg, "hy2-mport-hop")

        val tuicLink = "tuic://11111111-2222-3333-4444-555555555555:tuicpass@tuic.example.com:8443?sni=tuic.example.com&alpn=h3&congestion_control=cubic&udp_relay_mode=quic&reduce_rtt=1#TUIC-Advanced"
        val tuicParsed = LinkParser.parse(tuicLink)
        assertTrue(tuicParsed is Result.Success)
        val tuicProfile = (tuicParsed as Result.Success).data
        assertEquals("cubic", tuicProfile.transport.congestionControl)
        assertEquals("quic", tuicProfile.transport.udpRelayMode)
        assertTrue(tuicProfile.transport.zeroRttHandshake)
        val tuicCfg = SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = tuicProfile))
        assertTrue(tuicCfg.contains("\"congestion_control\": \"cubic\""))
        assertTrue(tuicCfg.contains("\"udp_relay_mode\": \"quic\""))
        assertTrue(tuicCfg.contains("\"zero_rtt_handshake\": true"))
        assertValidSingBoxConfig(tuicCfg, "tuic-advanced")
    }

    @Test
    fun `subscription decoder handles xray json arrays with remarks and base64 profile titles`() {
        val xrayArraySub = """
            [
              {
                "remarks": "DE Frankfurt",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": {
                      "vnext": [{
                        "address": "198.51.100.30",
                        "port": 443,
                        "users": [{ "id": "11111111-2222-3333-4444-555555555555", "flow": "xtls-rprx-vision-udp443" }]
                      }]
                    },
                    "streamSettings": {
                      "network": "tcp",
                      "security": "reality",
                      "realitySettings": { "serverName": "www.microsoft.com", "publicKey": "GDlASyCCKyp6r1oFWNITgVAZFHUzTQfdjbk49JHP9m8", "shortId": "1a2b" }
                    }
                  }
                ]
              },
              {
                "remarks": "NL Amsterdam",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "trojan",
                    "settings": {
                      "servers": [{ "address": "198.51.100.31", "port": 443, "password": "secret" }]
                    },
                    "streamSettings": {
                      "network": "http",
                      "security": "tls",
                      "tlsSettings": { "serverName": "nl.example.com" },
                      "httpSettings": { "host": ["nl.example.com"], "path": "/h2" }
                    }
                  }
                ]
              }
            ]
        """.trimIndent()
        val encodedTitle = "base64:" + java.util.Base64.getEncoder().encodeToString("Quattro VPN".toByteArray(Charsets.UTF_8))
        val decoded = SubscriptionDecoder.decode(xrayArraySub, headers = mapOf("profile-title" to encodedTitle))
        assertTrue("Xray JSON array subscription must decode cleanly", decoded is Result.Success)
        val sub = (decoded as Result.Success).data
        assertEquals("Quattro VPN", sub.title)
        assertEquals(2, sub.profiles.size)
        assertEquals("DE Frankfurt", sub.profiles[0].name)
        assertEquals("xtls-rprx-vision", sub.profiles[0].tls.flow)
        assertEquals("NL Amsterdam", sub.profiles[1].name)
        assertEquals(TransportType.HTTP, sub.profiles[1].transport.type)
        assertValidSingBoxConfig(SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = sub.profiles[0])), "xray-array-0")
        assertValidSingBoxConfig(SingBoxConfigBuilder.build(SingBoxConfigBuilder.BuildConfig(activeProfile = sub.profiles[1])), "xray-array-1")
    }
}
