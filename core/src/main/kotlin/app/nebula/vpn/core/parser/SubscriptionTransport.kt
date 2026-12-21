package app.nebula.vpn.core.parser

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.zip.GZIPInputStream

internal object SubscriptionTransport {
    private const val MAX_REDIRECTS = 10

    internal class Response(
        val status: Int,
        val message: String,
        val redirects: Int,
        val headers: Map<String, String>,
        val body: String
    )

    private fun sameOrigin(a: URL, b: URL): Boolean =
        a.protocol.equals(b.protocol, true) && a.host.equals(b.host, true) &&
            (if (a.port == -1) a.defaultPort else a.port) == (if (b.port == -1) b.defaultPort else b.port)

    fun get(
        address: String,
        userAgent: String,
        extraHeaders: Map<String, String>,
        inspectErrors: Boolean = false
    ): Response {
        val raw = address.trim()
        val initial = HttpFetchGuard.validateInitialUrl(if ("://" in raw) raw else "https://$raw")
        var target = initial
        var sendPrivateHeaders = true
        for (hop in 0..MAX_REDIRECTS) {
            val conn = (if (target.host == "127.0.0.1") target.openConnection(Proxy.NO_PROXY)
                else target.openConnection()) as HttpURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.setRequestProperty("Accept", "*/*")
                conn.setRequestProperty("Accept-Encoding", "gzip")
                conn.setRequestProperty("User-Agent", if (sendPrivateHeaders) userAgent else SubscriptionFetcher.DEFAULT_USER_AGENT)
                if (sendPrivateHeaders) extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }

                val status = conn.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("Missing subscription redirect location")
                    val next = try {
                        target.toURI().resolve(location).toString()
                    } catch (_: IllegalArgumentException) {
                        throw IllegalArgumentException("Invalid subscription redirect")
                    }
                    target = HttpFetchGuard.validateRedirectUrl(initial.host, next)
                    if (!sameOrigin(initial, target)) {
                        // Never re-enable device identifiers, custom UA or credentials later in the chain.
                        sendPrivateHeaders = false
                        if (initial.protocol != "https" || target.protocol != "https") {
                            throw SecurityException("Local subscription redirects must stay on the same origin")
                        }
                    }
                    continue
                }

                val message = conn.responseMessage.orEmpty()
                if (!inspectErrors && status !in 200..299) {
                    throw SubscriptionException.HttpError(status, message)
                }
                val headers = buildMap {
                    conn.headerFields.forEach { (name, values) ->
                        if (name != null) values.firstOrNull()?.let { put(name.lowercase(), it) }
                    }
                }
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use {
                    val decoded = if (conn.contentEncoding.equals("gzip", true)) GZIPInputStream(it) else it
                    HttpFetchGuard.readBoundedUtf8(decoded)
                }.orEmpty()
                return Response(status, message, hop, headers, body)
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many subscription redirects")
    }
}
