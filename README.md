# Nebula v2.0.0 — Cross-Platform Proxy & VPN Client (Android & Windows)

**Nebula** is an open-source, high-performance, privacy-first proxy and VPN client for **Android** and **Windows**, built in **100% Kotlin** with **Jetpack Compose**, **Compose Multiplatform**, and the official [sing-box](https://github.com/SagerNet/sing-box) (`libbox` v1.14.4) core.

Designed for speed, stability, and full user control, Nebula v2.0.0 delivers a ground-up **Android Material 3 redesign**, a **WCAG AA-audited Windows Desktop 2.0.0 client** with **Subscription Groups**, **Theme Engine V2**, leak-hardened routing, and **zero telemetry**.

---

## Downloads (`v2.0.0`)

Download signed installers and APKs from the [GitHub Releases (`v2.0.0`)](https://github.com/gamma228/nebula/releases/tag/v2.0.0) page:

### Android (8.0+ / API 26–35)
| Artifact | ABI / Purpose | Notes |
|---|---|---|
| `app-arm64-v8a-release.apk` | 64-bit ARM (`arm64-v8a`) | **Recommended** for modern Android phones & tablets |
| `app-armeabi-v7a-release.apk` | 32-bit ARM (`armeabi-v7a`) | Legacy 32-bit ARM devices |
| `app-x86_64-release.apk` | 64-bit x86 (`x86_64`) | Android emulators & x86_64 devices |
| `app-universal-release.apk` | Universal multi-ABI | All ABIs bundled in one APK |

### Windows (10 1809+ / 11 x64)
| Artifact | Type | Notes |
|---|---|---|
| `Nebula-Setup-2.0.0.exe` | Inno Setup Installer | **Recommended** interactive installer (bundled JRE + `sing-box.exe` + `wintun.dll`) |
| `Nebula-Portable-2.0.0.zip` | Portable ZIP Archive | Extract anywhere and run `Nebula.exe` |
| `Nebula-2.0.0.msi` | Windows MSI Package | Standard Windows Installer package |
| `Nebula-2.0.0.exe` | Standalone EXE Installer | Self-contained executable installer |

### Checksum Verification (`SHA256SUMS-v2.0.0.txt`)
```powershell
# Windows PowerShell
Get-FileHash .\Nebula-Setup-2.0.0.exe -Algorithm SHA256
```
```bash
# Linux / macOS / Git Bash
sha256sum -c SHA256SUMS-v2.0.0.txt
```

---

## What's New in v2.0.0

- **Complete Android UI & Architecture Redesign:** Built around three original design directions (**Aurora Glass**, **Clean Mono**, **Soft Material**), a unified 4 dp design system (`DESIGN_SYSTEM.md`), animated Android 12+ SplashScreen, edge-to-edge layouts, predictive back navigation, and tablet/foldable two-pane layouts with `NavigationRail`.
- **Theme Engine V2 & `.nebulatheme` Packs:** Full HSV/HEX color picker, tonal palette generation, automatic **WCAG AA Contrast Guard** (4.5:1 text / 3.0:1 UI), 15+ built-in presets, custom wallpapers with adaptive scrim & lite mode, bundled variable fonts (`Inter` + `JetBrains Mono` with Cyrillic/Latin support) plus local `.ttf`/`.otf` font import, customizable Home modules & Connect Hero styles, custom navigation bar/tab order, 10-second safety revert banner, and startup crash-loop recovery.
- **Tor Completely Removed from Android:** Streamlined single-engine Android architecture dedicated to **sing-box v1.14.4** (`libbox.aar`) with non-destructive Room v2 → v3 database migration (`migration_backups/`) and zero Tor UI/dependencies.
- **Windows Desktop v2.0.0 Overhaul:**
  - **WCAG AA Dark, AMOLED, and Light Themes** with fixed contrast across all controls and a 4-tab Settings Hub.
  - **Collapsible Subscription Groups:** Grouped servers per subscription (e.g. multiple VPN providers cleanly separated), per-group **Refresh Subscription**, **Batch Ping**, **Edit Name/URL**, **Delete Group**, and automatic legacy manual-server group migration.
  - **System Tray Sanitizer & Quick Switching:** Strips unsupported emoji/flags from Win32 native tray fonts (`TrayTextSanitizer`) and displays clean active/inactive server labels without tofu (`□□□□`) boxes.
  - **Desktop Productivity:** 2-column Home dashboard with Live Exit IP & HTTP 204 Check, Session Uptime, Fastest-Node auto-pick, **Floating Mini-Mode HUD**, **Global Hotkeys** (`Ctrl+Shift+V` connect/disconnect, `Ctrl+Shift+N` cycle fastest node), **LAN Sharing** with DPAPI-encrypted proxy credentials, and encrypted `.nebulabackup` export/import.
- **Live Tunnel Reliability & Security Hardening:**
  - Serialized VPN service command channel eliminating reconnect/disconnect race conditions and `/dev/tun` FD leaks (`ZERO_TUN_FDS_LEAKED`).
  - Non-VPN bound network latency testing (`TCP` handshake & `HTTP GET` probes with FakeIP/loopback guards).
  - SSRF protection (`HttpFetchGuard`), YAML alias-bomb limits, AES-GCM/Keystore & Windows DPAPI encryption for sensitive outbound keys/passwords, and live hot-reload on settings/routing changes.

---

## Key Features

### Core Networking & Protocols (`sing-box` v1.14.4)
- **Protocols:** **VLESS** (XTLS-Reality, XTLS-Vision, uTLS), **VMess**, **Trojan**, **Shadowsocks** (AEAD / 2022), **Hysteria 2** (with Salamander obfuscation & bandwidth hints), **TUIC v5**, **WireGuard** (sing-box v1.14 `endpoints`), **SOCKS5**, **HTTP/HTTPS**, Direct, and Block outbounds.
- **Transports & TLS:** TCP, WebSocket (with custom `Host` headers), gRPC, HTTPUpgrade, XHTTP, configurable TLS Fragmentation, and `AutoSelectMode` (`Single` / `URL-Test` / `Fallback`).
- **Android Core:** Official gomobile `libbox.aar` with `VpnService.Builder` `openTun` hand-off, Always-On VPN support, persistent notification, `VpnTileService` Quick Settings tile, and **Home Screen Widget** (`NebulaVpnWidgetProvider`).
- **Windows Core:** Bundled `sing-box.exe` (SHA-256 verified via `SingBoxBinaryVerifier`) + `wintun.dll` kernel TUN driver and unprivileged WinINET System Proxy mode with crash-safe registry backup (`system_proxy_state.json`).

### Subscriptions, Import & Grouping
- **Share Links & Deep Links:** `vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://` / `hysteria2://`, `tuic://`, `wireguard://`, `wg://`, `socks5://`, plus `happ://`, `v2rayng://`, `clash://`, and `sub://` subscription URL parsing.
- **Formats:** Base64 subscription lists, sing-box JSON, Xray/V2Ray JSON, SIP008 Shadowsocks JSON, and Clash/Mihomo YAML.
- **Android Import:** Offline QR scanner (CameraX + ZXing), clipboard paste, `.json`/`.yaml`/`.txt` file import, and WorkManager background sync (`SubscriptionSyncWorker`).
- **Windows Grouping:** Multi-subscription grouping with collapsible headers, server search, latency color badges, and per-group update/ping actions.

### Routing, DNS & Split Tunneling
- **Smart Rule Engine:** Interactive rules priority list, `SmartRuleParser` (auto-classifies domains, suffixes, IPv4 CIDRs, process names), `RuleConflictDetector`, and live Route Trace Simulator.
- **GeoSite / GeoIP Rule-Sets:** Built-in 1-tap `SagerNet/sing-geosite` and `SagerNet/sing-geoip` presets plus custom censorship bypass rules (`Russia Direct`, `AdBlock`, `QUIC UDP 443 Reject`, Telegram DC CIDRs).
- **Split Tunneling:** Per-app Global / Bypass / Forward on Android; per-process (`process_name` / `process_path`) with running-process picker on Windows.
- **DNS Leak Protection:** DNS hijacking on port 53, remote DoH (`dns-remote` through proxy detour), `ipv4_only` / `prefer_ipv4` / `prefer_ipv6` / `ipv6_only` DNS strategies, and local `dns-direct` handling.

### Diagnostics, Monitoring & Security
- **Connection Doctor:** Multi-stage checks (Core integrity, Config syntax, Local DNS, Gateway, Remote server handshake, TUN interface, Telegram/YouTube/Cloudflare 204 end-to-end probes) + one-tap redacted diagnostics export.
- **Live Connections Inspector & Logs:** Real-time authenticated Clash API (`/connections`, `/traffic`) viewer with active socket termination and bounded `ArrayDeque` log stream.
- **Zero Surveillance:** Zero analytics, telemetry, ads, or Google Play Services dependencies.
- **On-Device Encryption & Protection:**
  - Android Keystore AES-GCM (`SecretBox`), encrypted Room/DataStore secrets, `FLAG_SECURE`, Biometric lock, Panic Wipe, `android:usesCleartextTraffic="false"`, and R8 release minification.
  - Windows DPAPI encryption (`%APPDATA%\Nebula\`), owner-only ACLs on runtime configs, single-instance guard, and encrypted `.nebulabackup` backup/restore.
- **5-Locale Parity:** **English** (`en`), **Russian** (`ru`), **Ukrainian** (`uk`), **Simplified Chinese** (`zh-CN`), and **German** (`de`), enforced by automated parity unit tests.

---

## Architecture

```
nebula/
 ├── :core                   Pure Kotlin JVM module (shared between Android & Desktop)
 │    ├── model              ProxyProfile, RoutingRule, SubscriptionItem, ConnectionState
 │    ├── parser             LinkParser, ClashYamlParser, SingBoxJsonParser, HttpFetchGuard
 │    ├── builder            SingBoxConfigBuilder (sing-box 1.14.x schema)
 │    ├── clash              ClashApiClient (Bearer-authenticated /connections & /proxies)
 │    ├── proxy              LatencyTester, PingTester, ProxyProfileValidator, NetworkEnvironment
 │    ├── routing            SmartRuleParser, RuleConflictDetector
 │    ├── storage            DesktopStorageRepository, BackupManager
 │    ├── theme              ThemeConfig (V2), ContrastGuard, ThemePackageEngine
 │    └── windows            WindowsCoreController, WindowsSystemProxy, SingBoxBinaryVerifier
 │
 ├── :app                    Android application (Jetpack Compose, Material 3, Hilt, Room v3)
 │    ├── core/proxy         LibboxCore (libbox.aar), AndroidNetworkEnvironment
 │    ├── vpn                ProxyVpnService, VpnTileService, NebulaVpnWidgetProvider, Workers
 │    ├── data               Room entities/DAOs, DatabaseBackupHelper, Keystore SecretBox DataStore
 │    └── ui                 Home, Servers, Routing, Tools/Doctor, Appearance Hub, Settings
 │
 ├── :desktop                Windows Desktop client (Compose Multiplatform + Skiko + JNA)
 │    ├── state              DesktopAppState, Subscription groups & auto-select management
 │    ├── tray               DesktopSystemTray, TrayTextSanitizer
 │    ├── hotkey             WindowsGlobalHotkeys (Ctrl+Shift+V / Ctrl+Shift+N)
 │    └── ui                 Home (2-col & Mini HUD), Servers (grouped), Routing, Tools, Settings
 │
 └── packaging/windows/      Inno Setup installer script & Windows branding assets
```

---

## Building from Source

### Prerequisites
- **JDK 17** (e.g. Eclipse Temurin 17).
- **Android SDK** (API 35, Build Tools `35.0.0`, NDK `28.0.13004108`) for `:app`.
- **Inno Setup 6** (optional, for compiling `Nebula-Setup-2.0.0.exe` via `packaging/windows/nebula_installer.iss`).

Create `local.properties` in the repository root for Android builds:
```properties
sdk.dir=C:/Users/<User>/AppData/Local/Android/Sdk
ndk.dir=C:/Users/<User>/AppData/Local/Android/Sdk/ndk/28.0.13004108
```

### Run All Unit Tests (`:core`, `:desktop`, `:app`)
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17"
.\gradlew.bat :core:test :desktop:test :app:testDebugUnitTest
```

### Build Android APKs
```powershell
# Debug APK
.\gradlew.bat :app:assembleDebug

# Signed Release APKs (configure nebula.release.* in local.properties or env vars)
.\gradlew.bat :app:assembleRelease
```
Release outputs are generated under `app/build/outputs/apk/release/` (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal`).

### Run & Package Windows Desktop Client
```powershell
# Run Desktop client directly
.\gradlew.bat :desktop:run

# Package EXE / MSI / Portable distributables
.\gradlew.bat :desktop:packageReleaseExe
.\gradlew.bat :desktop:packageReleaseMsi
.\gradlew.bat :desktop:createReleaseDistributable
```

#### Windows SmartScreen & Antivirus Notes
Release installers do not yet carry a commercial Authenticode signature, so Windows Defender SmartScreen may display an *"Unknown Publisher"* prompt on first launch (**More info -> Run anyway**). Heuristic antivirus scanners may also inspect `sing-box.exe` / `wintun.dll`; you can verify binary integrity against `SHA256SUMS-v2.0.0.txt` and `SingBoxBinaryVerifier.kt`.

---

## Documentation & Verification

- [CHANGELOG.md](CHANGELOG.md) — Release history and detailed v2.0.0 changelog.
- [PROGRESS.md](PROGRESS.md) — Phase-by-phase engineering and audit log.
- [VERIFICATION.md](VERIFICATION.md) — Real command outputs, emulator E2E harness logs, and APK verification results.
- [SECURITY.md](SECURITY.md) — Security model, threat protections, and vulnerability disclosure.
- [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) — Material 3 token system, WCAG AA contrast rules, typography, and motion budgets.

---

## License

Nebula is licensed under the **GNU General Public License v3.0 (GPL-3.0)** due to the inclusion of [sing-box](https://github.com/SagerNet/sing-box) / `libbox`.  
See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full license texts and third-party attributions (including bundled OFL-1.1 fonts).
