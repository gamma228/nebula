package app.nebula.vpn.core.windows

/** Keep useful error categories but strip addresses and credentials before the in-memory log. */
internal object DiagnosticPrivacy {
    private val uri = Regex("""(?i)\b[a-z][a-z0-9+.-]{1,24}://[^\s"']+""")
    private val token = Regex("""(?i)\b(?:bearer\s+|(?:password|token|secret|uuid|private[_-]?key|pbk|sid|x-hwid)["']?\s*[:=]\s*["']?)[^\s"',}]+""")
    private val uuid = Regex("""(?i)\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\b""")
    private val host = Regex("""(?i)(?<![\w.-])(?:[a-z0-9_-]{1,63}\.){1,32}(?:[a-z]{2,63}|[0-9]{1,3})\b""")
    private val ipv6 = Regex("""(?i)(?:[0-9a-f]{0,4}:){2,7}[0-9a-f]{0,4}""")

    fun redact(line: String): String {
        var result = line.take(4096)
        for (pattern in listOf(uri, token, uuid, host, ipv6)) {
            result = pattern.replace(result, "[…]")
        }
        return result
    }
}
