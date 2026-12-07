# Nebula Android VPN & Latency Regression — Root Cause Findings (G2)

## 1. Executive Summary & Bisect Result

End-to-end harness runs on Windows + Android API 34 emulator (`emulator-5554`), combined with bytecode inspection (`dexdump` of `release/nebula-universal-release.apk` vs `release/app-x86_64-release.apk`) and full git diff audit from `52262dd` (Nov 16, 2026) through Watch/Customization (`PREV_20NOV`, Nov 20) and Redesign `R1–R8` (`HEAD_27NOV`, Nov 27), establish **multiple cooperating defects** rather than a single broken flag:

| Build Tested | Harness Mode | Core Data Path (`203.0.113.10`) | Latency +200ms Sensitivity | Stress Cycles | Notes |
|---|---|---|---|---|---|
| `PREV_20NOV` (`release/nebula-universal-release.apk`, before R1–R8) | Fresh (`5` & `20` cycles) | **PASS** (`200 OK`) | **PASS** (`36ms` -> `248ms` off; `40ms` -> `215ms` on; `Timeout`) | **5/5** (`prev_20nov_bisect`), **FAIL 5/20 at Cycle 6** (`prev_20nov_20cycles`: `disc=False (Waiting)`) | Connect/disconnect mutex race already present before R1–R8; R4 later removed `TCP/TLS/HTTP` chips from `ServersScreen`. |
| `HEAD_27NOV` (`release/app-x86_64-release.apk`, after R1–R8) | Fresh + Matrix (`20261128_170440_head_matrix_v3`) | **PASS** across Shadowsocks IP/Hostname, `VLESS+WS+TLS`, `Trojan+TLS`, Dual-Stack DNS (`A`-first on ULA Wi-Fi) | **PASS** on emulator (`36ms`/`90ms`/`263ms` off; `27ms`/`55ms`/`220ms` on; `Err`) | **FAIL** at Cycle 11 (`10/20`, `head_fresh`), Cycle 10 (`9/20`, `head_fresh_v2`), Cycle 4 (`3/5`, `head_upgrade_v3`) | Real-phone dual-stack IPv6-first DNS, fast relay/middlebox `1–3 ms` TCP SYN-ACK, and R4 UI regressions explain why real hardware fails even when synthetic emulator SS succeeds. |

**Milestone Origin Split:**
- **Pre-existing (`<= 52262dd`, still failing on `PREV_20NOV` & `HEAD_27NOV`):** `ProxyVpnService` `vpnMutex` 1500ms timeout + async `teardownScope` race + catching `CancellationException` as `Error`; `LibboxCore.localDNSTransport.lookup` ignoring `network` (`ip4`/`ip6`) and `VALIDATED` checks; silent `protect(fd) == false`; `DefaultLatencyProbe.HTTP_GET` ignoring `profile` (`cp.cloudflare.com` direct); `PingTester` / `DefaultLatencyProbe` wall-clock `.coerceAtLeast(1L)` raw TCP ping; `SingBoxJsonParser`/`XrayJsonParser` Shadowsocks `"method:password"` secret format; `AppModule` `.fallbackToDestructiveMigration()`.
- **Watch (`WC1–WC5`, present in `PREV_20NOV` and `HEAD_27NOV`):** `SettingsDataStore` flipped `blockQuic` default (`true -> false`), added `allowBypass` (default `true`), `bindUnderlyingNetworks` (default `true`), `protectWearable` (default `true`), `ipv6Mode` (`"OFF"`), and `SingBoxConfigBuilder` added `exemptWearableQuic` (`package_name` -> `proxy` before user/domain rules when `blockQuic == true`).
- **Redesign (`R1–R8`, delta from `PREV_20NOV` to `HEAD_27NOV`):** `ServersScreen` removed the `TCP`/`TLS`/`HTTP` `ProbeMethod` filter chips and changed `"Timeout"` to `"Err"`, leaving `ServersViewModel._probeMethod` permanently pinned to `ProbeMethod.TCP_HANDSHAKE` and ignoring `SettingsRepository.pingMode`; `HomeViewModel` stopped observing profile `lastPingMs` mutations when `selectedProfileId` stays unchanged; `LibboxCore` moved `Libbox.setup()` to async `setupJob` (`start()` awaits `setupJob.join()`, `reloadConfig()` did not); `TorEngine` / `onionmasq.aar` removed from `:app`; `MainActivity` added `nebula://set?demo=true` without a `BuildConfig.DEBUG` guard.

---

## 2. Confirmed Root Causes & Evidence

### A. Server Latency Symptom (`1, 2, 3 ms`, even with VPN OFF) — H1 + H2
1. **Raw TCP SYN-ACK only + `.coerceAtLeast(1L)` (`LatencyTester.kt`, `PingTester.kt`, `ToolsViewModel.kt`):**
   - `DefaultLatencyProbe.probe` (`core/.../LatencyTester.kt:62-70`), `PingTester.pingTcp` (`core/.../PingTester.kt:24-36`), and `ToolsViewModel.batchPingAll` (`app/.../ToolsViewModel.kt:283-309`) only perform raw TCP `Socket().connect()` using wall-clock `System.currentTimeMillis()`.
   - When a node uses a domestic/CDN relay, ISP middlebox/DPI responder, local forwarder, or resolves to loopback/private/local placeholder (`127.0.0.1` for blank host, local proxy port), TCP SYN-ACK completes in `0–3 ms` and `.coerceAtLeast(1L)` clamps `0 ms -> 1 ms` (yielding `1, 2, 3 ms` with VPN OFF and ON alike) even when TLS/proxy handshakes fail or take >80 ms.
2. **R4 Removal of `ProbeMethod` Selector + Ignored `pingMode` (`ServersViewModel.kt`, `ServersScreen.kt`, `HomeViewModel.kt`):**
   - Diff against `52262dd` (`ServersScreen.kt` & `ServersViewModel.kt`) shows R4 deleted the `TCP` / `TLS` / `HTTP` probe chips from `ServersScreen`, hardcoding `ServersViewModel._probeMethod = ProbeMethod.TCP_HANDSHAKE` and ignoring `SettingsRepository.pingMode` (`"TCP"` vs `"HTTP"` configurable in `SettingsScreen.kt`). `HomeViewModel.pingActiveServer()` similarly hardcodes `pingTester.pingTcp(...)`.
3. **`HTTP_GET` Ignores Profile (`LatencyTester.kt:92-111`, `PingTester.kt:42-64`):**
   - `DefaultLatencyProbe.HTTP_GET` requests `https://cp.cloudflare.com/generate_204` directly without configuring or routing through `profile` (`profile.server`, `profile.port`), so it never measures proxy-chain RTT. In `GLOBAL` VPN mode (`ownPackageName` disallowed from `tun0`), direct sockets bypass the tunnel completely.
4. **No Non-VPN Network Binding + No Invalid-Address Guard + Stale Home Sync:**
   - Neither `DefaultLatencyProbe` nor `PingTester` resolves hosts with non-VPN `Network.getAllByName` or binds direct reachability sockets via `ConnectivityManager` to `!TRANSPORT_VPN` validated physical networks when VPN is active; in `FORWARD_APPS` (if app is included) TCP connects hit local `tun-in` (`gvisor`) in `1–3 ms`.
   - Zero validation rejecting loopback (`127.0.0.0/8`, `::1`), unspecified (`0.0.0.0`, `::`), link-local (`169.254.0.0/16`), or cached FakeIP (`198.18.0.0/15`).
   - `HomeViewModel` (`init`) only reloads `_realSelectedProfile` when `selectedProfileId` changes, leaving Home's `PING` telemetry stale after `Servers` or `Tools` updates Room `lastPingMs`.

### B. `"Connected"` Status with No Real Traffic Passing — H2 + H3 + H5
1. **Dual-Stack / IPv6 DNS Bug in `LibboxCore.localDNSTransport` (`LibboxCore.kt:584-615`):**
   - `lookup(ctx, network, domain)` ignores `network` (`"ip4"` vs `"ip6"` vs `"ip"`), selects `allNetworks.firstOrNull { !TRANSPORT_VPN && NET_CAPABILITY_INTERNET }` (missing `NET_CAPABILITY_VALIDATED` and `connectivityManager.activeNetwork` preference), calls `physicalNet.getAllByName(domain)`, and returns only `addrs.first()`.
   - On emulator (`wlan0` only has `fec0::` ULA, no global IPv6), Android RFC 6724 ordered `A 10.0.2.2` before `AAAA 2001:db8::99` (`head_matrix_v3` `dns_stub.log`). On real dual-stack phones (Russian LTE carriers / IPv6 Wi-Fi), RFC 6724 puts global `AAAA` IPv6 first while Nebula defaults to `ipv6Mode = "OFF"` (`strategy: "ipv4_only"` in `SingBoxConfigBuilder.kt`), causing `localDNSTransport` to return an IPv6 address for an IPv4-only outbound -> dial failure while `tun0` stays `"Connected"` and zero traffic passes.
2. **`ProxyVpnService` Connect/Disconnect Mutex & Cancellation State Race (`ProxyVpnService.kt`, `LibboxCore.kt`):**
   - Reproduced directly in harness cycles on **both** `PREV_20NOV` (`Cycle 6/20` failed) and `HEAD_27NOV` (`Cycle 11`, `Cycle 10`, `Cycle 4` failed):
     - `stopVpnTunnel()` hits `vpnMutex` 1500ms timeout (`W/ProxyVpnService: vpnMutex acquisition timed out during stop, forcing teardown: Timed out waiting for 1500 ms`), spawns `teardownScope` calling `stopVpnTunnelInternal()` concurrently with a new `ACTION_START`.
     - `startVpnTunnel` catches `CancellationException` as an error (`E/ProxyVpnService: startVpnTunnel error: r0 was cancelled` -> `VpnRepository: updateState -> Error`), and delayed `stopVpnTunnelInternal()` closes the new `tunInterface` and emits `Disconnected` out of order.
     - `LibboxCore.reloadConfig()` does not await `setupJob.join()`.
3. **Silent `protect(fd)` Failure & Main-Looper Callback Risk (`LibboxCore.kt:452-455, 668`):**
   - `autoDetectInterfaceControl(fd)` logs `tunProvider.protect(fd)` boolean without throwing or failing if `false` (leaving upstream proxy sockets vulnerable to routing loops through `tun0`). `registerNetworkCallback` uses the 2-arg overload without a dedicated background `Handler`.
4. **Missing Profile Validation & Config/Parser Hazards (`DefaultConnectionManager`, `ProxyVpnService`, `SingBoxConfigBuilder.kt`, `SingBoxJsonParser.kt`, `XrayJsonParser.kt`):**
   - `DefaultConnectionManager` and `ProxyVpnService` allow `tun0` establishment and `"Connected"` state even when the profile has blank server, invalid port, missing credentials, or placeholder/invalid fields.
   - `SingBoxConfigBuilder.kt:371-382`: when `blockQuic == true`, `exemptWearableQuic` emits `package_name` -> `proxy` BEFORE user/domain direct rules.
   - `SingBoxJsonParser.kt:101` & `XrayJsonParser.kt:281` encode Shadowsocks `encryptedSecret` as `"$method:$password"` rather than raw password expected by `SingBoxConfigBuilder.kt:665`.

### C. Hypotheses Excluded or Bounded (H4, H6, H7)
- **H6 (`Tor / NetworkPolicy`):** **Excluded.** `TorEngine.kt` is deleted from `:app`; `NetworkPolicy.isTorActive` defaults to `false` with zero `setTorActive(true)` calls in `:app` production code (`check_dex` and `Select-String` confirmed).
- **H7 (`DemoModeManager` leak):** **Excluded as main cause, hardened in G3.** `DemoModeManager._isDemoMode` defaults `false` and is not persisted. However, `MainActivity.kt` leaves `nebula://set?demo=true` reachable in release builds without `BuildConfig.DEBUG` guard; will be restricted/isolated and unit-tested.
- **H4 (`Room` / `DataStore` upgrade migration):** Upgrade from `PREV_20NOV` -> `HEAD_27NOV` (`20261128_171435_head_upgrade_v3`) preserved `Harness-Direct-IP` and `onboarding_done`/`selected_profile_id` (`room_profiles_masked.txt`, `settings_datastore_strings.txt`). However, `AppModule.kt` uses `.fallbackToDestructiveMigration()` without pre-migration DB/settings backup, leaving older schema upgrades exposed.
