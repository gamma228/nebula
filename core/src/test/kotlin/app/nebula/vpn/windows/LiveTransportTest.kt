package app.nebula.vpn.windows

import app.nebula.vpn.core.builder.SingBoxConfigBuilder
import app.nebula.vpn.core.model.*
import app.nebula.vpn.core.proxy.*
import app.nebula.vpn.core.storage.DesktopStorageRepository
import app.nebula.vpn.core.windows.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.*
import java.nio.file.Files
import java.util.UUID

/** Opt in on Windows only. No system proxy, TUN, DNS settings or firewall changes. */
class LiveTransportTest {
    private val loop = InetAddress.getByName("127.0.0.1")
    private fun port() = ServerSocket(0, 1, loop).use { it.localPort }

    private fun address(proxy: Proxy, v6: Boolean, domain: String = if (v6) "api6.ipify.org" else "api4.ipify.org"): String? {
        val conn = URL("https://$domain/").openConnection(proxy) as HttpURLConnection
        return try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 4000
            conn.readTimeout = 6500
            if (conn.responseCode != 200) return null
            val result = conn.inputStream.use { it.readNBytes(64).decodeToString().trim() }
            result.takeIf { it.matches(Regex("[a-fA-F0-9:.]+")) && it.contains(':') == v6 }
        } catch (e: Exception) {
            if (!v6) println("HTTPS IPv4 failure=${e.javaClass.simpleName}")
            null
        } finally { conn.disconnect() }
    }

    private fun ipv6Literal(proxy: Proxy): Boolean {
        val url = URL("https://[2606:4700:4700::1111]/dns-query?name=example.com&type=A")
        val conn = url.openConnection(proxy) as HttpURLConnection
        return try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 4000
            conn.readTimeout = 6500
            conn.setRequestProperty("Accept", "application/dns-json")
            conn.responseCode == 200 && conn.inputStream.use {
                Json.parseToJsonElement(it.readNBytes(8192).decodeToString()).jsonObject["Status"]?.jsonPrimitive?.int == 0
            }
        } catch (_: Exception) { false } finally { conn.disconnect() }
    }

    private fun query(port: Int, type: Int): Boolean = runCatching {
        DatagramSocket(0, loop).use { s ->
            s.connect(loop, port)
            s.soTimeout = 7000
            // A or AAAA for example.com via a test-only loopback inbound and hijack-dns.
            val req = byteArrayOf(19, 37, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 7) +
                "example".toByteArray() + byteArrayOf(3) + "com".toByteArray() +
                byteArrayOf(0, 0, type.toByte(), 0, 1)
            s.send(DatagramPacket(req, req.size))
            val buf = ByteArray(1500)
            val reply = DatagramPacket(buf, buf.size)
            s.receive(reply)
            if (reply.length <= req.size || buf[0] != req[0] || buf[1] != req[1] ||
                (buf[3].toInt() and 15) != 0 || buf[7].toInt() == 0) return@use false
            val size = if (type == 1) 4 else 16
            // First answer follows the question, usually with a compressed owner name.
            var i = req.size
            while (i < reply.length && buf[i].toInt() in 1..63) i += buf[i] + 1
            i += if (buf[i].toInt() and 0xc0 == 0xc0) 2 else 1
            i + 10 + size <= reply.length && buf[i].toInt() == 0 && buf[i + 1].toInt() == type &&
                buf[i + 2].toInt() == 0 && buf[i + 3].toInt() == 1 &&
                buf[i + 8].toInt() == 0 && buf[i + 9].toInt() == size
        }
    }.getOrDefault(false)

    @Test fun liveThroughLocalProxy() {
        assumeTrue(System.getenv("NEBULA_LIVE_PROXY") == "1" && WindowsNetworkGuard.isWindows())
        val binary = WindowsCoreController.resolveDefaultSingBoxBinary()
        check(SingBoxBinaryVerifier.verifySingBox(binary))
        val temp = Files.createTempDirectory("nebula-test-").toFile()
        val copy = File(temp, "profiles.json")
        try {
            File(System.getenv("APPDATA"), "Nebula/profiles.json").copyTo(copy)
            val profiles = runBlocking { DesktopStorageRepository(temp).getAllProfiles() }
            copy.delete()
            val before = address(Proxy.NO_PROXY, false)
            println("Baseline literal IPv6=${ipv6Literal(Proxy.NO_PROXY)}")
            println("Baseline IPv4=${before != null}")
            var attempts = 0
            var success = false
            for (p in profiles.filter { !it.tls.insecure && it.protocol !in listOf(ProtocolType.HTTP, ProtocolType.SOCKS) &&
                    ProxyProfileValidator.validate(it, allowDemo = false) is ProfileValidationResult.Valid }.take(12)) {
                attempts++
                val only = System.getenv("NEBULA_LIVE_ORDINAL")?.toIntOrNull()
                if (only != null && attempts != only) continue
                val mixed = port()
                val dns = DatagramSocket(0, loop).use { it.localPort }
                val api = port()
                val raw = Json.parseToJsonElement(SingBoxConfigBuilder.build(
                    SingBoxConfigBuilder.BuildConfig(activeProfile = p, isTunEnabled = true, autoDetectInterface = true,
                        killSwitchEnabled = true, localPortMixedInbound = mixed, ipv6Enabled = true, fakeDnsEnabled = false,
                        clashApiPort = api, clashApiSecret = UUID.randomUUID().toString())
                )).jsonObject
                // Evaluate the protected DNS and endpoint configuration without installing WFP or TUN.
                val plan = runCatching { WindowsKillSwitch({ error("unused") }).prepare(raw, p) }.onFailure { println("Endpoint preparation failed (${it.javaClass.simpleName})") }.getOrNull() ?: continue
                println("Prepared attempt=$attempts hostname=${plan.address.hostAddress != plan.server} family=${plan.address.address.size}")
                val original = Json.parseToJsonElement(plan.config).jsonObject
                val testInbound = buildJsonObject {
                    put("type", "direct")
                    put("listen", "127.0.0.1")
                    put("network", "udp")
                    put("listen_port", dns)
                    put("override_address", "1.1.1.1")
                    put("override_port", 53)
                }
                val mixedOnly = original.getValue("inbounds").jsonArray.filter { it.jsonObject["type"]?.jsonPrimitive?.content == "mixed" }
                // TUN's interface auto-binding does not apply to a mixed-only test.
                val routing = JsonObject(original.getValue("route").jsonObject - "auto_detect_interface")
                val config = JsonObject(original + ("inbounds" to JsonArray(mixedOnly + testInbound)) + ("route" to routing))
                val initial = SystemProxyBackup(0, "", "")
                val simulatedWinInet = object : ProxySettingsStore {
                    var value = initial
                    override fun read() = value
                    override fun write(settings: SystemProxyBackup) { value = settings }
                }
                val engine = WindowsCoreController(binary, temp, WindowsSystemProxy(temp, simulatedWinInet))
                try {
                    val started = runBlocking { engine.start(p, config.toString()) }
                    if (started.isFailure) {
                        println("Local startup failed (${started.exceptionOrNull()?.javaClass?.simpleName})")
                        continue
                    }
                    val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress(loop, mixed))
                    val via = address(proxy, false)
                    if (via == null) {
                        val patterns = listOf("certificate", "timeout", "refused", "tls", "route", "dns", "reset", "eof", "interface", "unreachable", "closed")
                        val logs = engine.getRecentLogs()
                        println("Transport failed dnsA=${query(dns,1)} " + patterns.filter { key -> logs.any { it.contains(key, ignoreCase = true) } })
                        continue
                    }
                    val a = query(dns, 1)
                    val aaaa = query(dns, 28)
                    val v6 = address(proxy, true)
                    val alternate = address(proxy, true, "ipv6.icanhazip.com")
                    println("Connected attempt=$attempts protocol=${p.protocol} changedIPv4=${before != null && via != before} A=$a AAAA=$aaaa HTTPSv6=${v6 != null} alternateV6=${alternate != null} literalV6=${ipv6Literal(proxy)}")
                    success = true
                    break
                } finally {
                    check(runBlocking { engine.stop() }.isSuccess && !engine.isRunning())
                    check(simulatedWinInet.value.proxyEnable == 0 && simulatedWinInet.value.proxyServer.isEmpty())
                    check(!engine.sessionFile.exists())
                }
            }
            val after = address(Proxy.NO_PROXY, false)
            println("Tried=$attempts directAfter=${after != null} baselineRestored=${before != null && before == after}")
            check(success) { "No working proxy connection" }
        } finally {
            copy.delete()
            temp.delete()
        }
    }
}
