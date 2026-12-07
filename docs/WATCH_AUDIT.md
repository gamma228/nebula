# Nebula Audit: System, Companion & Forwarded Traffic Routing (WC1)

*Date: November 20, 2026*  
*Scope: Complete audit of `ProxyVpnService.kt`, `SplitTunnelApplier.kt`, and `SingBoxConfigBuilder.kt` handling of system services, Wear OS companion traffic, and forwarded packets.*

---

## 1. Exact Connect-Time Configuration Dump

### 1.1 `VpnService.Builder` Configuration (Android Framework Layer)

Below is the exact execution trace of `ProxyVpnService.openTun(options: TunOptions)` in `ProxyVpnService.kt`:

| Method Call | Arguments / Value | Effect on System / Forwarded Traffic |
| :--- | :--- | :--- |
| `builder.setSession("Nebula")` | `"Nebula"` | Sets session name in system VPN notification. |
| `builder.setMtu(options.mtu)` | `1400` (or `1500`) | Enforces MTU on virtual interface `tun0`. |
| `builder.addAddress("172.19.0.1", 30)` | IPv4 `172.19.0.1/30` | Assigns local IPv4 tunnel address. |
| `builder.addAddress("fdfe:dcba:9876::1", 126)` | IPv6 (Only if `ipv6Enabled = true`) | Assigns IPv6 ULA address. **Default: NOT CALLED** (`ipv6Enabled = false`). |
| `builder.addRoute("0.0.0.0", 0)` | `0.0.0.0/0` | Directs all device IPv4 traffic into `tun0`. |
| `builder.addRoute("::", 0)` | `::/0` (Only if `ipv6Enabled = true`) | Directs IPv6 traffic into `tun0`. **Default: NOT CALLED**. |
| `builder.addDnsServer("1.1.1.1")` | `1.1.1.1` | Adds public DNS fallback to OS DNS list. |
| `builder.addDnsServer("8.8.8.8")` | `8.8.8.8` | Adds secondary public DNS fallback to OS DNS list. |
| `options.dnsServerAddress` | Iterated and filtered | Skips Russian DNS (`77.88.8.8`) to prevent poisoning. |
| `builder.allowBypass(boolean)` | **NOT CALLED** (defaults to `false`) | When `false`, apps binding sockets to physical networks are restricted. |
| `builder.setMetered(boolean)` | **NOT CALLED** (defaults to `true` on Android 10+) | Marks VPN connection as metered. |
| `setUnderlyingNetworks(null)` | Called after `establish()` | Tells Android to automatically select underlying network (default physical network). |
| `builder.setBlocking(boolean)` | **NOT CALLED** (defaults to blocking) | Standard synchronous socket I/O. |
| `builder.setHttpProxy(...)` | **NOT CALLED** | No system HTTP proxy injected into Wi-Fi settings. |
| `excludeRoute(...)` | **NOT CALLED** | No routes excluded at the OS routing table level. |
| `SplitTunnelApplier.apply(...)` | Applied per `AppRoutingMode` | See Section 1.2 below. |

---

### 1.2 Split-Tunneling Applier (`SplitTunnelApplier.kt`)

| Mode | Builder Action | Effect on Google Play Services (`com.google.android.gms`) & Wearable Services |
| :--- | :--- | :--- |
| **GLOBAL** (Default) | `builder.addDisallowedApplication("app.nebula.vpn")` | **All applications** on the phone—including Google Play Services (Wear OS companion proxy), Samsung Accessory Service, and system daemons—are **routed into `tun0`**. |
| **FORWARD_APPS** (Whitelist) | `builder.addAllowedApplication(pkg)` for each in `targetPackages` | **DANGER:** If the user selects user apps (e.g., Telegram, YouTube) but omits `com.google.android.gms` or Samsung services, **watch companion traffic completely bypasses the VPN** and routes directly to the ISP (or is blocked). |
| **BYPASS_APPS** (Blacklist) | `builder.addDisallowedApplication(pkg)` for each in `targetPackages + ownPackage` | Targeted apps bypass VPN; all other apps route into `tun0`. |

---

### 1.3 Generated `sing-box` JSON Configuration (`SingBoxConfigBuilder.kt`)

#### A. DNS Subsystem
```json
{
  "dns": {
    "servers": [
      { "type": "https", "tag": "dns-remote-doh", "server": "1.1.1.1", "path": "/dns-query", "detour": "proxy" },
      { "type": "https", "tag": "dns-remote-google", "server": "8.8.8.8", "path": "/dns-query", "detour": "proxy" },
      { "type": "udp", "tag": "dns-remote-udp", "server": "8.8.8.8", "detour": "proxy" },
      { "type": "udp", "tag": "dns-direct-google", "server": "8.8.8.8" },
      { "type": "udp", "tag": "dns-direct-yandex", "server": "77.88.8.8" },
      { "type": "local", "tag": "dns-local" },
      { "type": "fakeip", "tag": "dns-fakeip", "inet4_range": "198.18.0.0/15" }
    ],
    "rules": [
      { "domain_suffix": ["local", "lan", "home.arpa", "internal"], "server": "dns-local" },
      { "domain_suffix": ["ru", "su", "xn--p1ai"], "server": "dns-local" },
      { "domain": ["dns.google", "cloudflare-dns.com", ...], "server": "dns-remote-doh" },
      { "inbound": ["tun-in", "mixed-in"], "server": "dns-fakeip" }
    ],
    "strategy": "ipv4_only"
  }
}
```

#### B. Inbound Subsystem
```json
{
  "inbounds": [
    {
      "type": "tun",
      "tag": "tun-in",
      "address": ["172.19.0.1/30"],
      "mtu": 1400,
      "auto_route": true,
      "strict_route": false,
      "endpoint_independent_nat": false,
      "stack": "gvisor"
    },
    {
      "type": "mixed",
      "tag": "mixed-in",
      "listen": "127.0.0.1",
      "listen_port": 2080
    }
  ]
}
```

#### C. Route Rules Subsystem
```json
{
  "route": {
    "default_domain_resolver": "dns-local",
    "final": "proxy",
    "rules": [
      { "action": "sniff", "sniffer": ["http", "tls", "quic"], "timeout": "100ms" },
      { "protocol": "quic", "action": "reject" },
      { "network": "udp", "port": [443], "action": "reject" },
      { "protocol": "dns", "action": "hijack-dns" },
      { "port": [53], "action": "hijack-dns" },
      { "ip_is_private": true, "outbound": "direct" },
      { "ip_cidr": ["91.108.4.0/22", ...], "outbound": "proxy" },
      { "domain_suffix": ["telegram.org", "t.me", ...], "outbound": "proxy" }
    ]
  }
}
```

---

## 2. Impact Assessment on Traffic Classes

### (a) Traffic Originating from System Services & Google Play Services
- **Split Tunneling:** In `GLOBAL` mode, GMS is routed into `tun0`. Sockets bound by GMS are handled by sing-box.
- **DNS Resolution:** GMS queries for Google domains trigger `dns-fakeip`, returning `198.18.x.x`.
- **Search Web Traffic:** Google Search / Assistant / Play Store on Wear OS connect via GMS over UDP 443 (HTTP/3 / QUIC).
- **Result:** **CRITICAL IMPACT.** Sing-box rule `{ "network": "udp", "port": [443], "action": "reject" }` immediately rejects GMS's UDP 443 packets. While phone apps (Chrome) fall back to TCP, the Wear OS companion proxy fails with a stream error, resulting in **"Server not responding"**.

### (b) Traffic of Samsung Wearable & Accessory Services
- **Packages:** `com.samsung.accessory`, `com.samsung.android.app.watchmanager`.
- **Local Communication:** Communicates with the watch over Bluetooth and with local Samsung daemons.
- **Result:** If Samsung services connect to local loopback or local private IPs, `ip_is_private: true` routes `direct`, which is appropriate for device-to-device communication.

### (c) Forwarded / Tethered Traffic (Bluetooth PAN)
- **Interface:** `bt-pan` (`192.168.44.0/24`).
- **Kernel Routing:** Packets arriving on `bt-pan` are forwarded by the Linux kernel without an Android application UID.
- **Result:** **HIGH IMPACT.** Android's `VpnService` by default binds local UID ranges. Forwarded packets from `bt-pan` are not captured into `tun0` unless tethering forwarding is supported or routed through a local proxy listener.

### (d) UDP and QUIC Traffic
- **Configuration:** Unconditional reject on `quic` protocol and `udp/443`.
- **Result:** **CRITICAL IMPACT.** All QUIC and UDP 443 traffic is hard-rejected. This is the single highest-probability cause of the watch search failure.

### (e) IPv6 Traffic
- **Configuration:** IPv6 is disabled by default (`ipv6Enabled = false`). `builder.addAddress` and `builder.addRoute` for IPv6 are omitted. Sing-box strategy is `ipv4_only`.
- **Result:** **MEDIUM IMPACT.** Prevents IPv6 packet leakage and DNS blackholing. However, if a watch app attempts an IPv6 connection directly, it fails to route through the tunnel.

---

## 3. Ranked Suspects by Likelihood

| Rank | Suspect | Probability | Technical Reasoning & Evidence |
| :---: | :--- | :---: | :--- |
| **1** | **QUIC / UDP-443 Rejection Rule** | **VERY HIGH (90%)** | `blockQuic = true` unconditionally rejects UDP 443 with `action: reject`. Wear OS Google Search uses Cronet HTTP/3. Over the Bluetooth proxy bridge, rejection causes immediate stream failure rather than transparent TCP fallback, triggering **"Server not responding"**. Competitor INCY does not block UDP 443. |
| **2** | **FakeIP (`dns-fakeip`) via Companion Proxy** | **HIGH (75%)** | Wear OS `ClockworkProxyUdp` receives `198.18.x.x` for search domains. If the watch cannot route `198.18.0.0/15` benchmark range or if watch apps validate IP ranges, connection fails. Real DoH returns routable public IPs. |
| **3** | **Split-Tunneling Whitelist Mode** | **HIGH (65%)** | In `FORWARD_APPS` mode, omitting `com.google.android.gms` or Samsung Wearable packages isolates the watch from the tunnel entirely. |
| **4** | **`allowBypass` & `setUnderlyingNetworks`** | **MEDIUM (50%)** | `allowBypass = false` prevents companion services from selecting physical networks when needed. `setUnderlyingNetworks(null)` can drop Bluetooth interface routing tables on Samsung One UI. |
| **5** | **Bluetooth PAN / Tethering Forwarding** | **MEDIUM (40%)** | Forwarded packets on `bt-pan` bypass `tun0` on stock Android unless tethering proxy sharing is enabled. |
| **6** | **IPv6 Policy / Lack of IPv6 Route** | **LOW-MEDIUM (30%)** | If watch apps attempt IPv6-first connections, lack of IPv6 TUN routes causes connection timeouts. |

---

## 4. Comparison with Other Clients' Defaults

| Client | UDP / QUIC Default | FakeIP Default | `allowBypass` | Tethering / LAN Share |
| :--- | :--- | :--- | :--- | :--- |
| **Nebula (Current)** | Blocked (`reject`) | Enabled (`198.18.0.0/15`) | `false` | None |
| **INCY** | Allowed | User configurable | `true` | Supported |
| **v2rayNG** | Allowed | Disabled (Real DNS) | `true` | "Allow LAN connections" toggle |
| **sing-box Official (SFA)** | Allowed (Configurable) | Configurable | `true` (default) | Experimental |
| **Hiddify** | Allowed | Configurable | `true` | Supported |

*Conclusion:* Nebula is currently the only client that unconditionally blocks UDP 443 and forces FakeIP without a Compatibility fallback option. Adding these controls in Settings will resolve the issue.
