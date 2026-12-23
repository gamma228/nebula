package app.nebula.vpn.core.parser

import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import app.nebula.vpn.core.model.WireGuardConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

object SingBoxJsonParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class ParseResult(
        val profiles: List<ProxyProfile>,
        val totalCount: Int,
        val skippedCount: Int,
        val skippedReasons: List<Pair<String, String>>
    )

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.content
    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.content?.toIntOrNull()
    private fun JsonObject.bool(key: String): Boolean = this[key]?.jsonPrimitive?.content?.equals("true", true) == true

    fun parse(content: String): Result<ParseResult> {
        return try {
            val rootElement = json.parseToJsonElement(content.trim())
            val outboundsArray = mutableListOf<kotlinx.serialization.json.JsonElement>()
            when (rootElement) {
                is JsonObject -> {
                    rootElement["outbounds"]?.jsonArray?.let { outboundsArray.addAll(it) }
                    rootElement["endpoints"]?.jsonArray?.let { outboundsArray.addAll(it) }
                    if (outboundsArray.isEmpty()) {
                        return Result.Error(IllegalArgumentException("sing-box JSON missing 'outbounds' or 'endpoints' array"))
                    }
                }
                is JsonArray -> outboundsArray.addAll(rootElement)
                else -> return Result.Error(IllegalArgumentException("Invalid JSON root: expected object or array"))
            }

            val profiles = mutableListOf<ProxyProfile>()
            val skipped = mutableListOf<Pair<String, String>>()
            var total = 0

            val ignoredHelperTypes = setOf("selector", "urltest", "direct", "block", "dns")

            for (elem in outboundsArray) {
                val obj = elem as? JsonObject ?: continue
                val type = obj.str("type")?.lowercase() ?: continue
                val tag = obj.str("tag") ?: "Node-${profiles.size + 1}"

                if (type in ignoredHelperTypes) {
                    // Not a proxy outbound (routing helper)
                    continue
                }

                total++
                val profile = parseOutbound(obj, type, tag)
                if (profile != null) {
                    profiles.add(profile)
                } else {
                    skipped.add(tag to "Unsupported outbound configuration or type: $type")
                }
            }

            Result.Success(
                ParseResult(
                    profiles = profiles,
                    totalCount = total,
                    skippedCount = skipped.size,
                    skippedReasons = skipped
                )
            )
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    private fun parseOutbound(obj: JsonObject, type: String, tag: String): ProxyProfile? {
        val server = obj.str("server") ?: ""
        val port = obj.int("server_port") ?: 443

        val protocol = when (type) {
            "vless" -> ProtocolType.VLESS
            "vmess" -> ProtocolType.VMESS
            "trojan" -> ProtocolType.TROJAN
            "shadowsocks" -> ProtocolType.SHADOWSOCKS
            "hysteria2" -> ProtocolType.HYSTERIA2
            "tuic" -> ProtocolType.TUIC
            "wireguard" -> ProtocolType.WIREGUARD
            "socks" -> ProtocolType.SOCKS
            "http" -> ProtocolType.HTTP
            else -> return null
        }

        if (protocol == ProtocolType.WIREGUARD) {
            val wgServer = server.ifBlank {
                obj["peers"]?.jsonArray?.firstOrNull()?.jsonObject?.str("address") ?: ""
            }
            val wgPort = obj.int("server_port")
                ?: obj["peers"]?.jsonArray?.firstOrNull()?.jsonObject?.int("port")
                ?: 51820
            val peerPublicKey = obj.str("peer_public_key")
                ?: obj["peers"]?.jsonArray?.firstOrNull()?.jsonObject?.str("public_key")
                ?: ""
            val psk = obj.str("pre_shared_key")
                ?: obj["peers"]?.jsonArray?.firstOrNull()?.jsonObject?.str("pre_shared_key")
                ?: ""
            val addresses = (obj["local_address"] ?: obj["address"])?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.content }
                ?.takeIf { it.isNotEmpty() }
                ?: listOf("10.0.0.2/32")
            val reserved = obj["reserved"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() }
                ?: emptyList()
            val mtu = obj.int("mtu") ?: 1280
            return ProxyProfile(
                id = UUID.randomUUID().toString(),
                name = tag,
                protocol = ProtocolType.WIREGUARD,
                server = wgServer,
                port = wgPort,
                authSecret = obj.str("private_key") ?: "",
                wireGuard = WireGuardConfig(
                    localAddresses = addresses,
                    peerPublicKey = peerPublicKey,
                    preSharedKey = psk,
                    reserved = reserved,
                    mtu = mtu
                )
            )
        }

        val authSecret = when (protocol) {
            ProtocolType.VLESS, ProtocolType.VMESS -> obj.str("uuid") ?: ""
            ProtocolType.TROJAN, ProtocolType.HYSTERIA2 -> obj.str("password") ?: ""
            ProtocolType.TUIC -> {
                val u = obj.str("uuid").orEmpty()
                val p = obj.str("password").orEmpty()
                if (u.isNotEmpty() && p.isNotEmpty()) "$u:$p" else u.ifEmpty { p }
            }
            ProtocolType.SHADOWSOCKS -> obj.str("password") ?: ""
            ProtocolType.SOCKS, ProtocolType.HTTP -> {
                val u = obj.str("username").orEmpty()
                val p = obj.str("password").orEmpty()
                if (u.isNotEmpty() || p.isNotEmpty()) "$u:$p" else ""
            }
            ProtocolType.WIREGUARD -> obj.str("private_key") ?: ""
        }

        val flow = obj.str("flow") ?: ""
        val packetEncoding = obj.str("packet_encoding") ?: "xudp"

        // TLS Parsing
        val tlsObj = obj["tls"]?.jsonObject
        val tlsEnabled = if (tlsObj != null) {
            tlsObj.str("enabled")?.equals("true", true) ?: true
        } else {
            protocol == ProtocolType.HYSTERIA2 || protocol == ProtocolType.TUIC || protocol == ProtocolType.TROJAN
        }

        val serverName = tlsObj?.str("server_name") ?: ""
        val insecure = tlsObj?.bool("insecure") ?: false
        val alpnList = tlsObj?.get("alpn")?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()

        val utlsObj = tlsObj?.get("utls")?.jsonObject
        val utlsFp = utlsObj?.str("fingerprint") ?: "chrome"

        val realityObj = tlsObj?.get("reality")?.jsonObject
        val realityEnabled = if (realityObj != null) realityObj.str("enabled")?.equals("true", true) ?: true else false
        val realityPubKey = if (realityEnabled) realityObj?.str("public_key") ?: "" else ""
        val realityShortId = if (realityEnabled) realityObj?.str("short_id") ?: "" else ""

        val tlsConfig = TlsConfig(
            enabled = tlsEnabled,
            serverName = serverName,
            insecure = insecure,
            alpn = alpnList,
            utlsFingerprint = utlsFp,
            realityPublicKey = realityPubKey,
            realityShortId = realityShortId,
            flow = flow
        )

        // Transport Parsing
        val transportObj = obj["transport"]?.jsonObject
        val transportTypeStr = transportObj?.str("type")?.lowercase() ?: "tcp"
        val transportType = when (transportTypeStr) {
            "ws", "websocket" -> TransportType.WS
            "grpc" -> TransportType.GRPC
            "httpupgrade", "xhttp", "splithttp" -> TransportType.HTTP_UPGRADE
            "http" -> TransportType.HTTP
            else -> TransportType.TCP
        }

        val path = transportObj?.str("path") ?: ""
        val headersObj = transportObj?.get("headers")?.jsonObject
        val hostHeader = headersObj?.str("Host")
            ?: headersObj?.str("host")
            ?: (transportObj?.get("host") as? JsonArray)?.mapNotNull { it.jsonPrimitive.content }?.joinToString(",")
            ?: transportObj?.str("host")
            ?: ""
        val serviceName = transportObj?.str("service_name") ?: ""
        val serverPorts = obj["server_ports"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
        val congestionControl = obj.str("congestion_control") ?: ""
        val udpRelayMode = obj.str("udp_relay_mode") ?: ""
        val zeroRtt = obj.bool("zero_rtt_handshake")

        val transportConfig = TransportConfig(
            type = transportType,
            path = path,
            host = hostHeader,
            serviceName = serviceName,
            serverPorts = serverPorts,
            congestionControl = congestionControl,
            udpRelayMode = udpRelayMode,
            zeroRttHandshake = zeroRtt
        )

        val obfsObj = obj["obfs"]?.jsonObject
        val obfsType = obfsObj?.str("type") ?: ""
        val obfsPassword = obfsObj?.str("password") ?: ""
        val upMbps = obj.int("up_mbps") ?: 0
        val downMbps = obj.int("down_mbps") ?: 0

        val encryption = when (protocol) {
            ProtocolType.VMESS -> obj.str("security") ?: "auto"
            ProtocolType.SHADOWSOCKS -> obj.str("method") ?: "aes-128-gcm"
            ProtocolType.HYSTERIA2 -> obfsType
            else -> "none"
        }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = tag,
            protocol = protocol,
            server = server,
            port = port,
            authSecret = authSecret,
            encryption = encryption,
            obfsPassword = obfsPassword,
            upMbps = upMbps,
            downMbps = downMbps,
            tls = tlsConfig,
            transport = transportConfig,
            packetEncoding = packetEncoding
        )
    }
}
