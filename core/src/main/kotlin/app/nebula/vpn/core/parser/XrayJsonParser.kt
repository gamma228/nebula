package app.nebula.vpn.core.parser

import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

object XrayJsonParser {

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
            val outboundsToInspect = mutableListOf<Pair<JsonObject, String?>>()

            when (rootElement) {
                is JsonObject -> {
                    val rootRemarks = rootElement.str("remarks")?.takeIf { it.isNotBlank() }
                    val outbounds = rootElement["outbounds"]?.jsonArray
                    if (outbounds != null) {
                        for (item in outbounds) {
                            (item as? JsonObject)?.let { outboundsToInspect.add(it to rootRemarks) }
                        }
                    } else if (rootElement.containsKey("protocol")) {
                        outboundsToInspect.add(rootElement to rootRemarks)
                    }
                }
                is JsonArray -> {
                    for (item in rootElement) {
                        when (item) {
                            is JsonObject -> {
                                val itemRemarks = item.str("remarks")?.takeIf { it.isNotBlank() }
                                val subOutbounds = item["outbounds"]?.jsonArray
                                if (subOutbounds != null) {
                                    for (subItem in subOutbounds) {
                                        (subItem as? JsonObject)?.let { outboundsToInspect.add(it to itemRemarks) }
                                    }
                                } else if (item.containsKey("protocol")) {
                                    outboundsToInspect.add(item to itemRemarks)
                                }
                            }
                            else -> {}
                        }
                    }
                }
                else -> return Result.Error(IllegalArgumentException("Invalid JSON root: expected object or array"))
            }

            if (outboundsToInspect.isEmpty()) {
                return Result.Error(IllegalArgumentException("No Xray outbounds found in JSON"))
            }

            val profiles = mutableListOf<ProxyProfile>()
            val skipped = mutableListOf<Pair<String, String>>()
            var total = 0

            val ignoredProtocols = setOf("freedom", "blackhole", "dns", "loopback")
            val genericTags = setOf("proxy", "out", "outbound", "vless", "vmess", "trojan", "shadowsocks", "socks", "http")

            for ((outbound, parentRemarks) in outboundsToInspect) {
                val protocolStr = outbound.str("protocol")?.lowercase() ?: continue
                val rawTag = outbound.str("tag")?.trim().orEmpty()
                val tag = when {
                    !parentRemarks.isNullOrBlank() && (rawTag.isEmpty() || rawTag.lowercase() in genericTags) -> parentRemarks
                    rawTag.isNotEmpty() -> rawTag
                    !parentRemarks.isNullOrBlank() -> parentRemarks
                    else -> "Xray-${profiles.size + 1}"
                }

                if (protocolStr in ignoredProtocols) {
                    continue
                }

                total++
                val parsedProfiles = parseOutbound(outbound, protocolStr, tag)
                if (parsedProfiles.isNotEmpty()) {
                    profiles.addAll(parsedProfiles)
                } else {
                    skipped.add(tag to "Unsupported or empty Xray outbound for protocol: $protocolStr")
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

    private fun parseOutbound(outbound: JsonObject, protocolStr: String, tag: String): List<ProxyProfile> {
        val settings = outbound["settings"]?.jsonObject ?: return emptyList()
        val streamSettings = outbound["streamSettings"]?.jsonObject

        val protocol = when (protocolStr) {
            "vless" -> ProtocolType.VLESS
            "vmess" -> ProtocolType.VMESS
            "trojan" -> ProtocolType.TROJAN
            "shadowsocks" -> ProtocolType.SHADOWSOCKS
            "socks", "socks5" -> ProtocolType.SOCKS
            "http" -> ProtocolType.HTTP
            "wireguard" -> ProtocolType.WIREGUARD
            else -> return emptyList()
        }

        // Parse Stream Settings (Transport & TLS)
        val network = streamSettings?.str("network")?.lowercase() ?: "tcp"
        val security = streamSettings?.str("security")?.lowercase() ?: "none"

        val tcpHeaderObj = streamSettings?.get("tcpSettings")?.jsonObject?.get("header")?.jsonObject
        val isTcpHttpHeader = network in setOf("tcp", "raw") && tcpHeaderObj?.str("type").equals("http", true)

        val transportType = when (network) {
            "ws", "websocket" -> TransportType.WS
            "grpc" -> TransportType.GRPC
            "httpupgrade", "xhttp", "splithttp" -> TransportType.HTTP_UPGRADE
            "http", "h2" -> TransportType.HTTP
            else -> if (isTcpHttpHeader) TransportType.HTTP else TransportType.TCP
        }

        var path = ""
        var hostHeader = ""
        var serviceName = ""
        var authority = ""

        when (transportType) {
            TransportType.WS -> {
                val wsSettings = streamSettings?.get("wsSettings")?.jsonObject
                path = wsSettings?.str("path") ?: ""
                val headers = wsSettings?.get("headers")?.jsonObject
                hostHeader = wsSettings?.str("host") ?: headers?.str("Host") ?: headers?.str("host") ?: ""
            }
            TransportType.GRPC -> {
                val grpcSettings = streamSettings?.get("grpcSettings")?.jsonObject
                serviceName = grpcSettings?.str("serviceName") ?: ""
                authority = grpcSettings?.str("authority") ?: ""
            }
            TransportType.HTTP_UPGRADE -> {
                val huSettings = streamSettings?.get("httpupgradeSettings")?.jsonObject
                    ?: streamSettings?.get("xhttpSettings")?.jsonObject
                    ?: streamSettings?.get("splithttpSettings")?.jsonObject
                path = huSettings?.str("path") ?: ""
                hostHeader = huSettings?.str("host") ?: ""
            }
            TransportType.HTTP -> {
                val httpSettings = streamSettings?.get("httpSettings")?.jsonObject
                if (httpSettings != null) {
                    path = httpSettings.str("path") ?: ""
                    hostHeader = httpSettings["host"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content }?.joinToString(",")
                        ?: httpSettings.str("host")
                        ?: ""
                } else if (isTcpHttpHeader) {
                    val req = tcpHeaderObj?.get("request")?.jsonObject
                    path = req?.get("path")?.jsonArray?.firstOrNull()?.jsonPrimitive?.content ?: req?.str("path") ?: "/"
                    val reqHeaders = req?.get("headers")?.jsonObject
                    hostHeader = reqHeaders?.get("Host")?.jsonArray?.firstOrNull()?.jsonPrimitive?.content
                        ?: reqHeaders?.str("Host")
                        ?: ""
                }
            }
            TransportType.TCP -> {}
        }

        // TLS & Reality
        val isReality = security == "reality"
        val isTls = security == "tls" || isReality

        var serverName = ""
        var insecure = false
        var alpnList = emptyList<String>()
        var utlsFp = "chrome"
        var realityPubKey = ""
        var realityShortId = ""
        var spiderX = ""

        if (isReality) {
            val realityObj = streamSettings?.get("realitySettings")?.jsonObject
            serverName = realityObj?.str("serverName") ?: ""
            realityPubKey = realityObj?.str("publicKey") ?: ""
            realityShortId = realityObj?.str("shortId") ?: ""
            spiderX = realityObj?.str("spiderX") ?: ""
            utlsFp = realityObj?.str("fingerprint") ?: "chrome"
        } else if (isTls) {
            val tlsObj = streamSettings?.get("tlsSettings")?.jsonObject
            serverName = tlsObj?.str("serverName") ?: ""
            insecure = tlsObj?.bool("allowInsecure") ?: false
            alpnList = tlsObj?.get("alpn")?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
            utlsFp = tlsObj?.str("fingerprint") ?: "chrome"
        }

        val result = mutableListOf<ProxyProfile>()

        if (protocol == ProtocolType.VLESS || protocol == ProtocolType.VMESS) {
            val vnextList = settings["vnext"]?.jsonArray ?: return emptyList()
            for (vnextElem in vnextList) {
                val vnext = vnextElem.jsonObject
                val address = vnext.str("address") ?: continue
                val port = vnext.int("port") ?: 443
                val users = vnext["users"]?.jsonArray ?: continue

                for (userElem in users) {
                    val user = userElem.jsonObject
                    val uuid = user.str("id") ?: continue
                    val rawFlow = user.str("flow") ?: ""
                    val flow = if (rawFlow.equals("xtls-rprx-vision-udp443", true)) "xtls-rprx-vision" else rawFlow
                    val encryption = user.str("encryption") ?: if (protocol == ProtocolType.VMESS) "auto" else "none"

                    val tlsConfig = TlsConfig(
                        enabled = isTls,
                        serverName = serverName.ifBlank { address },
                        insecure = insecure,
                        alpn = alpnList,
                        utlsFingerprint = utlsFp,
                        realityPublicKey = realityPubKey,
                        realityShortId = realityShortId,
                        spiderX = spiderX,
                        flow = flow
                    )

                    val transportConfig = TransportConfig(
                        type = transportType,
                        path = path,
                        host = hostHeader,
                        serviceName = serviceName,
                        authority = authority
                    )

                    result.add(
                        ProxyProfile(
                            id = UUID.randomUUID().toString(),
                            name = tag,
                            protocol = protocol,
                            server = address,
                            port = port,
                            authSecret = uuid,
                            encryption = encryption,
                            tls = tlsConfig,
                            transport = transportConfig
                        )
                    )
                }
            }
        } else if (protocol == ProtocolType.TROJAN) {
            val servers = settings["servers"]?.jsonArray ?: return emptyList()
            for (sElem in servers) {
                val s = sElem.jsonObject
                val address = s.str("address") ?: continue
                val port = s.int("port") ?: 443
                val password = s.str("password") ?: continue

                val tlsConfig = TlsConfig(
                    enabled = true,
                    serverName = serverName.ifBlank { address },
                    insecure = insecure,
                    alpn = alpnList,
                    utlsFingerprint = utlsFp
                )

                val transportConfig = TransportConfig(
                    type = transportType,
                    path = path,
                    host = hostHeader,
                    serviceName = serviceName
                )

                result.add(
                    ProxyProfile(
                        id = UUID.randomUUID().toString(),
                        name = tag,
                        protocol = ProtocolType.TROJAN,
                        server = address,
                        port = port,
                        authSecret = password,
                        tls = tlsConfig,
                        transport = transportConfig
                    )
                )
            }
        } else if (protocol == ProtocolType.SHADOWSOCKS) {
            val servers = settings["servers"]?.jsonArray ?: return emptyList()
            for (sElem in servers) {
                val s = sElem.jsonObject
                val address = s.str("address") ?: continue
                val port = s.int("port") ?: 8388
                val password = s.str("password") ?: continue
                val method = s.str("method") ?: "aes-128-gcm"

                result.add(
                    ProxyProfile(
                        id = UUID.randomUUID().toString(),
                        name = tag,
                        protocol = ProtocolType.SHADOWSOCKS,
                        server = address,
                        port = port,
                        authSecret = password,
                        encryption = method
                    )
                )
            }
        } else if (protocol == ProtocolType.SOCKS || protocol == ProtocolType.HTTP) {
            val servers = settings["servers"]?.jsonArray ?: return emptyList()
            for (sElem in servers) {
                val s = sElem.jsonObject
                val address = s.str("address") ?: continue
                val port = s.int("port") ?: if (protocol == ProtocolType.SOCKS) 1080 else 8080
                val firstUser = s["users"]?.jsonArray?.firstOrNull()?.jsonObject
                val user = firstUser?.str("user").orEmpty()
                val pass = firstUser?.str("pass").orEmpty()
                val auth = if (user.isNotEmpty() || pass.isNotEmpty()) "$user:$pass" else ""
                result.add(
                    ProxyProfile(
                        id = UUID.randomUUID().toString(),
                        name = tag,
                        protocol = protocol,
                        server = address,
                        port = port,
                        authSecret = auth,
                        tls = TlsConfig(enabled = isTls, serverName = serverName.ifBlank { address }, insecure = insecure)
                    )
                )
            }
        } else if (protocol == ProtocolType.WIREGUARD) {
            val secretKey = settings.str("secretKey") ?: return emptyList()
            val localAddresses = settings["address"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content }
                ?.takeIf { it.isNotEmpty() } ?: listOf("10.0.0.2/32")
            val reserved = settings["reserved"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() } ?: emptyList()
            val mtu = settings.int("mtu") ?: 1280
            val peer = settings["peers"]?.jsonArray?.firstOrNull()?.jsonObject ?: return emptyList()
            val endpoint = peer.str("endpoint") ?: return emptyList()
            val epHost = if (endpoint.startsWith("[")) endpoint.substringAfter("[").substringBefore("]") else endpoint.substringBeforeLast(":")
            val epPort = endpoint.substringAfterLast(":").toIntOrNull() ?: 51820
            val peerPub = peer.str("publicKey") ?: ""
            val psk = peer.str("preSharedKey") ?: ""
            result.add(
                ProxyProfile(
                    id = UUID.randomUUID().toString(),
                    name = tag,
                    protocol = ProtocolType.WIREGUARD,
                    server = epHost,
                    port = epPort,
                    authSecret = secretKey,
                    wireGuard = app.nebula.vpn.core.model.WireGuardConfig(
                        localAddresses = localAddresses,
                        peerPublicKey = peerPub,
                        preSharedKey = psk,
                        reserved = reserved,
                        mtu = mtu
                    )
                )
            )
        }

        return result
    }
}
