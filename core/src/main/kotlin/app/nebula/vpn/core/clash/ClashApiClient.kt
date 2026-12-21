package app.nebula.vpn.core.clash

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Serializable
data class ConnectionMetadata(
    val network: String = "",
    val type: String = "",
    val sourceIP: String = "",
    val destinationIP: String = "",
    val destinationPort: String = "",
    val host: String = "",
    val processPath: String = ""
) {
    val displayTarget: String
        get() {
            val targetHost = host.ifBlank { destinationIP }
            return if (destinationPort.isNotBlank()) "$targetHost:$destinationPort" else targetHost
        }
}

@Serializable
data class ActiveConnection(
    val id: String,
    val metadata: ConnectionMetadata = ConnectionMetadata(),
    val upload: Long = 0,
    val download: Long = 0,
    val start: String = "",
    val chains: List<String> = emptyList(),
    val rule: String = "",
    val rulePayload: String = ""
)

@Serializable
data class ConnectionsSnapshot(
    val downloadTotal: Long = 0,
    val uploadTotal: Long = 0,
    val connections: List<ActiveConnection> = emptyList()
)

data class ProxyNodeStatus(
    val name: String,
    val type: String,
    val now: String? = null,
    val all: List<String> = emptyList(),
    val lastDelayMs: Int? = null
)

/**
 * Shared localhost Clash API client for both Android (libbox) and Desktop (sing-box.exe).
 * Authenticates via Bearer secret when configured so untrusted local callers cannot query or mutate sessions.
 */
object ClashApiClient {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchConnections(
        port: Int = 9090,
        secret: String? = null
    ): ConnectionsSnapshot? = withContext(Dispatchers.IO) {
        if (port !in 1..65535) return@withContext null
        try {
            val conn = openConnection("http://127.0.0.1:$port/connections", "GET", secret)
            try {
                if (conn.responseCode == 200) {
                    val body = app.nebula.vpn.core.parser.HttpFetchGuard.readBoundedUtf8(conn.inputStream)
                    json.decodeFromString<ConnectionsSnapshot>(body)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun closeConnection(
        id: String,
        port: Int = 9090,
        secret: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (port !in 1..65535 || id.isBlank()) return@withContext false
        try {
            val encoded = URLEncoder.encode(id, "UTF-8").replace("+", "%20")
            val conn = openConnection("http://127.0.0.1:$port/connections/$encoded", "DELETE", secret)
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun closeAllConnections(
        port: Int = 9090,
        secret: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (port !in 1..65535) return@withContext false
        try {
            val conn = openConnection("http://127.0.0.1:$port/connections", "DELETE", secret)
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchProxies(
        port: Int = 9090,
        secret: String? = null
    ): Map<String, ProxyNodeStatus> = withContext(Dispatchers.IO) {
        if (port !in 1..65535) return@withContext emptyMap()
        try {
            val conn = openConnection("http://127.0.0.1:$port/proxies", "GET", secret)
            try {
                if (conn.responseCode != 200) return@withContext emptyMap()
                val body = app.nebula.vpn.core.parser.HttpFetchGuard.readBoundedUtf8(conn.inputStream)
                val root = json.parseToJsonElement(body).jsonObject
                val proxiesObj = root["proxies"]?.jsonObject ?: return@withContext emptyMap()
                proxiesObj.entries.associate { (key, value) ->
                    val obj = value as? JsonObject ?: JsonObject(emptyMap())
                    val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val now = obj["now"]?.jsonPrimitive?.contentOrNull
                    val all = obj["all"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                    val lastDelay = obj["history"]?.jsonArray?.lastOrNull()?.jsonObject
                        ?.get("delay")?.jsonPrimitive?.intOrNull
                    key to ProxyNodeStatus(
                        name = key,
                        type = type,
                        now = now,
                        all = all,
                        lastDelayMs = lastDelay?.takeIf { it > 0 }
                    )
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun selectProxy(
        groupTag: String,
        proxyTag: String,
        port: Int = 9090,
        secret: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (port !in 1..65535 || groupTag.isBlank() || proxyTag.isBlank()) return@withContext false
        try {
            val encodedGroup = URLEncoder.encode(groupTag, "UTF-8").replace("+", "%20")
            val conn = openConnection("http://127.0.0.1:$port/proxies/$encodedGroup", "PUT", secret).apply {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                val escaped = proxyTag.replace("\\", "\\\\").replace("\"", "\\\"")
                conn.outputStream.use { it.write("{\"name\":\"$escaped\"}".toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun isReachable(port: Int = 9090, secret: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (port !in 1..65535) return@withContext false
        try {
            val conn = openConnection("http://127.0.0.1:$port/version", "GET", secret)
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun openConnection(url: String, method: String, secret: String?): HttpURLConnection {
        return (URL(url).openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 1500
            readTimeout = 2000
            requestMethod = method
            if (!secret.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $secret")
            }
        }
    }
}
