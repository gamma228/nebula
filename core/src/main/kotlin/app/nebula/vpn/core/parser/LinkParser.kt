package app.nebula.vpn.core.parser

import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import app.nebula.vpn.core.model.WireGuardConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLDecoder
import java.util.Base64
import java.util.UUID

object LinkParser {

    private val json = Json { ignoreUnknownKeys = true }

    var warningLogger: ((String) -> Unit)? = null

    private fun logWarning(msg: String) {
        warningLogger?.invoke(msg) ?: System.err.println("[WARN LinkParser] $msg")
    }

    private data class SimpleUri(
        val userInfo: String,
        val host: String,
        val port: Int,
        val urlPath: String,
        val queryParams: Map<String, String>,
        val fragment: String?
    ) {
        fun getQueryParameter(vararg keys: String): String? {
            for (key in keys) {
                val value = queryParams[key]
                if (!value.isNullOrBlank()) return value
            }
            // Case-insensitive and normalized (hyphen/underscore stripped) lookup fallback
            val normalizedSearchKeys = keys.map { it.replace("-", "").replace("_", "").lowercase() }
            for ((k, v) in queryParams) {
                val normK = k.replace("-", "").replace("_", "").lowercase()
                if (normK in normalizedSearchKeys && v.isNotBlank()) {
                    return v
                }
            }
            return null
        }

        fun hasQueryKey(vararg keys: String): Boolean {
            if (keys.any { queryParams.containsKey(it) }) return true
            val normalizedSearchKeys = keys.map { it.replace("-", "").replace("_", "").lowercase() }
            return queryParams.keys.any { k ->
                k.replace("-", "").replace("_", "").lowercase() in normalizedSearchKeys
            }
        }

        companion object {
            fun parse(raw: String): SimpleUri {
                val fragment = if (raw.contains("#")) raw.substringAfter("#") else null
                val withoutFrag = raw.substringBefore("#")
                val schemeIndex = withoutFrag.indexOf("://")
                val afterScheme = if (schemeIndex >= 0) withoutFrag.substring(schemeIndex + 3) else withoutFrag
                val queryStr = if (afterScheme.contains("?")) afterScheme.substringAfter("?") else ""
                val beforeQuery = afterScheme.substringBefore("?")

                // Extract [userInfo@]host[:port][/urlPath]
                val slashIndex = beforeQuery.indexOf('/')
                var authority = if (slashIndex >= 0) beforeQuery.substring(0, slashIndex) else beforeQuery
                val rawUrlPath = if (slashIndex >= 0) beforeQuery.substring(slashIndex + 1) else ""
                val urlPath = try {
                    URLDecoder.decode(rawUrlPath.trimEnd('/'), "UTF-8")
                } catch (_: Exception) {
                    rawUrlPath.trimEnd('/')
                }

                while (authority.endsWith("/")) {
                    authority = authority.substring(0, authority.length - 1)
                }

                val rawUserInfo = if (authority.contains("@")) authority.substringBeforeLast("@") else ""
                val hostPort = if (authority.contains("@")) authority.substringAfterLast("@") else authority

                val userInfo = try {
                    URLDecoder.decode(rawUserInfo, "UTF-8")
                } catch (_: Exception) {
                    rawUserInfo
                }

                val host: String
                val port: Int
                if (hostPort.startsWith("[")) {
                    host = hostPort.substringAfter("[").substringBefore("]")
                    val afterBracket = hostPort.substringAfter("]")
                    port = if (afterBracket.startsWith(":")) afterBracket.substring(1).toIntOrNull() ?: -1 else -1
                } else if (hostPort.contains(":")) {
                    host = hostPort.substringBefore(":")
                    port = hostPort.substringAfter(":").toIntOrNull() ?: -1
                } else {
                    host = hostPort
                    port = -1
                }

                val queryMap = mutableMapOf<String, String>()
                if (queryStr.isNotEmpty()) {
                    for (param in queryStr.split("&")) {
                        val eq = param.indexOf('=')
                        if (eq >= 0) {
                            val k = URLDecoder.decode(param.substring(0, eq), "UTF-8")
                            val v = URLDecoder.decode(param.substring(eq + 1), "UTF-8")
                            queryMap[k] = v
                        } else if (param.isNotEmpty()) {
                            queryMap[URLDecoder.decode(param, "UTF-8")] = ""
                        }
                    }
                }

                return SimpleUri(userInfo, host, port, urlPath, queryMap, fragment)
            }
        }
    }

    fun parse(rawLink: String): Result<ProxyProfile> = try {
        val trimmed = rawLink.trim()
        when {
            trimmed.startsWith("vless://", ignoreCase = true) -> parseVless(trimmed)
            trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmess(trimmed)
            trimmed.startsWith("trojan://", ignoreCase = true) -> parseTrojan(trimmed)
            trimmed.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(trimmed)
            trimmed.startsWith("hy2://", ignoreCase = true) || trimmed.startsWith("hysteria2://", ignoreCase = true) -> parseHysteria2(trimmed)
            trimmed.startsWith("tuic://", ignoreCase = true) -> parseTuic(trimmed)
            trimmed.startsWith("wireguard://", ignoreCase = true) || trimmed.startsWith("wg://", ignoreCase = true) -> parseWireGuard(trimmed)
            trimmed.startsWith("socks://", ignoreCase = true) || trimmed.startsWith("socks5://", ignoreCase = true) -> parseSocks(trimmed)
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> parseHttpProxy(trimmed)
            else -> Result.Error(IllegalArgumentException("Unsupported link scheme in: $trimmed"))
        }
    } catch (e: Exception) {
        Result.Error(e, "Failed to parse link: ${e.message}")
    }

    private fun checkUnknownParams(uri: SimpleUri, knownKeys: Set<String>, protocol: String) {
        for (key in uri.queryParams.keys) {
            if (key !in knownKeys) {
                logWarning("Unknown parameter '$key=${uri.queryParams[key]}' in $protocol link")
            }
        }
    }

    private fun parseVless(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val userInfo = uri.userInfo
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 443
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid VLESS server endpoint: host='$host', port=$port"))
        }
        val name = decodeFragment(uri.fragment, "VLESS-$host:$port")

        val knownKeys = setOf(
            "security", "tls", "sni", "serverName", "server_name", "server-name", "peer", "host",
            "headerType", "headertype", "header-type", "header_type",
            "pbk", "publicKey", "public_key", "public-key", "pk",
            "sid", "shortId", "short_id", "short-id",
            "spx", "spiderX", "spider_x", "spider-x",
            "fp", "fingerprint", "client-fingerprint", "client_fingerprint", "clientFingerprint",
            "alpn", "insecure", "allowInsecure", "allow_insecure", "allow-insecure", "skip-cert-verify", "skip_cert_verify",
            "pcs", "pinSHA256", "pinnedCertificateChainSha256", "peerCertificateSha256",
            "type", "net", "transport", "path", "serviceName", "service_name", "service-name", "servicename", "service",
            "grpc-service-name", "grpc_service_name", "grpcServiceName",
            "mode", "grpc-mode", "grpc_mode", "authority", "flow", "packetEncoding", "packet_encoding", "packet-encoding",
            "encryption", "extra", "seed"
        )
        checkUnknownParams(uri, knownKeys, "VLESS")

        val securityParam = uri.getQueryParameter("security", "tls") ?: "none"
        val pbk = uri.getQueryParameter("pbk", "publicKey", "public_key", "public-key", "pk") ?: ""
        val sid = uri.getQueryParameter("sid", "shortId", "short_id", "short-id") ?: ""
        val spx = uri.getQueryParameter("spx", "spiderX", "spider_x", "spider-x") ?: ""
        val isReality = securityParam.equals("reality", true) || pbk.isNotEmpty()
        val isTls = isReality || securityParam.equals("tls", true)

        val rawSni = uri.getQueryParameter("sni", "serverName", "server_name", "server-name", "peer")?.ifBlank { null }
            ?: uri.getQueryParameter("host")?.takeIf { !isIpAddress(it) }?.ifBlank { null }
            ?: host
        val sni = sanitizeSni(rawSni, host)

        val fp = uri.getQueryParameter("fp", "fingerprint", "client-fingerprint", "client_fingerprint") ?: "chrome"
        val alpnParam = uri.getQueryParameter("alpn")
        val insecure = isAllowInsecure(uri)

        val typeParam = uri.getQueryParameter("type", "net", "transport") ?: "tcp"
        val headerType = uri.getQueryParameter("headerType", "headertype", "header-type", "header_type") ?: ""
        val transportType = when (typeParam.lowercase()) {
            "ws" -> TransportType.WS
            "grpc" -> TransportType.GRPC
            "httpupgrade", "xhttp", "splithttp" -> TransportType.HTTP_UPGRADE
            "http", "h2" -> TransportType.HTTP
            "tcp", "raw" -> if (headerType.equals("http", true)) TransportType.HTTP else TransportType.TCP
            else -> TransportType.TCP
        }

        val alpnList = when {
            !alpnParam.isNullOrEmpty() -> alpnParam.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            transportType == TransportType.GRPC -> listOf("h2")
            transportType == TransportType.WS || transportType == TransportType.HTTP_UPGRADE -> listOf("http/1.1")
            else -> emptyList()
        }

        val path = uri.getQueryParameter("path") ?: uri.urlPath
        val hostHeader = uri.getQueryParameter("host", "authority") ?: ""

        val rawServiceName = uri.getQueryParameter(
            "serviceName", "service_name", "service-name", "servicename", "service",
            "grpc-service-name", "grpc_service_name", "grpcServiceName"
        ) ?: if (transportType == TransportType.GRPC) (path.ifEmpty { uri.urlPath }) else ""
        val serviceName = rawServiceName.removePrefix("/")

        val mode = uri.getQueryParameter("mode", "grpc-mode", "grpc_mode") ?: "gun"
        val authority = uri.getQueryParameter("authority") ?: hostHeader

        val rawFlow = normalizeVlessFlow(uri.getQueryParameter("flow") ?: "")
        val flow = when {
            rawFlow.isNotEmpty() && transportType == TransportType.TCP -> rawFlow
            isReality && transportType == TransportType.TCP -> "xtls-rprx-vision"
            else -> ""
        }

        val packetEncoding = uri.getQueryParameter("packetEncoding", "packet_encoding", "packet-encoding") ?: "xudp"

        val profile = ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = ProtocolType.VLESS,
            server = host,
            port = port,
            authSecret = userInfo,
            encryption = "none",
            packetEncoding = packetEncoding,
            headerType = headerType,
            tls = TlsConfig(
                enabled = isTls,
                serverName = sni,
                insecure = insecure,
                alpn = alpnList,
                utlsFingerprint = fp,
                realityPublicKey = pbk,
                realityShortId = sid,
                spiderX = spx,
                flow = flow
            ),
            transport = TransportConfig(
                type = transportType,
                path = path,
                host = hostHeader,
                serviceName = serviceName,
                mode = mode,
                authority = authority
            )
        )
        return Result.Success(profile)
    }

    private fun parseVmess(link: String): Result<ProxyProfile> {
        val b64 = link.substring(8).trim()
        val jsonStr = String(decodeBase64Safe(b64), Charsets.UTF_8)
        val jsonObj = json.parseToJsonElement(jsonStr).jsonObject

        val host = jsonObj["add"]?.jsonPrimitive?.content ?: ""
        val port = jsonObj["port"]?.jsonPrimitive?.content?.toIntOrNull() ?: 443
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid VMess server endpoint: host='$host', port=$port"))
        }

        val uuid = jsonObj["id"]?.jsonPrimitive?.content ?: ""
        val name = jsonObj["ps"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "VMess-$host:$port"
        val net = jsonObj["net"]?.jsonPrimitive?.content ?: "tcp"
        val path = jsonObj["path"]?.jsonPrimitive?.content ?: ""
        val hostHeader = jsonObj["host"]?.jsonPrimitive?.content ?: ""
        val tlsStr = jsonObj["tls"]?.jsonPrimitive?.content ?: ""
        val isTls = tlsStr.equals("tls", true) || tlsStr == "1" || tlsStr.equals("true", true)
        val rawSni = jsonObj["sni"]?.jsonPrimitive?.content?.ifBlank { null }
            ?: hostHeader.ifBlank { null }
            ?: host
        val sni = sanitizeSni(rawSni, host)
        val alpnStr = jsonObj["alpn"]?.jsonPrimitive?.content ?: ""

        val headerType = jsonObj["type"]?.jsonPrimitive?.content ?: ""
        val transportType = when (net.lowercase()) {
            "ws" -> TransportType.WS
            "grpc" -> TransportType.GRPC
            "httpupgrade", "xhttp", "splithttp" -> TransportType.HTTP_UPGRADE
            "http", "h2" -> TransportType.HTTP
            "tcp" -> if (headerType.equals("http", true)) TransportType.HTTP else TransportType.TCP
            else -> TransportType.TCP
        }

        val alpnList = when {
            alpnStr.isNotEmpty() -> alpnStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            transportType == TransportType.GRPC -> listOf("h2")
            transportType == TransportType.WS -> listOf("http/1.1")
            else -> emptyList()
        }

        val serviceName = if (transportType == TransportType.GRPC) {
            path.removePrefix("/")
        } else {
            ""
        }

        val allowInsecure = jsonObj["allowInsecure"]?.jsonPrimitive?.content == "1" ||
                jsonObj["insecure"]?.jsonPrimitive?.content == "1" ||
                jsonObj["allowInsecure"]?.jsonPrimitive?.content.equals("true", true) ||
                jsonObj["skip-cert-verify"]?.jsonPrimitive?.content == "1" ||
                jsonObj["skip-cert-verify"]?.jsonPrimitive?.content.equals("true", true) ||
                jsonObj["verify_cert"]?.jsonPrimitive?.content.equals("false", true)

        val encryption = jsonObj["scy"]?.jsonPrimitive?.content?.ifBlank { null }
            ?: jsonObj["security"]?.jsonPrimitive?.content?.ifBlank { null }
            ?: "auto"

        val utlsFp = jsonObj["fp"]?.jsonPrimitive?.content?.ifBlank { null } ?: "chrome"

        val profile = ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = ProtocolType.VMESS,
            server = host,
            port = port,
            authSecret = uuid,
            encryption = encryption,
            headerType = headerType,
            tls = TlsConfig(
                enabled = isTls,
                serverName = sni,
                insecure = allowInsecure,
                alpn = alpnList,
                utlsFingerprint = utlsFp
            ),
            transport = TransportConfig(
                type = transportType,
                path = path,
                host = hostHeader,
                serviceName = serviceName
            )
        )
        return Result.Success(profile)
    }

    private fun parseTrojan(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val password = uri.userInfo
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 443
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid Trojan server endpoint: host='$host', port=$port"))
        }

        val name = decodeFragment(uri.fragment, "Trojan-$host:$port")

        val knownKeys = setOf(
            "security", "tls", "sni", "serverName", "server_name", "server-name", "peer", "host",
            "fp", "fingerprint", "client-fingerprint", "client_fingerprint", "clientFingerprint", "alpn",
            "insecure", "allowInsecure", "allow_insecure", "allow-insecure", "skip-cert-verify", "skip_cert_verify",
            "type", "net", "transport", "path", "serviceName", "service_name", "service-name", "servicename", "service",
            "grpc-service-name", "grpc_service_name", "grpcServiceName",
            "mode", "grpc-mode", "grpc_mode", "authority", "headerType", "header-type", "headertype"
        )
        checkUnknownParams(uri, knownKeys, "Trojan")

        val rawSni = uri.getQueryParameter("sni", "serverName", "server_name", "server-name", "peer")?.ifBlank { null }
            ?: uri.getQueryParameter("host")?.takeIf { !isIpAddress(it) }?.ifBlank { null }
            ?: host
        val sni = sanitizeSni(rawSni, host)
        val fp = uri.getQueryParameter("fp", "fingerprint", "client-fingerprint", "client_fingerprint") ?: "chrome"
        val insecure = isAllowInsecure(uri)

        val typeParam = uri.getQueryParameter("type", "net", "transport") ?: "tcp"
        val headerType = uri.getQueryParameter("headerType", "header-type", "headertype") ?: ""
        val transportType = when (typeParam.lowercase()) {
            "ws" -> TransportType.WS
            "grpc" -> TransportType.GRPC
            "httpupgrade", "xhttp", "splithttp" -> TransportType.HTTP_UPGRADE
            "http", "h2" -> TransportType.HTTP
            "tcp", "raw" -> if (headerType.equals("http", true)) TransportType.HTTP else TransportType.TCP
            else -> TransportType.TCP
        }

        val alpnParam = uri.getQueryParameter("alpn")
        val alpnList = when {
            !alpnParam.isNullOrEmpty() -> alpnParam.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            transportType == TransportType.GRPC -> listOf("h2")
            transportType == TransportType.WS || transportType == TransportType.HTTP_UPGRADE -> listOf("http/1.1")
            else -> emptyList()
        }

        val path = uri.getQueryParameter("path") ?: uri.urlPath
        val hostHeader = uri.getQueryParameter("host", "authority") ?: sni
        val rawServiceName = uri.getQueryParameter(
            "serviceName", "service_name", "service-name", "servicename", "service",
            "grpc-service-name", "grpc_service_name", "grpcServiceName"
        ) ?: if (transportType == TransportType.GRPC) (path.ifEmpty { uri.urlPath }) else ""
        val serviceName = rawServiceName.removePrefix("/")
        val mode = uri.getQueryParameter("mode", "grpc-mode", "grpc_mode") ?: "gun"
        val authority = uri.getQueryParameter("authority") ?: hostHeader

        val profile = ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = ProtocolType.TROJAN,
            server = host,
            port = port,
            authSecret = password,
            tls = TlsConfig(
                enabled = true,
                serverName = sni,
                insecure = insecure,
                alpn = alpnList,
                utlsFingerprint = fp
            ),
            transport = TransportConfig(
                type = transportType,
                path = path,
                host = hostHeader,
                serviceName = serviceName,
                mode = mode,
                authority = authority
            )
        )
        return Result.Success(profile)
    }

    private fun parseShadowsocks(link: String): Result<ProxyProfile> {
        val withoutScheme = link.substring(5).trim()
        val fragment = withoutScheme.substringAfter('#', "")
        val beforeFragment = withoutScheme.substringBefore('#')
        // Strip SIP002 query (?plugin=...) before splitting authority/host:port so ports never break.
        val mainPart = beforeFragment.substringBefore('?')

        val (auth, rawHostPort) = if (mainPart.contains("@")) {
            val atIndex = mainPart.lastIndexOf('@')
            val authPart = mainPart.substring(0, atIndex)
            val hpPart = mainPart.substring(atIndex + 1)
            val urlDecodedAuth = try { URLDecoder.decode(authPart, "UTF-8") } catch (_: Exception) { authPart }
            val decodedAuth = if (urlDecodedAuth.contains(":")) urlDecodedAuth else String(decodeBase64Safe(authPart), Charsets.UTF_8)
            decodedAuth to hpPart
        } else {
            val decoded = String(decodeBase64Safe(mainPart.trimEnd('/')), Charsets.UTF_8)
            val atIndex = decoded.lastIndexOf('@')
            if (atIndex < 0) {
                return Result.Error(IllegalArgumentException("Invalid Shadowsocks URI: missing '@'"))
            }
            decoded.substring(0, atIndex) to decoded.substring(atIndex + 1).substringBefore('?')
        }

        val hostPort = rawHostPort.substringBefore('/').trim()

        val (method, password) = if (auth.contains(":")) {
            auth.substringBefore(':') to auth.substringAfter(':')
        } else {
            "aes-128-gcm" to auth
        }

        val host = if (hostPort.startsWith("[")) {
            hostPort.substringAfter("[").substringBefore("]")
        } else if (hostPort.contains(":")) {
            hostPort.substringBefore(':')
        } else {
            hostPort
        }
        val port = if (hostPort.startsWith("[")) {
            val after = hostPort.substringAfter("]")
            if (after.startsWith(":")) after.substring(1).toIntOrNull() ?: 8388 else 8388
        } else if (hostPort.contains(":")) {
            hostPort.substringAfter(':').toIntOrNull() ?: 8388
        } else {
            8388
        }

        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid Shadowsocks server endpoint: host='$host', port=$port"))
        }
        val name = decodeFragment(fragment, "SS-$host:$port")

        val profile = ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = ProtocolType.SHADOWSOCKS,
            server = host,
            port = port,
            authSecret = password,
            encryption = method
        )
        return Result.Success(profile)
    }

    private fun parseHysteria2(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val password = uri.userInfo
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 443
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid Hysteria2 server endpoint: host='$host', port=$port"))
        }
        val name = decodeFragment(uri.fragment, "Hy2-$host:$port")
        val rawSni = uri.getQueryParameter("sni") ?: host
        val sni = sanitizeSni(rawSni, host)
        val fp = uri.getQueryParameter("fp", "fingerprint") ?: "chrome"
        val insecure = isAllowInsecure(uri)
        val alpnParam = uri.getQueryParameter("alpn")
        val alpnList = if (!alpnParam.isNullOrEmpty()) {
            alpnParam.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf("h3")
        }

        val rawObfs = (uri.getQueryParameter("obfs") ?: "").trim()
        val obfs = if (rawObfs.equals("none", true)) "" else rawObfs
        val obfsPassword = if (obfs.isEmpty()) "" else (uri.getQueryParameter("obfs-password", "obfs_password", "obfsPassword") ?: "")
        val upMbps = uri.getQueryParameter("upmbps", "up", "up_mbps")?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        val downMbps = uri.getQueryParameter("downmbps", "down", "down_mbps")?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        val serverPorts = parsePortHoppingRanges(uri.getQueryParameter("mport", "ports", "server_ports"))

        val profile = ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = ProtocolType.HYSTERIA2,
            server = host,
            port = port,
            authSecret = password,
            encryption = obfs,
            obfsPassword = obfsPassword,
            upMbps = upMbps,
            downMbps = downMbps,
            tls = TlsConfig(
                enabled = true,
                serverName = sni,
                insecure = insecure,
                alpn = alpnList,
                utlsFingerprint = fp
            ),
            transport = TransportConfig(
                serverPorts = serverPorts
            )
        )
        return Result.Success(profile)
    }

    private fun parseWireGuard(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 51820
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid WireGuard server endpoint: host='$host', port=$port"))
        }
        val privateKey = uri.userInfo.ifBlank {
            uri.getQueryParameter("privatekey", "private_key", "private-key", "secretkey") ?: ""
        }
        val peerPublicKey = uri.getQueryParameter("publickey", "public_key", "public-key", "peer_public_key", "pbk") ?: ""
        val rawAddresses = uri.getQueryParameter("address", "addresses", "local_address", "ip") ?: "10.0.0.2/32"
        val addresses = rawAddresses.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { addr -> if ("/" in addr) addr else if (":" in addr) "$addr/128" else "$addr/32" }
        val preSharedKey = uri.getQueryParameter("presharedkey", "pre_shared_key", "psk") ?: ""
        val reserved = uri.getQueryParameter("reserved")
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.take(3)
            ?: emptyList()
        val mtu = uri.getQueryParameter("mtu")?.toIntOrNull()?.coerceIn(1200, 1500) ?: 1280
        val name = decodeFragment(uri.fragment, "WG-$host:$port")

        return Result.Success(
            ProxyProfile(
                id = UUID.randomUUID().toString(),
                name = name,
                protocol = ProtocolType.WIREGUARD,
                server = host,
                port = port,
                authSecret = privateKey,
                wireGuard = WireGuardConfig(
                    localAddresses = addresses,
                    peerPublicKey = peerPublicKey,
                    preSharedKey = preSharedKey,
                    reserved = reserved,
                    mtu = mtu
                )
            )
        )
    }

    private fun parseSocks(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 1080
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid SOCKS server endpoint: host='$host', port=$port"))
        }
        var auth = uri.userInfo
        if (auth.isNotEmpty() && !auth.contains(":")) {
            try {
                val decoded = String(Base64.getDecoder().decode(auth), Charsets.UTF_8)
                if (decoded.contains(":")) auth = decoded
            } catch (_: Exception) {}
        }
        val name = decodeFragment(uri.fragment, "SOCKS5-$host:$port")
        return Result.Success(
            ProxyProfile(
                id = UUID.randomUUID().toString(),
                name = name,
                protocol = ProtocolType.SOCKS,
                server = host,
                port = port,
                authSecret = auth
            )
        )
    }

    private fun parseHttpProxy(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val host = uri.host
        val isHttps = link.trim().startsWith("https://", ignoreCase = true)
        val port = if (uri.port > 0) uri.port else if (isHttps) 443 else 8080
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid HTTP proxy endpoint: host='$host', port=$port"))
        }
        val name = decodeFragment(uri.fragment, "HTTP-$host:$port")
        return Result.Success(
            ProxyProfile(
                id = UUID.randomUUID().toString(),
                name = name,
                protocol = ProtocolType.HTTP,
                server = host,
                port = port,
                authSecret = uri.userInfo,
                tls = TlsConfig(
                    enabled = isHttps,
                    serverName = uri.getQueryParameter("sni") ?: host,
                    insecure = isAllowInsecure(uri)
                )
            )
        )
    }

    private fun parseTuic(link: String): Result<ProxyProfile> {
        val uri = SimpleUri.parse(link)
        val host = uri.host
        val port = if (uri.port > 0) uri.port else 443
        if (host.isBlank() || port !in 1..65535) {
            return Result.Error(IllegalArgumentException("Invalid TUIC server endpoint: host='$host', port=$port"))
        }
        val name = decodeFragment(uri.fragment, "TUIC-$host:$port")
        val disableSni = uri.getQueryParameter("disable_sni", "disable-sni")?.let { it == "1" || it.equals("true", true) } ?: false
        val rawSni = if (disableSni) "" else (uri.getQueryParameter("sni") ?: host)
        val sni = if (disableSni) "" else sanitizeSni(rawSni, host)
        val alpnParam = uri.getQueryParameter("alpn")
        val alpnList = if (!alpnParam.isNullOrEmpty()) {
            alpnParam.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf("h3")
        }
        val insecure = isAllowInsecure(uri)
        val congestionControl = (uri.getQueryParameter("congestion_control", "congestion-control", "cc") ?: "")
            .trim().lowercase()
        val udpRelayMode = (uri.getQueryParameter("udp_relay_mode", "udp-relay-mode") ?: "")
            .trim().lowercase()
        val zeroRtt = uri.getQueryParameter("reduce_rtt", "reduce-rtt", "zero_rtt_handshake", "zero-rtt-handshake")
            ?.let { it == "1" || it.equals("true", true) } ?: false

        val profile = ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = ProtocolType.TUIC,
            server = host,
            port = port,
            authSecret = uri.userInfo, // format: "uuid:password" or "uuid"
            tls = TlsConfig(
                enabled = true,
                serverName = sni,
                insecure = insecure,
                alpn = alpnList
            ),
            transport = TransportConfig(
                congestionControl = congestionControl,
                udpRelayMode = udpRelayMode,
                zeroRttHandshake = zeroRtt
            )
        )
        return Result.Success(profile)
    }

    private fun normalizeVlessFlow(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.equals("xtls-rprx-vision-udp443", ignoreCase = true) -> "xtls-rprx-vision"
            trimmed.equals("xtls-rprx-vision", ignoreCase = true) -> "xtls-rprx-vision"
            trimmed.equals("none", ignoreCase = true) -> ""
            else -> trimmed
        }
    }

    private fun parsePortHoppingRanges(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val ranges = mutableListOf<String>()
        for (token in raw.split(",", ";")) {
            val clean = token.trim()
            if (clean.isEmpty()) continue
            val normalized = clean.replace('-', ':')
            if (normalized.contains(':')) {
                val parts = normalized.split(':', limit = 2)
                val start = parts[0].toIntOrNull()
                val end = parts[1].toIntOrNull()
                if (start != null && end != null && start in 1..65535 && end in start..65535) {
                    ranges.add("$start:$end")
                }
            } else {
                val single = normalized.toIntOrNull()
                if (single != null && single in 1..65535) {
                    ranges.add("$single:$single")
                }
            }
        }
        return ranges
    }

    private fun sanitizeSni(rawSni: String?, fallbackHost: String): String {
        if (rawSni.isNullOrBlank()) return fallbackHost
        val trimmed = rawSni.trim()
        if (trimmed.contains("://") || trimmed.contains("/") || trimmed.contains(" ")) {
            val stripped = trimmed.substringAfter("://").substringBefore("/").substringBefore(" ").substringBefore(":")
            return if (stripped.isNotBlank()) stripped else fallbackHost
        }
        return trimmed
    }

    private fun isIpAddress(host: String): Boolean {
        if (host.isEmpty()) return false
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) return true
        if (host.contains(':')) return true
        return false
    }

    private fun isAllowInsecure(uri: SimpleUri): Boolean {
        val keys = listOf(
            "insecure", "allowInsecure", "allow_insecure", "skip-cert-verify",
            "pcs", "pinSHA256", "pinnedCertificateChainSha256", "peerCertificateSha256"
        )
        return keys.any { key ->
            val v = uri.getQueryParameter(key)
            !v.isNullOrEmpty() && (v == "1" || v.equals("true", true) || key in listOf("pcs", "pinSHA256", "pinnedCertificateChainSha256", "peerCertificateSha256"))
        }
    }

    private fun decodeFragment(fragment: String?, default: String): String {
        if (fragment.isNullOrEmpty()) return default
        return try {
            URLDecoder.decode(fragment, "UTF-8")
        } catch (e: Exception) {
            fragment
        }
    }

    private fun decodeBase64Safe(str: String): ByteArray {
        val cleaned = str.trim().replace("\n", "").replace("\r", "").replace(" ", "")
            .replace('-', '+').replace('_', '/')
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return Base64.getDecoder().decode(padded)
    }
}
