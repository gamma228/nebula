# Nebula v2.0.0 — Android & Windows Desktop

**Nebula v2.0.0** is a major milestone across both **Android** and **Windows**, powered by **sing-box v1.14.4** (`libbox.aar` / `sing-box.exe`) with **100% Kotlin**, zero telemetry, and 5-language localization (`en`, `ru`, `uk`, `zh-CN`, `de`).

---

## Highlights

### Android (`2.0.0`, `versionCode 5`)
- **Complete Material 3 UI Redesign:** Three built-in visual directions (**Aurora Glass**, **Clean Mono**, **Soft Material**), animated Android 12+ SplashScreen, edge-to-edge layouts, predictive back navigation, and tablet/foldable `NavigationRail` + two-pane layouts.
- **Theme Engine V2 & `.nebulatheme` Packs:** 15+ presets, HSV/HEX color picker, automatic **WCAG AA Contrast Guard**, custom wallpapers with adaptive scrim, bundled **Inter** + **JetBrains Mono** variable fonts (Cyrillic/Latin) + local `.ttf`/`.otf` import, customizable Connect Hero & Home modules, 10s revert safety banner, and startup crash-loop recovery.
- **Expanded Core & Features:** Added **WireGuard** (`endpoints`), **SOCKS5**, **HTTP**, **Hysteria 2 Salamander**, **Auto-Select** (`Single` / `URL-Test` / `Fallback`), **TLS Fragmentation**, **Home Screen Widget**, **Quick Settings Tile**, **Live Connections Inspector**, and 1-tap **GeoSite / GeoIP** presets.
- **Streamlined sing-box Architecture:** Tor removed from Android; non-destructive Room v2 -> v3 migration with automatic pre-migration snapshots; fixed `/dev/tun` FD leak and rebuilt non-VPN bound latency probing.
- **Security Hardening:** Android Keystore AES-GCM encryption for stored secrets, hardened `network_security_config.xml` & `file_paths.xml`, SSRF guards on subscription imports, and private lockscreen notifications.

### Windows Desktop (`2.0.0`)
- **UI & Theme Overhaul:** WCAG AA-audited **Dark**, **AMOLED**, and **Light** themes, 4-tab Settings Hub, fixed contrast across all controls and scrollbars.
- **Collapsible Subscription Groups:** Separate server groups per subscription with per-group **Refresh**, **Batch Ping**, **Edit Name/URL**, **Delete Group**, automatic legacy manual-server group migration, and support for `happ://`, `v2rayng://`, `clash://`, and `sub://` links.
- **Tray Menu Fix:** Native Win32 system tray labels now sanitize unsupported emoji/flag glyphs (`TrayTextSanitizer`) instead of showing `□□□□` boxes.
- **Desktop Productivity:** 2-column Home dashboard with **Live Exit IP & HTTP 204 Leak Check**, session uptime, fastest-node auto-pick, **Floating Mini-Mode HUD**, **Global Hotkeys** (`Ctrl+Shift+V`, `Ctrl+Shift+N`), **LAN Sharing** with DPAPI-encrypted proxy credentials, and encrypted `.nebulabackup` backup/restore.

---

## Downloads

### Android APK (`API 26–35`, Android 8.0+)
- **`app-arm64-v8a-release.apk`** — **Recommended** for modern 64-bit ARM phones & tablets.
- **`app-armeabi-v7a-release.apk`** — For older 32-bit ARM devices.
- **`app-x86_64-release.apk`** — For x86_64 devices and emulators.
- **`app-universal-release.apk`** — Single universal APK containing all ABIs.

### Windows Desktop (`Windows 10 1809+ / 11 x64`)
- **`Nebula-Setup-2.0.0.exe`** — **Recommended** Inno Setup installer (bundles self-contained JRE, `sing-box.exe`, and `wintun.dll`).
- **`Nebula-Portable-2.0.0.zip`** — Portable build; extract and run `Nebula.exe` without installation.
- **`Nebula-2.0.0.msi`** — Windows MSI installer package.
- **`Nebula-2.0.0.exe`** — Standalone EXE installer.

> **Windows SmartScreen Note:** Installers are not yet signed with a commercial Authenticode certificate. On first run, click **More info -> Run anyway** if SmartScreen prompts.

---

## Verify Checksums (`SHA256SUMS-v2.0.0.txt`)

```powershell
# PowerShell (Windows)
Get-FileHash .\Nebula-Setup-2.0.0.exe -Algorithm SHA256
```

```bash
# Linux / macOS / Git Bash
sha256sum -c SHA256SUMS-v2.0.0.txt
```
