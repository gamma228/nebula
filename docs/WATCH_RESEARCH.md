# Wear OS & Samsung Galaxy Watch Internet Architecture & VPN Interaction Research

*Document Date: November 20, 2026*  
*Target Hardware & Platform: Samsung Galaxy Watch 8 (One UI 6 Watch / Wear OS 5) paired via Bluetooth to Samsung Galaxy Handset (Android 14/15)*

---

## 1. Executive Summary

When a Samsung Galaxy Watch without a cellular/LTE subscription is paired with a companion Android phone, it does not have a direct physical connection to the internet when Wi-Fi is disabled on the watch. Instead, all internet traffic is routed through the companion phone over Bluetooth.

Testing has established an undeniable empirical fact:
- **Competitor INCY Active on Phone:** Watch gets working internet through the phone (web searches, Google Assistant queries, weather succeed).
- **Nebula Active on Phone:** Watch cannot complete searches and reports **"Server not responding"** (*"Сервер не отвечает"*).

This proves that the phone's VPN configuration—specifically differences in `VpnService.Builder` parameters and `sing-box` TUN/routing rules—is directly responsible for either dropping, blocking, or failing to translate traffic originating from the watch's companion proxy services.

---

## 2. Wear OS & Galaxy Watch Companion Architecture

### 2.1 The Two Network Communication Channels

Between a Wear OS / Galaxy Watch and an Android host phone, network data flows through two distinct mechanisms:

```
+-------------------------------------------------------------------------------+
|                           SAMSUNG GALAXY WATCH 8                              |
|  +---------------------+   +---------------------+   +---------------------+  |
|  | Google Search / App |   |  Google Assistant   |   | Samsung System Apps |  |
|  +----------+----------+   +----------+----------+   +----------+----------+  |
|             |                         |                         |             |
|             +-------------------------+-------------------------+             |
|                                       |                                       |
|             +-------------------------v-------------------------+             |
|             |         Wear OS Network Subsystem                 |             |
|             |  - ClockworkProxy (TCP Proxy Daemon)             |             |
|             |  - ClockworkProxyUdp (UDP / DNS / TPROXY Handler) |             |
|             +-------------------------+-------------------------+             |
+---------------------------------------|---------------------------------------+
                                        | Bluetooth RFCOMM / BLE L2CAP Channel
+---------------------------------------v---------------------------------------+
|                           SAMSUNG COMPANION PHONE                             |
|  +-------------------------------------------------------------------------+  |
|  | Google Play Services (com.google.android.gms)                           |  |
|  |  - WearableService (com.google.android.gms.wearable)                    |  |
|  |  - Companion Socket / HTTP Proxy Gateway                                |  |
|  +------------------------------------+------------------------------------+  |
|  | Samsung Accessory Framework (com.samsung.accessory)                     |  |
|  |  - Galaxy Wearable Manager (com.samsung.android.app.watchmanager)       |  |
|  +------------------------------------+------------------------------------+  |
|                                       | Outgoing sockets (UID 10xxx)          |
|                                       v                                       |
|  +-------------------------------------------------------------------------+  |
|  | Android Linux Kernel & VpnService Framework (tun0)                       |  |
|  |  - SplitTunnelApplier rules (Allowed/Disallowed UIDs)                   |  |
|  |  - VpnService.Builder (Routes, DNS, allowBypass, Underlying Networks)   |  |
|  +------------------------------------+------------------------------------+  |
|                                       | Native tun0 FD                        |
|                                       v                                       |
|  +-------------------------------------------------------------------------+  |
|  | Nebula Core (sing-box v1.14.4 libbox)                                   |  |
|  |  - tun-in (gVisor stack, FakeIP, MTU)                                   |  |
|  |  - Route Rules:                                                         |  |
|  |      * Sniffing (http, tls, quic)                                       |  |
|  |      * QUIC / UDP 443 Reject: [quic -> reject, udp 443 -> reject]       |  |
|  |      * DNS Hijack: [protocol dns -> hijack, port 53 -> hijack]          |  |
|  |      * Private IP Bypass: [ip_is_private: true -> direct]              |  |
|  |      * Final: proxy outbound                                            |  |
|  +-------------------------------------------------------------------------+  |
+-------------------------------------------------------------------------------+
```

#### Channel A: Google Play Services Wearable Companion Proxy (Primary Path for Web Search)
- **Official Documentation Source:** Android Developers - *Connect Wearable to Network* (`developer.android.com/training/wearables/data-layer/network-access`)
- **Mechanism:** Wear OS apps (including Google Search, Chromium/Cronet-based search widgets, and Assistant) utilize standard socket APIs (`HttpURLConnection`, `OkHttp`, `Cronet`). When the watch detects that only Bluetooth is connected, the OS routes socket connections through local internal daemons (`ClockworkProxy` and `ClockworkProxyUdp`).
- **Data Transfer:** Data is multiplexed over Bluetooth RFCOMM to the phone's Google Play Services (`com.google.android.gms.wearable.service.WearableService`).
- **Phone Socket Origin:** On the phone, `com.google.android.gms` receives the payload and **originates outgoing TCP or UDP sockets on the phone's network interfaces**.
- **UID Identification:** Sockets created by this proxy run under the UID of Google Play Services (typically UID `10xxx`, shared across GMS processes).

#### Channel B: Bluetooth PAN (Personal Area Network) / Tethering
- **Official Documentation Source:** Android Open Source Project - *Bluetooth PAN & Network Tethering* (`source.android.com/docs/core/connect/bluetooth`)
- **Mechanism:** Certain Samsung ecosystem features (direct socket transfers, Samsung Health raw telemetry sync, or sideloaded apps making raw socket calls) establish a Bluetooth PAN interface (`bt-pan` or `pan0`).
- **Subnet:** The phone serves as the gateway (`192.168.44.1/24`), assigning the watch a private IP (`192.168.44.x`).
- **Kernel Routing:** Packets arriving on `bt-pan` are IP packets forwarded by the Linux kernel. They do **not** carry an Android application UID; their UID in `xt_qtaguid` is 0 (kernel / forwarded).

---

## 3. How Android VpnService Interacts with Watch Traffic

### 3.1 App-Level Forwarding (Channel A)
Because Channel A originates from `com.google.android.gms` on the phone, Android treats these packets as locally generated application traffic.
- If the VPN is in **GLOBAL** mode with `builder.addDisallowedApplication("app.nebula.vpn")`, GMS traffic **enters `tun0`** and is delivered to `sing-box`.
- If the VPN is in **FORWARD_APPS** (Whitelist) mode and `com.google.android.gms` or Samsung services are omitted, GMS traffic **bypasses the VPN** and is sent to the physical interface (or blocked by the firewall).

### 3.2 Forwarded IP-Level Traffic (Channel B)
When packets arrive from `bt-pan`:
- Standard Android `VpnService` implementations add routes for `0.0.0.0/0`.
- However, Android's `netd` (network daemon) applies `ip rule` entries:
  - Local applications match `from all fwmark ... lookup <vpn_netid>`.
  - Tethered interfaces (`bt-pan`, `ap0`, `rndis0`) have dedicated `tether_ctrl` routing chains.
  - By default on stock Android, tethered traffic is **not** routed into `tun0` unless tethering forwarding is explicitly handled or local proxy listeners are established.

---

## 4. Why Does the Watch Fail on Nebula but Work on INCY?

### 4.1 Root Cause Hypothesis 1: The QUIC / UDP 443 Reject Rule
- **Nebula Configuration:**
  ```json
  { "protocol": "quic", "action": "reject" },
  { "network": "udp", "port": [443], "action": "reject" }
  ```
- **The Problem:** Wear OS Google Search uses Cronet with HTTP/3 over QUIC (UDP 443) to communicate with Google search endpoints (`www.google.com`, `assistant.google.com`).
- On a phone browser, when UDP 443 is rejected, the browser's Happy Eyeballs / fallback logic quickly retries over TCP (HTTP/2).
- On Wear OS: The connection is multiplexed through the `ClockworkProxyUdp` bridge over Bluetooth RFCOMM. When GMS on the phone receives a socket rejection (`ECONNREFUSED` or ICMP Port Unreachable from sing-box), the proxy bridge transmits a stream error back to the watch. The Wear OS search client does not perform a graceful TCP fallback over the proxy bridge, timing out with **"Server not responding"**.
- **Competitor INCY:** INCY does not block UDP 443 by default; UDP packets are tunneled through the proxy outbound to Google servers without rejection.

### 4.2 Root Cause Hypothesis 2: FakeIP (`dns-fakeip`) with Bluetooth Companion Proxy
- **Nebula Configuration:**
  Nebula enables FakeIP by default (`198.18.0.0/15`).
- **The Problem:** When `ClockworkProxyUdp` forwards a DNS lookup for `google.com`, sing-box intercepts port 53 and responds with FakeIP `198.18.x.x`.
- If the watch caches `198.18.x.x` and attempts direct socket communication, or if the watch's internal IP validation rejects benchmark address ranges (`198.18.0.0/15` is officially reserved for network benchmarks under RFC 2544), connectivity fails.
- In contrast, real remote DoH resolvers (or direct DNS fallbacks) return legitimate public IP addresses.

### 4.3 Root Cause Hypothesis 3: `ip_is_private: true -> direct`
- **Nebula Configuration:**
  ```json
  { "ip_is_private": true, "outbound": "direct" }
  ```
- **The Problem:** If the watch communicates with the phone using local gateway addresses (`192.168.44.1`, `127.0.0.1`, or local Bluetooth subnet addresses), sing-box sends this traffic `direct` to the physical cellular/Wi-Fi interface instead of handling it.

### 4.4 Root Cause Hypothesis 4: `VpnService.Builder.allowBypass` & `setUnderlyingNetworks`
- Nebula does not call `builder.allowBypass(true)`. When `allowBypass` is false, system processes attempting to bind to specific underlying networks cannot escape `tun0`.
- Calling `setUnderlyingNetworks(null)` delegates network selection to Android's default network, which can drop Bluetooth PAN route states on Samsung One UI.

---

## 5. Comparative Analysis of Open-Source Android Clients

| Feature / Setting | Nebula (Current) | INCY / v2rayNG / Hiddify | Recommendation for Nebula |
| :--- | :--- | :--- | :--- |
| **QUIC / UDP 443** | Blocked (`action: reject`) | Allowed or optional user toggle | Configurable toggle (`block_quic`), default off or smart bypass for system UIDs |
| **FakeIP (`dns-fakeip`)** | Enabled (`198.18.0.0/15`) | Configurable / Real DNS preferred | Allow user to disable FakeIP or use Real DoH |
| **`allowBypass`** | Not called (`false`) | `allowBypass(true)` in many clients | Add `allowBypass(true)` option |
| **Underlying Networks** | `setUnderlyingNetworks(null)` | `setUnderlyingNetworks(null)` or dynamic | Provide option to follow default or unset |
| **Split-Tunneling Defaults** | Disallow own package only | Disallow own package; system apps protected | Explicit warning and auto-inclusion for GMS/Wearable packages |
| **LAN / Tether Sharing** | No LAN listener | Optional SOCKS5/HTTP LAN listener | Add authenticated local proxy sharing for tethered devices |

---

## 6. References & Documentation Sources

1. **Google Wear OS Developer Guide:** *Networking on Wear OS*  
   `https://developer.android.com/training/wearables/data-layer/network-access` (Retrieved Nov 2026).
2. **Android VpnService Reference:** *VpnService.Builder Class Documentation*  
   `https://developer.android.com/reference/android/net/VpnService.Builder` (Retrieved Nov 2026).
3. **Android Bluetooth Architecture:** *Bluetooth PAN and Tethering Implementation*  
   `https://source.android.com/docs/core/connect/bluetooth` (Retrieved Nov 2026).
4. **sing-box Documentation:** *TUN Inbound & DNS Configuration Reference*  
   `https://sing-box.sagernet.org/configuration/inbound/tun/` (Retrieved Nov 2026).
5. **INCY & v2rayNG Public Client Specifications:** *Network Options & Per-App Proxy Behavior*  
   Public documentation and user guides for v2rayNG and INCY platforms (Retrieved Nov 2026).
