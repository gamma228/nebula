package app.nebula.vpn.core.builder

import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyGroup
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.model.TlsConfig
import app.nebula.vpn.core.model.TransportConfig
import app.nebula.vpn.core.model.TransportType
import app.nebula.vpn.core.proxy.ProfileValidationResult
import app.nebula.vpn.core.proxy.ProxyProfileValidator
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Multi-node selection strategy for the primary `"proxy"` outbound.
 */
@Serializable
enum class AutoSelectMode {
    SINGLE,
    URL_TEST,
    FALLBACK
}

/**
 * Builds standard sing-box JSON configuration strictly compliant with sing-box v1.14.x (tested on v1.14.10)
 * without deprecated legacy outbounds (uses route rule `action: "reject"` instead of `type: "block"`).
 * Supports VLESS/Reality, VMess, Trojan, Shadowsocks, Hysteria2 (including port hopping `server_ports`),
 * TUIC v5, WireGuard (v1.14 endpoints), SOCKS5, HTTP, multi-node URL-Test/Fallback groups, Clash API,
 * GeoSite/GeoIP SRS rule sets, Galaxy Watch / Wear OS compatibility, and Android/Windows TUN & Mixed inbounds.
 */
object SingBoxConfigBuilder {

    private val jsonSerializer = Json { prettyPrint = true }

    private const val MAX_AUTO_GROUP_NODES = 32

    private val WEARABLE_PACKAGES = listOf(
        "com.google.android.gms",
        "com.samsung.accessory",
        "com.samsung.android.app.watchmanager"
    )

    data class BuildConfig(
        val activeProfile: ProxyProfile?,
        val allProfiles: List<ProxyProfile> = emptyList(),
        val proxyGroups: List<ProxyGroup> = emptyList(),
        val autoSelectMode: AutoSelectMode = AutoSelectMode.SINGLE,
        val urlTestUrl: String = "https://www.gstatic.com/generate_204",
        val urlTestIntervalSeconds: Int = 300,
        val urlTestToleranceMs: Int = 50,
        val customRules: List<RoutingRule> = emptyList(),
        val routingMode: AppRoutingMode = AppRoutingMode.GLOBAL,
        val targetPackages: Set<String> = emptySet(),
        val remoteDnsUrl: String = "https://1.1.1.1/dns-query",
        val fakeDnsEnabled: Boolean = true,
        val killSwitchEnabled: Boolean = false,
        val mtu: Int = 1400,
        val localPortMixedInbound: Int? = null,
        val ipv6Enabled: Boolean = false,
        val ipv6Mode: String = "OFF", // "OFF", "ON", "FOLLOW_NETWORK"
        val blockQuic: Boolean = false, // Default false for Wear OS / Galaxy Watch compatibility
        val exemptWearableQuic: Boolean = true,
        val tlsFragmentEnabled: Boolean = true,
        val lanSharingEnabled: Boolean = false,
        val lanSharingPort: Int = 2081,
        val lanSharingUsername: String = "nebula",
        val lanSharingPassword: String = "",
        val logLevel: String = "warn",
        val tunStack: String = "gvisor",
        val endpointIndependentNat: Boolean = false,
        val isTunEnabled: Boolean = true,
        val clashApiPort: Int? = null,
        val clashApiSecret: String? = null,
        val autoDetectInterface: Boolean = false
    )

    fun build(config: BuildConfig): String {
        val isIpv6Active = config.ipv6Enabled ||
            config.ipv6Mode.equals("ON", ignoreCase = true) ||
            config.ipv6Mode.equals("FOLLOW_NETWORK", ignoreCase = true)

        val validPool = buildCandidatePool(config)
        val activeP = config.activeProfile ?: validPool.firstOrNull()
        val hasProxy = activeP != null
        val proxyDetourTag = if (hasProxy) "proxy" else null

        val endpointsList = mutableListOf<JsonObject>()
        val outboundsList = mutableListOf<JsonObject>()
        buildEndpointsAndOutbounds(config, activeP, validPool, endpointsList, outboundsList)

        val root = buildJsonObject {
            // 1. Logging
            putJsonObject("log") {
                put("level", config.logLevel)
                put("timestamp", true)
            }

            // 2. Clash API (live connections inspector, traffic & live selector switching)
            if (config.clashApiPort != null && config.clashApiPort in 1..65535) {
                putJsonObject("experimental") {
                    putJsonObject("clash_api") {
                        put("external_controller", "127.0.0.1:${config.clashApiPort}")
                        if (!config.clashApiSecret.isNullOrBlank()) {
                            put("secret", config.clashApiSecret)
                        }
                    }
                }
            }

            // 3. DNS
            put("dns", buildDnsObject(config, isIpv6Active, proxyDetourTag))

            // 4. Inbounds
            putJsonArray("inbounds") {
                if (config.isTunEnabled) {
                    add(buildJsonObject {
                        put("type", "tun")
                        put("tag", "tun-in")
                        putJsonArray("address") {
                            add(JsonPrimitive("172.19.0.1/30"))
                            if (isIpv6Active) {
                                add(JsonPrimitive("fdfe:dcba:9876::1/126"))
                            }
                        }
                        put("mtu", config.mtu)
                        put("auto_route", true)
                        put("strict_route", config.killSwitchEnabled)
                        put("endpoint_independent_nat", config.endpointIndependentNat)
                        put("stack", config.tunStack)
                    })
                }

                val mixedPort = config.localPortMixedInbound ?: if (!config.isTunEnabled) 2080 else null
                if (mixedPort != null && mixedPort in 1..65535) {
                    add(buildJsonObject {
                        put("type", "mixed")
                        put("tag", "mixed-in")
                        put("listen", "127.0.0.1")
                        put("listen_port", mixedPort)
                    })
                }

                if (config.lanSharingEnabled && config.lanSharingPassword.isNotBlank()) {
                    add(buildJsonObject {
                        put("type", "mixed")
                        put("tag", "mixed-in-lan")
                        put("listen", "0.0.0.0")
                        put("listen_port", config.lanSharingPort)
                        putJsonArray("users") {
                            add(buildJsonObject {
                                put("username", config.lanSharingUsername.ifBlank { "nebula" })
                                put("password", config.lanSharingPassword)
                            })
                        }
                    })
                }
            }

            // 5. Endpoints (WireGuard v1.14+)
            if (endpointsList.isNotEmpty()) {
                putJsonArray("endpoints") {
                    for (ep in endpointsList) add(ep)
                }
            }

            // 6. Outbounds
            putJsonArray("outbounds") {
                for (ob in outboundsList) add(ob)
            }

            // 7. Route
            put("route", buildRouteObject(config, finalTarget = if (hasProxy) "proxy" else "direct"))
        }

        return jsonSerializer.encodeToString(JsonObject.serializer(), root)
    }

    private fun buildCandidatePool(config: BuildConfig): List<ProxyProfile> {
        val result = LinkedHashMap<String, ProxyProfile>()
        val active = config.activeProfile
        if (active != null && ProxyProfileValidator.validate(active) is ProfileValidationResult.Valid) {
            result[active.id] = active
        }
        for (p in config.allProfiles) {
            if (result.size >= MAX_AUTO_GROUP_NODES) break
            if (!result.containsKey(p.id) && ProxyProfileValidator.validate(p) is ProfileValidationResult.Valid) {
                result[p.id] = p
            }
        }
        return result.values.toList()
    }

    private fun buildEndpointsAndOutbounds(
        config: BuildConfig,
        activeP: ProxyProfile?,
        validPool: List<ProxyProfile>,
        endpointsOut: MutableList<JsonObject>,
        outboundsOut: MutableList<JsonObject>
    ) {
        val useAutoGroup = config.autoSelectMode != AutoSelectMode.SINGLE && validPool.size >= 2
        val domainResolver = if (config.isTunEnabled && config.autoDetectInterface) "dns-direct-google" else "dns-local"

        if (useAutoGroup) {
            val nodeTags = mutableListOf<String>()
            validPool.forEachIndexed { index, profile ->
                val tag = "node-$index"
                nodeTags.add(tag)
                if (profile.protocol == ProtocolType.WIREGUARD) {
                    endpointsOut.add(buildWireGuardEndpoint(profile, tag, domainResolver))
                } else {
                    outboundsOut.add(buildOutboundForProfile(profile, tag, config.tlsFragmentEnabled, domainResolver))
                }
            }

            val intervalSec = config.urlTestIntervalSeconds.coerceIn(30, 3600)
            val tolerance = if (config.autoSelectMode == AutoSelectMode.FALLBACK) {
                2000
            } else {
                config.urlTestToleranceMs.coerceIn(10, 1000)
            }

            outboundsOut.add(buildJsonObject {
                put("type", "urltest")
                put("tag", "auto")
                putJsonArray("outbounds") {
                    for (t in nodeTags) add(JsonPrimitive(t))
                }
                put("url", config.urlTestUrl.ifBlank { "https://www.gstatic.com/generate_204" })
                put("interval", "${intervalSec}s")
                put("tolerance", tolerance)
                put("interrupt_exist_connections", false)
            })

            outboundsOut.add(buildJsonObject {
                put("type", "selector")
                put("tag", "proxy")
                putJsonArray("outbounds") {
                    add(JsonPrimitive("auto"))
                    for (t in nodeTags) add(JsonPrimitive(t))
                }
                put("default", "auto")
            })

            outboundsOut.add(buildJsonObject {
                put("type", "selector")
                put("tag", "select")
                putJsonArray("outbounds") {
                    add(JsonPrimitive("proxy"))
                }
                put("default", "proxy")
            })
        } else if (activeP != null) {
            if (activeP.protocol == ProtocolType.WIREGUARD) {
                endpointsOut.add(buildWireGuardEndpoint(activeP, "proxy", domainResolver))
            } else {
                outboundsOut.add(buildOutboundForProfile(activeP, "proxy", config.tlsFragmentEnabled, domainResolver))
            }
            outboundsOut.add(buildJsonObject {
                put("type", "selector")
                put("tag", "select")
                putJsonArray("outbounds") {
                    add(JsonPrimitive("proxy"))
                }
                put("default", "proxy")
            })
        }

        outboundsOut.add(buildJsonObject {
            put("type", "direct")
            put("tag", "direct")
        })
    }

    private fun buildDnsObject(
        config: BuildConfig,
        isIpv6Active: Boolean,
        proxyDetourTag: String?
    ): JsonObject = buildJsonObject {
        putJsonArray("servers") {
            add(buildJsonObject {
                put("type", "https")
                put("tag", "dns-remote-doh")
                put("server", "1.1.1.1")
                put("path", "/dns-query")
                proxyDetourTag?.let { put("detour", it) }
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", "cloudflare-dns.com")
                }
            })
            add(buildJsonObject {
                put("type", "https")
                put("tag", "dns-remote-google")
                put("server", "8.8.8.8")
                put("path", "/dns-query")
                proxyDetourTag?.let { put("detour", it) }
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", "dns.google")
                }
            })

            if (config.remoteDnsUrl.isNotBlank() && config.remoteDnsUrl != "https://1.1.1.1/dns-query") {
                if (config.remoteDnsUrl.startsWith("https://")) {
                    val withoutScheme = config.remoteDnsUrl.removePrefix("https://")
                    val serverHost = withoutScheme.substringBefore("/")
                    val path = "/" + withoutScheme.substringAfter("/", "dns-query")
                    add(buildJsonObject {
                        put("type", "https")
                        put("tag", "dns-remote-custom")
                        put("server", serverHost)
                        put("path", path)
                        proxyDetourTag?.let { put("detour", it) }
                        putJsonObject("tls") {
                            put("enabled", true)
                            if (!isIpAddress(serverHost)) {
                                put("server_name", serverHost)
                            }
                        }
                    })
                } else if (!config.remoteDnsUrl.startsWith("http://")) {
                    val serverHost = config.remoteDnsUrl.removePrefix("udp://").substringBefore(":")
                    add(buildJsonObject {
                        put("type", "udp")
                        put("tag", "dns-remote-custom")
                        put("server", serverHost)
                        proxyDetourTag?.let { put("detour", it) }
                    })
                }
            }

            add(buildJsonObject {
                put("type", "udp")
                put("tag", "dns-remote-udp")
                put("server", "8.8.8.8")
                proxyDetourTag?.let { put("detour", it) }
            })
            add(buildJsonObject {
                put("type", "udp")
                put("tag", "dns-direct-google")
                put("server", "8.8.8.8")
            })
            add(buildJsonObject {
                put("type", "udp")
                put("tag", "dns-direct-yandex")
                put("server", "77.88.8.8")
            })
            add(buildJsonObject {
                put("type", "local")
                put("tag", "dns-local")
            })
            if (config.fakeDnsEnabled && config.isTunEnabled) {
                add(buildJsonObject {
                    put("type", "fakeip")
                    put("tag", "dns-fakeip")
                    put("inet4_range", "198.18.0.0/15")
                    if (isIpv6Active) {
                        put("inet6_range", "fc00::/18")
                    }
                })
            }
        }

        putJsonArray("rules") {
            add(buildJsonObject {
                putJsonArray("domain_suffix") {
                    add(JsonPrimitive("local"))
                    add(JsonPrimitive("lan"))
                    add(JsonPrimitive("home.arpa"))
                    add(JsonPrimitive("internal"))
                }
                put("server", "dns-local")
            })
            // Public suffixes use the tunnel unless the user explicitly chose DIRECT.
            val directExactDomains = config.customRules
                .filter { it.isEnabled && it.action == RuleAction.DIRECT && it.type == RuleType.DOMAIN }
                .map { it.value.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .distinct()
            if (directExactDomains.isNotEmpty()) {
                add(buildJsonObject {
                    putJsonArray("domain") {
                        for (d in directExactDomains) add(JsonPrimitive(d))
                    }
                    put("server", "dns-local")
                })
            }
            val directDomainSuffixes = config.customRules
                .filter { it.isEnabled && it.action == RuleAction.DIRECT && it.type == RuleType.DOMAIN_SUFFIX }
                .map { it.value.trim().lowercase().removePrefix(".") }
                .filter { it.isNotEmpty() }
                .distinct()
            if (directDomainSuffixes.isNotEmpty()) {
                add(buildJsonObject {
                    putJsonArray("domain_suffix") {
                        for (d in directDomainSuffixes) add(JsonPrimitive(d))
                    }
                    put("server", "dns-local")
                })
            }

            add(buildJsonObject {
                putJsonArray("domain") {
                    add(JsonPrimitive("dns.google"))
                    add(JsonPrimitive("1dot1dot1dot1.cloudflare-dns.com"))
                    add(JsonPrimitive("cloudflare-dns.com"))
                    add(JsonPrimitive("one.one.one.one"))
                    add(JsonPrimitive("dns.alidns.com"))
                }
                put("server", "dns-remote-doh")
            })

            if (config.fakeDnsEnabled && config.isTunEnabled) {
                add(buildJsonObject {
                    putJsonArray("inbound") {
                        add(JsonPrimitive("tun-in"))
                    }
                    put("server", "dns-fakeip")
                })
            }
        }

        val custom = config.remoteDnsUrl.isNotBlank() &&
            config.remoteDnsUrl != "https://1.1.1.1/dns-query" && !config.remoteDnsUrl.startsWith("http://")
        put("final", if (custom) "dns-remote-custom" else "dns-remote-doh")
        put("strategy", if (isIpv6Active) "prefer_ipv4" else "ipv4_only")
    }

    private fun buildRouteObject(config: BuildConfig, finalTarget: String): JsonObject = buildJsonObject {
        if (config.autoDetectInterface) {
            put("auto_detect_interface", true)
        }
        put("default_domain_resolver", if (config.isTunEnabled && config.autoDetectInterface) "dns-direct-google" else "dns-local")
        put("final", finalTarget)

        val referencedRuleSets = config.customRules
            .filter { it.isEnabled && it.type == RuleType.RULE_SET }
            .map { it.value.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        if (referencedRuleSets.isNotEmpty()) {
            putJsonArray("rule_set") {
                for (rs in referencedRuleSets) {
                    val (tag, url) = resolveRuleSetTagAndUrl(rs)
                    add(buildJsonObject {
                        put("tag", tag)
                        put("type", "remote")
                        put("format", "binary")
                        put("url", url)
                        put("download_detour", finalTarget)
                    })
                }
            }
        }

        putJsonArray("rules") {
            add(buildJsonObject {
                put("action", "sniff")
                putJsonArray("sniffer") {
                    add(JsonPrimitive("http"))
                    add(JsonPrimitive("tls"))
                    add(JsonPrimitive("quic"))
                }
                put("timeout", "100ms")
            })

            add(buildJsonObject {
                put("protocol", "dns")
                put("action", "hijack-dns")
            })
            add(buildJsonObject {
                putJsonArray("port") { add(JsonPrimitive(53)) }
                put("action", "hijack-dns")
            })

            if (config.blockQuic) {
                if (config.exemptWearableQuic) {
                    add(buildJsonObject {
                        put("type", "logical")
                        put("mode", "and")
                        putJsonArray("rules") {
                            add(buildJsonObject { put("protocol", "quic") })
                            add(buildJsonObject {
                                putJsonArray("package_name") {
                                    for (pkg in WEARABLE_PACKAGES) add(JsonPrimitive(pkg))
                                }
                                put("invert", true)
                            })
                        }
                        put("action", "reject")
                    })
                    add(buildJsonObject {
                        put("type", "logical")
                        put("mode", "and")
                        putJsonArray("rules") {
                            add(buildJsonObject {
                                put("network", "udp")
                                putJsonArray("port") { add(JsonPrimitive(443)) }
                            })
                            add(buildJsonObject {
                                putJsonArray("package_name") {
                                    for (pkg in WEARABLE_PACKAGES) add(JsonPrimitive(pkg))
                                }
                                put("invert", true)
                            })
                        }
                        put("action", "reject")
                    })
                } else {
                    add(buildJsonObject {
                        put("protocol", "quic")
                        put("action", "reject")
                    })
                    add(buildJsonObject {
                        put("network", "udp")
                        putJsonArray("port") { add(JsonPrimitive(443)) }
                        put("action", "reject")
                    })
                }
            }

            add(buildJsonObject {
                put("ip_is_private", true)
                put("outbound", "direct")
            })

            // Telegram IP ranges & domains through proxy
            add(buildJsonObject {
                putJsonArray("ip_cidr") {
                    add(JsonPrimitive("91.108.4.0/22"))
                    add(JsonPrimitive("91.108.8.0/22"))
                    add(JsonPrimitive("91.108.12.0/22"))
                    add(JsonPrimitive("91.108.16.0/22"))
                    add(JsonPrimitive("91.108.20.0/22"))
                    add(JsonPrimitive("91.108.56.0/22"))
                    add(JsonPrimitive("149.154.160.0/20"))
                    add(JsonPrimitive("149.154.164.0/22"))
                    add(JsonPrimitive("149.154.168.0/22"))
                    add(JsonPrimitive("149.154.172.0/22"))
                }
                put("outbound", finalTarget)
            })
            add(buildJsonObject {
                putJsonArray("domain_suffix") {
                    add(JsonPrimitive("telegram.org"))
                    add(JsonPrimitive("t.me"))
                    add(JsonPrimitive("telegram.me"))
                    add(JsonPrimitive("telesco.pe"))
                    add(JsonPrimitive("tdesktop.com"))
                }
                put("outbound", finalTarget)
            })

            if (config.targetPackages.isNotEmpty()) {
                when (config.routingMode) {
                    AppRoutingMode.FORWARD_APPS -> {
                        add(buildJsonObject {
                            putJsonArray("package_name") {
                                for (pkg in config.targetPackages) add(JsonPrimitive(pkg))
                            }
                            put("outbound", finalTarget)
                        })
                        add(buildJsonObject {
                            put("outbound", "direct")
                        })
                    }
                    AppRoutingMode.BYPASS_APPS -> {
                        add(buildJsonObject {
                            putJsonArray("package_name") {
                                for (pkg in config.targetPackages) add(JsonPrimitive(pkg))
                            }
                            put("outbound", "direct")
                        })
                    }
                    AppRoutingMode.GLOBAL -> {}
                }
            }

            for (rule in config.customRules.sortedBy { it.priority }) {
                if (!rule.isEnabled) continue
                add(buildJsonObject {
                    when (rule.type) {
                        RuleType.DOMAIN -> putJsonArray("domain") { add(JsonPrimitive(rule.value)) }
                        RuleType.DOMAIN_SUFFIX -> putJsonArray("domain_suffix") { add(JsonPrimitive(rule.value)) }
                        RuleType.DOMAIN_KEYWORD -> putJsonArray("domain_keyword") { add(JsonPrimitive(rule.value)) }
                        RuleType.DOMAIN_REGEX -> putJsonArray("domain_regex") { add(JsonPrimitive(rule.value)) }
                        RuleType.IP_CIDR -> putJsonArray("ip_cidr") { add(JsonPrimitive(rule.value)) }
                        RuleType.PACKAGE_NAME -> putJsonArray("package_name") { add(JsonPrimitive(rule.value)) }
                        RuleType.RULE_SET -> {
                            val (tag, _) = resolveRuleSetTagAndUrl(rule.value.trim())
                            putJsonArray("rule_set") { add(JsonPrimitive(tag)) }
                        }
                        RuleType.PROCESS_NAME -> putJsonArray("process_name") { add(JsonPrimitive(rule.value)) }
                        RuleType.PROCESS_PATH -> putJsonArray("process_path") { add(JsonPrimitive(rule.value)) }
                    }
                    when (rule.action) {
                        RuleAction.DIRECT -> put("outbound", "direct")
                        RuleAction.BLOCK -> put("action", "reject")
                        RuleAction.PROXY -> put("outbound", rule.targetOutbound ?: finalTarget)
                    }
                })
            }
        }
    }

    internal fun resolveRuleSetTagAndUrl(raw: String): Pair<String, String> {
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            val tag = raw.substringAfterLast("/").removeSuffix(".srs").ifBlank { "custom-ruleset" }
            return tag to raw
        }
        val clean = raw.removeSuffix(".srs")
        val url = when {
            clean.startsWith("geoip-", ignoreCase = true) ->
                "https://raw.githubusercontent.com/SagerNet/sing-geoip/rule-set/$clean.srs"
            clean.startsWith("geosite-", ignoreCase = true) ->
                "https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/$clean.srs"
            else ->
                "https://raw.githubusercontent.com/SagerNet/sing-geosite/rule-set/$clean.srs"
        }
        return clean to url
    }

    private fun isIpAddress(host: String): Boolean {
        if (host.isEmpty()) return false
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) return true
        if (host.contains(':')) return true
        return false
    }

    private fun buildTlsObject(
        tls: TlsConfig,
        defaultServerName: String,
        transportType: TransportType = TransportType.TCP,
        isQuic: Boolean = false,
        tlsFragmentEnabled: Boolean = true
    ): JsonObject = buildJsonObject {
        put("enabled", true)
        val sni = tls.serverName.ifEmpty { defaultServerName }
        // A numeric endpoint is not consent to skip certificate verification.
        // Preserve the name for verification even when the dial address is pinned.
        if (sni.isNotEmpty()) put("server_name", sni)
        if (tls.realityPublicKey.isEmpty() && tls.insecure) put("insecure", true)
        val alpnToUse = when {
            tls.alpn.isNotEmpty() -> tls.alpn
            transportType == TransportType.WS || transportType == TransportType.HTTP_UPGRADE -> listOf("http/1.1")
            transportType == TransportType.GRPC -> listOf("h2")
            isQuic -> listOf("h3")
            else -> emptyList()
        }
        if (alpnToUse.isNotEmpty()) {
            putJsonArray("alpn") {
                for (a in alpnToUse) add(JsonPrimitive(a))
            }
        }
        if (!isQuic) {
            val rawFp = tls.utlsFingerprint.trim().lowercase()
            val supportedFp = setOf("chrome", "firefox", "edge", "safari", "360", "qq", "ios", "android", "random", "randomized")
            val fpToUse = when {
                rawFp in supportedFp -> rawFp
                rawFp in setOf("unsafe", "none", "off", "disable", "disabled") -> null
                tls.realityPublicKey.isNotEmpty() -> "chrome"
                rawFp.isEmpty() -> "chrome"
                else -> null
            }
            if (fpToUse != null) {
                putJsonObject("utls") {
                    put("enabled", true)
                    put("fingerprint", fpToUse)
                }
            }
        }
        if (tls.realityPublicKey.isNotEmpty()) {
            putJsonObject("reality") {
                put("enabled", true)
                put("public_key", tls.realityPublicKey)
                if (tls.realityShortId.isNotEmpty()) {
                    put("short_id", tls.realityShortId)
                }
            }
        }
        if (tlsFragmentEnabled && !isQuic && transportType != TransportType.GRPC && tls.realityPublicKey.isEmpty()) {
            put("fragment", true)
            put("fragment_fallback_delay", "500ms")
        }
    }

    private fun buildTransportObject(
        transport: TransportConfig,
        defaultHost: String = "",
        sni: String = ""
    ): JsonObject? {
        if (transport.type == TransportType.TCP) return null
        return buildJsonObject {
            when (transport.type) {
                TransportType.WS -> {
                    put("type", "ws")
                    val rawPath = transport.path
                    val path = when {
                        rawPath.isEmpty() -> "/"
                        rawPath.startsWith("/") -> rawPath
                        else -> "/$rawPath"
                    }
                    put("path", path)
                    val hostHeader = transport.host.ifEmpty { sni.ifEmpty { defaultHost } }
                    if (hostHeader.isNotEmpty()) {
                        putJsonObject("headers") {
                            put("Host", hostHeader)
                        }
                    }
                    if (path.contains("ed=") || path.contains("early_data")) {
                        put("max_early_data", 2048)
                        put("early_data_header_name", "Sec-WebSocket-Protocol")
                    }
                }
                TransportType.GRPC -> {
                    put("type", "grpc")
                    val service = transport.serviceName.ifEmpty { transport.path }.removePrefix("/")
                    if (service.isNotEmpty()) {
                        put("service_name", service)
                    }
                    if (transport.authority.isNotEmpty()) {
                        put("authority", transport.authority)
                    }
                    put("idle_timeout", "60s")
                    put("ping_timeout", "30s")
                    put("permit_without_stream", false)
                }
                TransportType.HTTP_UPGRADE -> {
                    put("type", "httpupgrade")
                    val rawPath = transport.path
                    val path = when {
                        rawPath.isEmpty() -> "/"
                        rawPath.startsWith("/") -> rawPath
                        else -> "/$rawPath"
                    }
                    put("path", path)
                    val hostHeader = transport.host.ifEmpty { sni.ifEmpty { defaultHost } }
                    if (hostHeader.isNotEmpty()) {
                        put("host", hostHeader)
                    }
                }
                TransportType.HTTP -> {
                    put("type", "http")
                    val hosts = transport.host.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .ifEmpty {
                            val fallback = sni.ifEmpty { defaultHost }
                            if (fallback.isNotEmpty()) listOf(fallback) else emptyList()
                        }
                    if (hosts.isNotEmpty()) {
                        putJsonArray("host") {
                            for (h in hosts) add(JsonPrimitive(h))
                        }
                    }
                    val rawPath = transport.path
                    if (rawPath.isNotEmpty()) {
                        put("path", if (rawPath.startsWith("/")) rawPath else "/$rawPath")
                    }
                }
                TransportType.TCP -> {}
            }
        }
    }

    private fun buildWireGuardEndpoint(
        profile: ProxyProfile,
        tag: String,
        domainResolver: String = "dns-local"
    ): JsonObject = buildJsonObject {
        put("type", "wireguard")
        put("tag", tag)
        val addresses = profile.wireGuard.localAddresses.ifEmpty { listOf("10.0.0.2/32") }
        putJsonArray("address") {
            for (addr in addresses) add(JsonPrimitive(addr))
        }
        put("private_key", profile.authSecret)
        if (profile.wireGuard.mtu > 0) {
            put("mtu", profile.wireGuard.mtu)
        }
        if (!isIpAddress(profile.server)) {
            put("domain_resolver", domainResolver)
        }
        putJsonArray("peers") {
            add(buildJsonObject {
                put("address", profile.server)
                put("port", profile.port)
                put("public_key", profile.wireGuard.peerPublicKey)
                if (profile.wireGuard.preSharedKey.isNotEmpty()) {
                    put("pre_shared_key", profile.wireGuard.preSharedKey)
                }
                if (profile.wireGuard.reserved.isNotEmpty()) {
                    putJsonArray("reserved") {
                        for (b in profile.wireGuard.reserved) add(JsonPrimitive(b))
                    }
                }
                putJsonArray("allowed_ips") {
                    add(JsonPrimitive("0.0.0.0/0"))
                    add(JsonPrimitive("::/0"))
                }
            })
        }
    }

    private fun buildOutboundForProfile(
        profile: ProxyProfile,
        tag: String,
        tlsFragmentEnabled: Boolean,
        domainResolver: String = "dns-local"
    ): JsonObject = buildJsonObject {
        if (!isIpAddress(profile.server)) {
            put("domain_resolver", domainResolver)
        }
        when (profile.protocol) {
            ProtocolType.SHADOWSOCKS -> {
                val ssMethod = profile.encryption.ifEmpty { "aes-128-gcm" }
                val ssPassword = if (profile.authSecret.startsWith("$ssMethod:")) {
                    profile.authSecret.removePrefix("$ssMethod:")
                } else {
                    profile.authSecret
                }
                put("type", "shadowsocks")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                put("method", ssMethod)
                put("password", ssPassword)
            }
            ProtocolType.VLESS -> {
                put("type", "vless")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                put("uuid", profile.authSecret)
                put("packet_encoding", profile.packetEncoding.ifEmpty { "xudp" })
                val normalizedFlow = normalizeSingBoxFlow(profile.tls.flow)
                val flowVal = when {
                    profile.tls.enabled && profile.transport.type == TransportType.TCP && normalizedFlow != null -> normalizedFlow
                    profile.tls.enabled && profile.transport.type == TransportType.TCP && profile.tls.realityPublicKey.isNotEmpty() -> "xtls-rprx-vision"
                    else -> null
                }
                if (flowVal != null) put("flow", flowVal)
                if (profile.tls.enabled) {
                    put("tls", buildTlsObject(profile.tls, profile.server, profile.transport.type, tlsFragmentEnabled = tlsFragmentEnabled))
                }
                buildTransportObject(profile.transport, profile.server, profile.tls.serverName)?.let {
                    put("transport", it)
                }
            }
            ProtocolType.VMESS -> {
                put("type", "vmess")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                put("uuid", profile.authSecret)
                put("security", profile.encryption.ifEmpty { "auto" })
                put("alter_id", 0)
                put("packet_encoding", profile.packetEncoding.ifEmpty { "xudp" })
                if (profile.tls.enabled) {
                    put("tls", buildTlsObject(profile.tls, profile.server, profile.transport.type, tlsFragmentEnabled = tlsFragmentEnabled))
                }
                buildTransportObject(profile.transport, profile.server, profile.tls.serverName)?.let {
                    put("transport", it)
                }
            }
            ProtocolType.TROJAN -> {
                put("type", "trojan")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                put("password", profile.authSecret)
                val tlsToUse = if (profile.tls.enabled) profile.tls else profile.tls.copy(enabled = true)
                put("tls", buildTlsObject(tlsToUse, profile.server, profile.transport.type, tlsFragmentEnabled = tlsFragmentEnabled))
                buildTransportObject(profile.transport, profile.server, profile.tls.serverName)?.let {
                    put("transport", it)
                }
            }
            ProtocolType.HYSTERIA2 -> {
                put("type", "hysteria2")
                put("tag", tag)
                put("server", profile.server)
                if (profile.transport.serverPorts.isNotEmpty()) {
                    putJsonArray("server_ports") {
                        for (range in profile.transport.serverPorts) add(JsonPrimitive(range))
                    }
                } else {
                    put("server_port", profile.port)
                }
                put("password", profile.authSecret)
                val obfsType = profile.encryption.trim().lowercase()
                if (profile.obfsPassword.isNotBlank() && obfsType != "none") {
                    putJsonObject("obfs") {
                        put("type", obfsType.ifBlank { "salamander" })
                        put("password", profile.obfsPassword)
                    }
                }
                if (profile.upMbps > 0) put("up_mbps", profile.upMbps)
                if (profile.downMbps > 0) put("down_mbps", profile.downMbps)
                val tlsToUse = if (profile.tls.enabled) profile.tls else profile.tls.copy(enabled = true)
                put("tls", buildTlsObject(tlsToUse, profile.server, isQuic = true, tlsFragmentEnabled = false))
            }
            ProtocolType.TUIC -> {
                put("type", "tuic")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                val parts = profile.authSecret.split(":", limit = 2)
                put("uuid", parts[0])
                if (parts.size > 1 && parts[1].isNotEmpty()) {
                    put("password", parts[1])
                }
                val tlsToUse = if (profile.tls.enabled) profile.tls else profile.tls.copy(enabled = true)
                put("tls", buildTlsObject(tlsToUse, profile.server, isQuic = true, tlsFragmentEnabled = false))
                val cc = profile.transport.congestionControl.trim().lowercase()
                put("congestion_control", if (cc in setOf("cubic", "new_reno", "bbr")) cc else "bbr")
                val udpMode = profile.transport.udpRelayMode.trim().lowercase()
                if (udpMode in setOf("native", "quic")) {
                    put("udp_relay_mode", udpMode)
                }
                if (profile.transport.zeroRttHandshake) {
                    put("zero_rtt_handshake", true)
                }
            }
            ProtocolType.SOCKS -> {
                put("type", "socks")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                put("version", "5")
                if (profile.authSecret.contains(":")) {
                    val parts = profile.authSecret.split(":", limit = 2)
                    if (parts[0].isNotEmpty()) put("username", parts[0])
                    if (parts[1].isNotEmpty()) put("password", parts[1])
                }
            }
            ProtocolType.HTTP -> {
                put("type", "http")
                put("tag", tag)
                put("server", profile.server)
                put("server_port", profile.port)
                if (profile.authSecret.contains(":")) {
                    val parts = profile.authSecret.split(":", limit = 2)
                    if (parts[0].isNotEmpty()) put("username", parts[0])
                    if (parts[1].isNotEmpty()) put("password", parts[1])
                }
                if (profile.tls.enabled) {
                    put("tls", buildTlsObject(profile.tls, profile.server, tlsFragmentEnabled = false))
                }
            }
            ProtocolType.WIREGUARD -> {
                // WireGuard profiles are emitted via top-level `endpoints`; guard for defensive safety
                put("type", "direct")
                put("tag", tag)
            }
        }
    }

    /**
     * Normalizes Xray/v2rayN VLESS flow values to sing-box compatible values.
     * Xray's `xtls-rprx-vision-udp443` is not accepted verbatim by sing-box; it maps cleanly to `xtls-rprx-vision`.
     */
    internal fun normalizeSingBoxFlow(rawFlow: String): String? {
        val clean = rawFlow.trim().lowercase()
        return when {
            clean.isEmpty() || clean == "none" -> null
            clean == "xtls-rprx-vision" || clean == "xtls-rprx-vision-udp443" -> "xtls-rprx-vision"
            else -> null
        }
    }
}
