package app.nebula.vpn.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProtocolType {
    VLESS,
    VMESS,
    TROJAN,
    SHADOWSOCKS,
    HYSTERIA2,
    TUIC,
    WIREGUARD,
    SOCKS,
    HTTP
}

@Serializable
enum class TransportType {
    TCP,
    WS,
    GRPC,
    HTTP_UPGRADE,
    HTTP
}

@Serializable
data class TlsConfig(
    val enabled: Boolean = false,
    val serverName: String = "",
    val insecure: Boolean = false,
    val alpn: List<String> = emptyList(),
    val utlsFingerprint: String = "chrome",
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val spiderX: String = "",
    val flow: String = ""
)

@Serializable
data class TransportConfig(
    val type: TransportType = TransportType.TCP,
    val path: String = "",
    val host: String = "",
    val serviceName: String = "",
    val mode: String = "gun",
    val authority: String = "",
    val serverPorts: List<String> = emptyList(),
    val congestionControl: String = "",
    val udpRelayMode: String = "",
    val zeroRttHandshake: Boolean = false
)

@Serializable
data class WireGuardConfig(
    val localAddresses: List<String> = emptyList(),
    val peerPublicKey: String = "",
    val preSharedKey: String = "",
    val reserved: List<Int> = emptyList(),
    val mtu: Int = 1280
)

@Serializable
data class ProxyProfile(
    val id: String,
    val name: String,
    val protocol: ProtocolType,
    val server: String,
    val port: Int,
    val authSecret: String, // UUID, password, WG private key, or user:pass for SOCKS/HTTP
    val encryption: String = "none", // SS cipher, VMess security, or Hysteria2 obfs type
    val tls: TlsConfig = TlsConfig(),
    val transport: TransportConfig = TransportConfig(),
    val wireGuard: WireGuardConfig = WireGuardConfig(),
    val obfsPassword: String = "",
    val upMbps: Int = 0,
    val downMbps: Int = 0,
    val packetEncoding: String = "xudp",
    val headerType: String = "",
    val detour: String? = null,
    val subscriptionId: String? = null,
    val isFavorite: Boolean = false,
    val lastPingMs: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isStub: Boolean
        get() = server == "0.0.0.0" ||
            (server == "127.0.0.1" && port == 1) ||
            name.contains("HWID", ignoreCase = true) ||
            name.contains("⚠️") ||
            name.contains("не поддерживается", ignoreCase = true)

    fun toShareLink(): String {
        val encodedName = java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        return when (protocol) {
            ProtocolType.VLESS -> {
                val params = mutableListOf<String>()
                val transportStr = when (transport.type) {
                    TransportType.WS -> "ws"
                    TransportType.GRPC -> "grpc"
                    TransportType.HTTP_UPGRADE -> "httpupgrade"
                    TransportType.HTTP -> "http"
                    TransportType.TCP -> "tcp"
                }
                params.add("type=$transportStr")
                if (tls.enabled) {
                    if (tls.realityPublicKey.isNotEmpty()) {
                        params.add("security=reality")
                        params.add("pbk=${tls.realityPublicKey}")
                        if (tls.realityShortId.isNotEmpty()) params.add("sid=${tls.realityShortId}")
                        if (tls.flow.isNotEmpty()) params.add("flow=${tls.flow}")
                    } else {
                        params.add("security=tls")
                    }
                    if (tls.serverName.isNotEmpty()) params.add("sni=${tls.serverName}")
                    if (tls.utlsFingerprint.isNotEmpty()) params.add("fp=${tls.utlsFingerprint}")
                    if (tls.alpn.isNotEmpty()) params.add("alpn=${tls.alpn.joinToString(",")}")
                } else {
                    params.add("security=none")
                }
                if (transport.type == TransportType.WS || transport.type == TransportType.HTTP_UPGRADE || transport.type == TransportType.HTTP) {
                    if (transport.path.isNotEmpty()) params.add("path=${java.net.URLEncoder.encode(transport.path, "UTF-8")}")
                    if (transport.host.isNotEmpty()) params.add("host=${transport.host}")
                } else if (transport.type == TransportType.GRPC) {
                    if (transport.serviceName.isNotEmpty()) params.add("serviceName=${transport.serviceName}")
                }
                "vless://$authSecret@$server:$port?${params.joinToString("&")}#$encodedName"
            }
            ProtocolType.VMESS -> {
                val json = buildString {
                    append("{\"v\":\"2\",\"ps\":\"$name\",\"add\":\"$server\",\"port\":$port,\"id\":\"$authSecret\",")
                    append("\"aid\":0,\"scy\":\"${encryption.ifEmpty { "auto" }}\",\"net\":\"${transport.type.name.lowercase()}\",")
                    append("\"type\":\"none\",\"host\":\"${transport.host}\",\"path\":\"${transport.path}\",\"tls\":\"${if (tls.enabled) "tls" else "none"}\"}")
                }
                val base64 = java.util.Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
                "vmess://$base64"
            }
            ProtocolType.TROJAN -> {
                val params = mutableListOf<String>()
                if (tls.enabled && tls.serverName.isNotEmpty()) params.add("sni=${tls.serverName}")
                val query = if (params.isNotEmpty()) "?${params.joinToString("&")}" else ""
                "trojan://$authSecret@$server:$port$query#$encodedName"
            }
            ProtocolType.SHADOWSOCKS -> {
                val raw = if (authSecret.contains(":")) authSecret else "${encryption.ifEmpty { "aes-128-gcm" }}:$authSecret"
                val base64 = java.util.Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))
                "ss://$base64@$server:$port#$encodedName"
            }
            ProtocolType.HYSTERIA2 -> {
                val params = mutableListOf<String>()
                if (tls.serverName.isNotEmpty()) params.add("sni=${tls.serverName}")
                if (tls.insecure) params.add("insecure=1")
                if (obfsPassword.isNotEmpty()) {
                    params.add("obfs=salamander")
                    params.add("obfs-password=${java.net.URLEncoder.encode(obfsPassword, "UTF-8")}")
                }
                if (transport.serverPorts.isNotEmpty()) {
                    params.add("mport=${transport.serverPorts.joinToString(",") { it.replace(':', '-') }}")
                }
                val query = if (params.isNotEmpty()) "?${params.joinToString("&")}" else ""
                "hy2://$authSecret@$server:$port$query#$encodedName"
            }
            ProtocolType.TUIC -> {
                val params = mutableListOf<String>()
                if (tls.serverName.isNotEmpty()) params.add("sni=${tls.serverName}")
                params.add("alpn=${tls.alpn.ifEmpty { listOf("h3") }.joinToString(",")}")
                if (transport.congestionControl.isNotEmpty()) params.add("congestion_control=${transport.congestionControl}")
                if (transport.udpRelayMode.isNotEmpty()) params.add("udp_relay_mode=${transport.udpRelayMode}")
                if (transport.zeroRttHandshake) params.add("reduce_rtt=1")
                "tuic://$authSecret@$server:$port?${params.joinToString("&")}#$encodedName"
            }
            ProtocolType.WIREGUARD -> {
                val params = mutableListOf<String>()
                if (wireGuard.peerPublicKey.isNotEmpty()) {
                    params.add("publickey=${java.net.URLEncoder.encode(wireGuard.peerPublicKey, "UTF-8")}")
                }
                if (wireGuard.localAddresses.isNotEmpty()) {
                    params.add("address=${java.net.URLEncoder.encode(wireGuard.localAddresses.joinToString(","), "UTF-8")}")
                }
                if (wireGuard.preSharedKey.isNotEmpty()) {
                    params.add("presharedkey=${java.net.URLEncoder.encode(wireGuard.preSharedKey, "UTF-8")}")
                }
                if (wireGuard.reserved.isNotEmpty()) {
                    params.add("reserved=${wireGuard.reserved.joinToString(",")}")
                }
                if (wireGuard.mtu > 0) params.add("mtu=${wireGuard.mtu}")
                val encodedKey = java.net.URLEncoder.encode(authSecret, "UTF-8")
                "wireguard://$encodedKey@$server:$port?${params.joinToString("&")}#$encodedName"
            }
            ProtocolType.SOCKS -> {
                val userInfo = if (authSecret.isNotBlank()) "$authSecret@" else ""
                "socks5://$userInfo$server:$port#$encodedName"
            }
            ProtocolType.HTTP -> {
                val scheme = if (tls.enabled) "https" else "http"
                val userInfo = if (authSecret.isNotBlank()) "$authSecret@" else ""
                "$scheme://$userInfo$server:$port#$encodedName"
            }
        }
    }
}
