# Nebula Android VPN & Latency Regression — Physical Phone Test Guide

Use this checklist on your phone (including Galaxy Watch companion / dual-stack mobile or Wi-Fi networks) after installing the fixed release build.

---

## 1. Install Over the Current Build (Non-Destructive Upgrade)

1. Choose the release APK matching your phone ABI (in `release/`):
   - Modern Android phones (`aarch64` / Samsung Galaxy S22–S25 / Pixel 6–9): **`release/app-arm64-v8a-release.apk`**
   - Older 32-bit ARM phones: **`release/app-armeabi-v7a-release.apk`**
   - Universal fallback: **`release/app-universal-release.apk`**
2. Install **without uninstalling** the existing app (`adb install -r release/app-arm64-v8a-release.apk` or tap the APK on your phone and confirm **Update**).
   - Before Room opens `nebula.db`, the app automatically creates a non-destructive pre-migration backup snapshot of `nebula.db` (`-wal`/`-shm`) and `nebula_settings.preferences_pb` under app storage (`files/migration_backups/`).
3. Open **Nebula**:
   - Confirm your existing subscriptions, servers, active server selection, and appearance customization preset/theme/font settings are intact.
   - Confirm there is **no `DEMO` / `ДЕМО` badge** anywhere on Home, Servers, or Settings.

---

## 2. Compare In-App Ping vs `adb shell ping` with VPN OFF

Keep the VPN **Disconnected**:

1. Pick one real server host/IP from your list (do **not** test a subscription info/HWID row).
2. In **Settings → Latency Test Method**:
   - First test with **⚡ TCP Handshake (Recommended)** enabled.
   - Return to **Servers**, tap **Ping All**, and note each real node's latency badge.
   - Then switch **Settings → Latency Test Method** to **🌐 HTTP URL Test (204)**, return to **Servers**, tap **Ping All** again, and note the node-targeted HTTP/TLS response times (for WS/HTTP/TLS servers, Nebula probes your server's TLS/HTTP handshake directly on the physical network rather than bypassing to `cp.cloudflare.com`).
3. Run a ground-truth ICMP or TCP comparison from your PC via ADB against the **same** server host (replace `<SERVER_HOST>` locally on your PC — never paste it into logs or chat):
   ```powershell
   adb shell ping -c 5 <SERVER_HOST>
   ```
4. **Expected result:**
   - Unreachable / offline servers show **`Err`** (or **`--`** on Home), never **`1–3 ms`**.
   - Reachable foreign nodes match ground-truth RTT order of magnitude (e.g. ~35–120 ms rather than artificial `1–3 ms`).
   - *Note:* If an ISP transparent TCP proxy/domestic relay terminates TCP port 443 locally in 1–3 ms, **TCP Handshake** reflects that local hop (`1–3 ms`), whereas switching **Latency Test Method** to **HTTP URL Test (204)** forces a TLS + HTTP/WS exchange with the remote endpoint instead.

---

## 3. Connect and Verify Clean Transition

1. Tap the target real server in **Servers** to select it, switch to **Home**, and tap **Connect**.
2. Confirm:
   - Status moves cleanly **Connecting → Connected** (with system status bar key icon + persistent **Nebula** notification).
   - If using an asymmetric dual-stack carrier (global IPv6 + IPv4 with **IPv6 Tunneling Mode = Disabled (Recommended)**), `localDNSTransport` now filters resolved addresses to `ip4`, preventing IPv6 dial black holes.

---

## 4. Verify Real Tunnel Internet Traffic

With the VPN **Connected**:

1. Open your browser or another app (avoid cached pages):
   - Visit an external IP / reachability check (e.g., `https://api.ipify.org` or `https://cp.cloudflare.com/generate_204`) and confirm the external IP matches your proxy server, not your local carrier/Wi-Fi IP.
   - Open **Home** and verify **DOWN / UP** speed and total byte counters increment while loading pages.
2. Optionally open **Connection Doctor** (**Settings → Connection Doctor**, or tap **Open Doctor** if a degraded banner appears) and run the checks.

---

## 5. Ping with VPN ON

Keep the VPN **Connected**:

1. Switch to **Servers** and run **Ping All** with **TCP Handshake** selected:
   - Nebula binds direct reachability sockets to your underlying non-VPN Wi-Fi/cellular `Network` (`ConnectivityManager`), so latencies stay realistic instead of looping into `tun0` or failing with `1–3 ms`.
2. Switch to **Home** and tap the ping icon on the selected server card with **HTTP URL Test (204)** active in Settings:
   - For the currently connected node in HTTP mode, Nebula sends a real end-to-end HTTP `generate_204` check **through the active local proxy port (`127.0.0.1:2080`)** and updates the selected server latency cleanly.

---

## 6. Disconnect, Repeat & Compatibility Spot-Checks

1. Return to **Home** and tap **Disconnect**:
   - Confirm immediate transition back to **Disconnected** (never stuck on `Waiting` or `Disconnecting`), status bar key icon clears in `< 1s`, and internet reverts to your direct carrier/Wi-Fi IP.
2. Perform 5 rapid **Connect → Disconnect** cycles and one switch between two servers while connected (tapping a second server in **Servers** hot-reloads `sing-box` without leaving leaked `tun` interfaces).
3. Verify your theme customization (presets, colors, dark/AMOLED/light mode, wallpaper, font scale) and compatibility toggles (**UDP & QUIC Policy**, **Wear OS & Companion Protection**, **Allow System Bypass**, **IPv6 Tunneling Mode**) behave normally.

---

## 7. What to Send If Anything Fails

**Never share** raw subscription URLs, server hostnames/IPs, UUIDs, passwords, Reality public keys, or raw unredacted share links (`vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://`, `tuic://`).

Instead, send **only**:
1. **Sanitized In-App Diagnostic Report:**
   - Open **Tools → Stability & Diagnostics → Copy Diagnostic Report** (or **Tools → Export Logs**), which automatically strips URLs/query tokens/UUIDs/passwords/keys and masks public IPs (`x.x.x.x`).
2. Your active test context:
   - Phone model + Android version + network type (Wi-Fi vs 4G/5G dual-stack).
   - Which **Latency Test Method** (`TCP` vs `HTTP 204`) and **IPv6 Tunneling Mode** (`Disabled` / `Enabled` / `Follow Network`) were selected.
   - Whether **Connection Doctor** showed all checks healthy or flagged a specific step.
