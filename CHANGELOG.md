# Nebula Changelog

All notable changes to the Nebula Android & Windows Proxy / VPN client are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.0.0] - 2026-12-13

### Added
- **Complete Android Material 3 Redesign & Theme Engine V2**:
  - Three original built-in visual directions: **Aurora Glass** (default), **Clean Mono**, and **Soft Material**, plus 15+ theme presets.
  - Full versioned `ThemeConfig` v2 model (`kotlinx.serialization`) with `.nebulatheme` export/import (optional downscaled wallpaper embedding, schema/size validation, preview before apply).
  - HSV/HEX color picker, tonal palette generation, favorite/recent colors, wallpaper eyedropper, and automatic **WCAG AA Contrast Guard** (4.5:1 text / 3.0:1 controls).
  - Customizable Connect Hero styles, Home screen module ordering/visibility/sizes, navigation bar styles & tab ordering, bundled variable fonts (`Inter`, `JetBrains Mono` SIL OFL-1.1) plus local `.ttf`/`.otf` font import, motion budgets, adaptive scrims, lite UI mode, 10-second revert confirmation, and startup crash-loop recovery.
  - Animated Android 12+ SplashScreen, edge-to-edge layout, predictive back gesture support, tablet/foldable `NavigationRail` & two-pane layouts, **Home Screen Widget** (`NebulaVpnWidgetProvider`), and updated **Quick Settings Tile** (`VpnTileService`).
- **Windows Desktop v2.0.0 Redesign & Subscription Groups**:
  - Updated packaged desktop version to `2.0.0` (`Nebula-Setup-2.0.0.exe`, `Nebula-Portable-2.0.0.zip`, `Nebula-2.0.0.msi`, `Nebula-2.0.0.exe`).
  - Redesigned WCAG AA compliant **Dark**, **AMOLED**, and **Light** themes with a 4-tab Settings Hub and dark/light scrollbar fixes.
  - Added collapsible **Subscription Groups** (per-subscription server grouping, Refresh Subscription, Batch Ping, Rename/URL Edit, Delete Group, legacy manual-group migration, and `happ://` / `v2rayng://` / `clash://` / `sub://` link parsing).
  - Added 2-column Home dashboard with Live Exit IP & HTTP 204 Check, uptime timer, fastest-node auto-pick, **Floating Mini-Mode HUD**, **Global Hotkeys** (`Ctrl+Shift+V`, `Ctrl+Shift+N`), **LAN Sharing** with DPAPI-encrypted credentials, and encrypted `.nebulabackup` import/export.
- **Networking, Core (`sing-box` v1.14.4) & Protocols**:
  - Added **WireGuard** (sing-box v1.14 top-level `endpoints`), **SOCKS5**, **HTTP/HTTPS**, and **Hysteria 2 Salamander** obfuscation & bandwidth hints across shared `:core`, `:app`, and `:desktop`.
  - Added **Auto-Select Modes** (`Single`, `URL-Test`, `Fallback`), configurable TLS Fragmentation, GeoSite/GeoIP 1-tap presets (`SagerNet/sing-geosite` / `sing-geoip`), and **Live Connections Inspector** powered by Bearer-authenticated `ClashApiClient`.
  - Non-destructive Room v2 → v3 database migration (`DatabaseBackupHelper` snapshots in `migration_backups/`).
  - Live tunnel hot-reload when DNS, MTU, IPv6, QUIC block, Auto-Select, TLS Fragment, LAN Sharing, or Routing rules change.

### Changed & Fixed
- **Complete Tor Removal from Android**: Removed Tor engine/UI/dependencies from `:app` and `:core` to focus on fast, hardened `sing-box` v1.14.4 operation.
- **VPN & Latency Regression Fixes**:
  - Serialized `ProxyVpnService` commands via `Channel<ServiceCommand>` and fixed `/dev/tun` FD duplication leak (`ZERO_TUN_FDS_LEAKED`).
  - Rebuilt `LatencyTester` / `PingTester` with non-VPN bound `Network` resolution & sockets, loopback/FakeIP guards (`NetworkEnvironment`), accurate `TCP` & `HTTP GET` probes, and structured failure reasons.
- **Desktop System Tray Sanitizer**: Added `TrayTextSanitizer` to strip unsupported Unicode emoji/flag codepoints from native Win32 tray menu labels, eliminating `□□□□` tofu boxes.
- **Security & Privacy Hardening Audit**:
  - Isolated Android widget toggle actions in non-exported `WidgetActionReceiver`; gated debug `nebula://set?...` deep links to `BuildConfig.DEBUG`.
  - Restricted release `network_security_config.xml` to system CAs only; narrowed `file_paths.xml`.
  - Added SSRF & payload-bomb guards (`HttpFetchGuard`) for subscription fetching and YAML alias-bomb caps in `ClashYamlParser`.
  - Encrypted sensitive `wireGuard`, `obfsPassword`, `realityPublicKey`, and `lanSharingPassword` fields at rest on Android (Keystore AES-GCM) and Windows (DPAPI), plus redacted diagnostics sanitization and `VISIBILITY_PRIVATE` lockscreen notifications.

### Verified
- All JVM unit tests green across `:core`, `:desktop`, and `:app` (`0` failures), Android Lint (`0` Fatal / `0` Error), signed v2 release APKs with embedded `baseline.prof`, and live emulator E2E VPN tunnel harness passing.

---

## [1.2.1] & Earlier Architecture Milestones
- Initial multi-platform release introducing `:core`, `:app` (`libbox.aar` v1.14.4), `:desktop` Windows client, D1–D8 reliability/latency/benchmarking sweeps, Material 3 Routing (`SmartRuleParser`, `RuleConflictDetector`), 5-language parity (`en`, `ru`, `uk`, `zh-CN`, `de`), and baseline soak testing.
