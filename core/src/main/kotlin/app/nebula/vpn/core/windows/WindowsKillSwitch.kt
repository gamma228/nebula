package app.nebula.vpn.core.windows

import app.nebula.vpn.core.model.ProxyProfile
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.*
import java.io.File
import java.net.IDN
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

enum class ProtectionState { OFF, LOCKED, ACTIVE, ERROR }

internal interface FilterSession {
    fun permit(address: ByteArray, port: Int, adapter: String?)
    fun seal()
    fun close()
}

internal interface GuardNative : Library {
    fun GuardOpen(handle: PointerByReference): Int
    fun GuardAllow(handle: Pointer, exe: WString, address: ByteArray, size: Int, port: Int, adapter: WString?): Int
    fun GuardSeal(handle: Pointer): Int
    fun GuardClose(handle: Pointer): Int
}

private fun verifyResult(code: Int) {
    check(code == 0) { "Windows Filtering Platform (0x${code.toUInt().toString(16)})" }
}

internal class WindowsFilters private constructor(
    private val api: GuardNative, private val handle: Pointer, private val binary: WString
) : FilterSession {
    companion object {
        internal fun loadApi(exe: File): GuardNative {
            val dll = File(exe.parentFile, "NebulaGuard.dll")
            val digest = WindowsFilters::class.java.getResourceAsStream("/nebula-guard.sha256")
                ?.bufferedReader()?.use { it.readText().trim() }
            check(dll.isFile && digest != null && SingBoxBinaryVerifier.calculateSha256(dll).equals(digest, true)) {
                "NebulaGuard.dll verification failed"
            }
            return Native.load(dll.absolutePath, GuardNative::class.java)
        }

        fun open(exe: File): FilterSession {
            try {
                val api = loadApi(exe)
                val out = PointerByReference()
                verifyResult(api.GuardOpen(out))
                return WindowsFilters(api, checkNotNull(out.value), WString(exe.absolutePath))
            } catch (e: LinkageError) {
                throw IllegalStateException("Windows filtering module unavailable", e)
            }
        }
    }

    override fun permit(address: ByteArray, port: Int, adapter: String?) =
        verifyResult(api.GuardAllow(handle, binary, address, address.size, port, adapter?.let(::WString)))
    override fun seal() = verifyResult(api.GuardSeal(handle))
    override fun close() = verifyResult(api.GuardClose(handle))
}

internal data class ProtectedPlan(
    val config: String, val server: String, val address: InetAddress, val port: Int, val adapter: String
)

/** All operations serialized by the owning controller's lifecycle mutex. */
internal class WindowsKillSwitch(
    private val open: () -> FilterSession,
    private val resolve: (String) -> InetAddress = ::bootstrap
) {
    private var filters: FilterSession? = null
    private var pinned: Pair<String, InetAddress>? = null
    private val status = MutableStateFlow(ProtectionState.OFF)
    val state = status.asStateFlow()
    val held get() = filters != null

    fun prepare(root: JsonObject, profile: ProxyProfile): ProtectedPlan? {
        val inbounds = root.getValue("inbounds").jsonArray.map { it.jsonObject }
        val tun = inbounds.singleOrNull { it["type"]?.jsonPrimitive?.content == "tun" }
        if (tun?.get("strict_route")?.jsonPrimitive?.booleanOrNull != true) {
            check(!held) { "Disconnect before changing Kill Switch or TUN mode" }
            return null
        }
        require(!profile.tls.insecure) { "Kill Switch requires certificate verification. Choose another profile." }
        val host = profile.server.removeSurrounding("[", "]")
        val address = literal(host) ?: pinned?.takeIf { it.first == host }?.second ?: run {
            check(!held) { "Disconnect before resolving a different VPN server" }
            resolve(host)
        }
        require(!address.isAnyLocalAddress && !address.isLoopbackAddress && !address.isMulticastAddress)
        val alias = "Nebula-" + UUID.randomUUID().toString().take(12)
        val ip = JsonPrimitive(address.hostAddress)
        fun JsonObject.text(name: String) = get(name)?.jsonPrimitive?.content
        fun JsonObject.items(name: String) = get(name)?.jsonArray.orEmpty().map { it.jsonObject }
        fun JsonObject.edit(vararg entries: Pair<String, JsonElement>) = JsonObject(this + entries)
        var targets = 0
        fun pin(node: JsonObject): JsonObject {
            if (node.text("tag") != "proxy") return node
            targets++
            val clean = JsonObject(node - "domain_resolver")
            if (node.text("type") == "wireguard") {
                val peer = node.items("peers").single()
                require(peer.text("address") == profile.server && peer.text("port") == profile.port.toString())
                return clean.edit("peers" to JsonArray(listOf(peer.edit("address" to ip))))
            }
            require(node.text("server") == profile.server && node.text("server_port") == profile.port.toString())
            // The original TLS SNI and HTTP Host were already derived by the builder.
            return clean.edit("server" to ip)
        }
        val updated = root.toMutableMap()
        updated["inbounds"] = JsonArray(inbounds.map {
            if (it == tun) it.edit("interface_name" to JsonPrimitive(alias)) else it
        })
        for (key in listOf("endpoints", "outbounds")) {
            if (key in root) updated[key] = JsonArray(root.items(key).filter { it.text("type") != "direct" }.map(::pin))
        }
        require(targets == 1) { "Kill Switch requires one selected server" }
        val dns = root.getValue("dns").jsonObject
        val servers = dns.items("servers").filter {
            (it.text("type") == "https" && it.text("detour") == "proxy") || it.text("type") == "fakeip"
        }
        val resolver = if (servers.any { it.text("tag") == "dns-remote-custom" }) "dns-remote-custom" else "dns-remote-doh"
        updated["dns"] = dns.edit(
            "servers" to JsonArray(servers),
            "rules" to JsonArray(dns.items("rules").filter { it.text("server") == "dns-fakeip" }),
            "final" to JsonPrimitive(resolver)
        )
        val route = root.getValue("route").jsonObject
        require(route.text("final") == "proxy")
        updated["route"] = route.edit(
            "default_domain_resolver" to JsonPrimitive("dns-remote-doh"),
            "rules" to JsonArray(route.items("rules").filter { it.text("outbound") != "direct" })
        )
        return ProtectedPlan(JsonObject(updated).toString(), host, address, profile.port, alias)
    }

    fun arm(plan: ProtectedPlan) {
        val current = filters ?: open().also { filters = it }
        status.value = ProtectionState.LOCKED
        pinned = plan.server to plan.address
        current.permit(plan.address.address, plan.port, null)
    }

    fun attach(plan: ProtectedPlan) {
        checkNotNull(filters).permit(plan.address.address, plan.port, plan.adapter)
        status.value = ProtectionState.ACTIVE
    }

    fun finish(keepLocked: Boolean) {
        val current = filters ?: return
        try {
            if (keepLocked) {
                current.seal()
                status.value = ProtectionState.LOCKED
            } else {
                current.close()
                pinned = null
                filters = null
                status.value = ProtectionState.OFF
            }
        } catch (e: Exception) {
            status.value = ProtectionState.ERROR
            throw e
        }
    }
}

private fun literal(host: String): InetAddress? {
    if (host.matches(Regex("[0-9a-fA-F:]+")) && ':' in host) return InetAddress.getByName(host)
    val octets = host.split('.')
    if (octets.size != 4 || octets.any { it.toIntOrNull() !in 0..255 }) return null
    return InetAddress.getByAddress(ByteArray(4) { octets[it].toInt().toByte() })
}

// Only the VPN server name is resolved before the first lock. No OS-DNS fallback.
// Reconnects use the pinned address, without opening a DNS exception in WFP.
private fun bootstrap(host: String): InetAddress {
    val ascii = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
    require(ascii.length in 1..253)
    for (type in listOf(1, 28)) {
        val url = URL("https://1.1.1.1/dns-query?name=$ascii&type=$type")
        val conn = url.openConnection(Proxy.NO_PROXY) as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 4000
            conn.readTimeout = 4500
            conn.setRequestProperty("Accept", "application/dns-json")
            if (conn.responseCode != 200) break
            val body = conn.inputStream.use { it.readNBytes(65536).decodeToString() }
            val answers = Json.parseToJsonElement(body).jsonObject["Answer"]?.jsonArray.orEmpty()
            answers.firstNotNullOfOrNull {
                val rr = it.jsonObject
                if (rr["type"]?.jsonPrimitive?.intOrNull == type) literal(rr.getValue("data").jsonPrimitive.content) else null
            }?.let { return it }
        } finally { conn.disconnect() }
    }
    error("Could not resolve the VPN server via HTTPS")
}
