# Nebula Android — Physical Device Test Guide (Post-Redesign)

> **Release Artifacts:** Install `release/app-arm64-v8a-release.apk` (64-bit ARM phones; `83,716,468 B`, `v2` signed) or `release/app-universal-release.apk` (`239,089,324 B`). Verify hashes against `release/SHA256SUMS` before sideloading.

Emulator testing verified UI rendering, contrast math, unit/regression suites (`236` tests), R8 optimization, `baseline.prof`, cold-start latency (`669 ms` release), StrictMode compliance, multi-locale layouts (`EN`, `RU`, `DE`, `RTL`, tablet two-pane), and font scaling (`85%–150%`). The checks below require a **real Android phone** (ideally alongside a live subscription/proxy node and a paired Watch).

---

## 1. Install, First Launch & Onboarding
1. **Verify APK Integrity:** Check SHA-256 of `app-arm64-v8a-release.apk` matches `CFE1EFD68D730C868BBD5A39D8166A271050AEEE6ED70E088C056D508336C086` in `release/SHA256SUMS`.
2. **Cold Start & Splash:** Launch from cold state. Confirm the animated Nebula shield splash (`Theme.Nebula.Starting`) transitions directly into **Onboarding** on fresh install (or Home on upgrade) with **no Home-to-Onboarding flash**.
3. **4-Step Onboarding:**
   - Step 1: Switch between `English`, `Русский`, `Українська`, `Deutsch`, `简体中文` and confirm instant updates without clipping.
   - Step 2: Preview `Aurora Glass`, `Clean Mono`, and `Soft Material`, plus Routing preset toggle.
   - Step 3: Enter or skip subscription URL.
   - Step 4: Grant `POST_NOTIFICATIONS` and prepare `VpnService`.

---

## 2. Screen-by-Screen UI, Navigation & Direction Check
Switch between **Aurora Glass**, **Clean Mono**, and **Soft Material** (`Settings -> Appearance -> Built-in Presets`) and verify across:
- **Home:** Top header (`NEBULA` + status pill + Demo badge if in Demo), telemetry bar (`DOWN`, `UP`, `TIME`, `PING`, total traffic), center Connect Control orb/button, 30-second throughput chart, active server card, subscription quota card. Confirm all 7 home modules respect reordering and show/hide (while `Connect Control` always remains visible).
- **Servers:** Expandable subscription quota cards, country flags, protocol chips (`VLESS`, `HYSTERIA2`, `TUIC`, `WIREGUARD`, etc.), ping badges, TLS warning pills, swipe left/right (favorite/delete confirmation), multi-select batch toolbar, `Add Connection` modal (`Scan QR`, `Import File`, `Import`), Server Details sheet.
- **Routing:** `Rules`, `Apps`, `Presets`, `Test` segmented tabs; rule add/edit/reorder/delete/toggle; Per-App split tunneling list (`Global`, `Bypass`, `Forward`); instant rule simulator in `Test`.
- **Tools & Doctor:** Power Profile (`Balanced`, `Battery Saver`, `High Performance`), Live Speed Notification toggle, virtualized core Logs tab (`500` lines + search + export), and `Connection Doctor` (`Wearable Companion Test` + expandable check items with one-tap Fix actions).
- **Settings & Predictive Back:** Search bar filtering groups live; single-tap dialogs (Kill Switch, Ping method, DNS/FakeDNS, IPv6/QUIC/Wear OS Compatibility, Biometric, Flag Secure, Panic Wipe, Language, About 7-tap Demo Mode trigger). Swipe back from sub-screens (`Appearance`, `Doctor`) to confirm Android 14 predictive back transitions smoothly.

---

## 3. Extreme Customization, Import/Export & Reset Safety
1. **Connect Control Styles:** Cycle through all 5 (`Classic Orb`, `Round Button`, `Squircle`, `Pill Toggle`, `Minimal Switch`) and sizes (`70%` to `140%`).
2. **Wallpaper + Glass + Palette Extraction:** Pick a photo wallpaper; test wallpaper dim, blur (`0–25`), container opacity (`Glass`), eyedropper swatch picking, and automatic extracted wallpaper swatches.
3. **Typography & Custom Fonts:** Import a `.ttf` or `.otf` font from storage (`<= 15 MB`); adjust `fontScale` to `150%`, `fontWeightOffset`, line/letter spacing; confirm legible tabular numbers (`tnum`) in telemetry and zero crashes on invalid non-font files.
4. **Navigation Bar & Home Modules:** Reorder bottom navigation tabs and toggle floating pill / icon-only modes. Verify `Home` and `Settings` tabs cannot be removed.
5. **`.nebulatheme` Export & Preview-Before-Import:** Export a custom theme (with and without embedded wallpaper), inspect the Preview dialog before applying, accept it, then verify the **10-second Revert Banner** works cleanly.
6. **Reset Paths:** Test per-section reset, full reset to `Aurora Glass`, and force-close 3 times mid-startup only if testing emergency fallback (`ThemeSafetyNet`).

---

## 4. Accessibility, Large System Font & Low-End Performance
1. **Large System Font:** Set Android `Settings -> Display -> Display size and text -> Font size = Largest (150%+)`. Verify `Home` telemetry switches cleanly to the `2x2` grid (`DOWN/UP`, `TIME/PING`) and `Servers` header wraps cleanly without cutting off screen titles or buttons.
2. **TalkBack:** Enable Android **TalkBack** and swipe linearly through `Home`, `Servers`, `Routing`, and `Appearance`:
   - Every icon button (`Ping`, `Sort`, `Refresh`, `Select`, `Favorite`, `Menu`) announces a clear localized label and has a `48dp+` touch target.
   - Status pill updates (`Connecting` -> `Connected`) announce cleanly via `LiveRegionMode.Polite`.
   - Sliders, switches, and color pickers remain navigable by swipe gestures.
3. **Physical Haptics:** Verify crisp subtle haptic clicks on Connect Orb press, switch toggles, tab switches, and server swipes; turn off `Haptic Feedback` in `Appearance` and confirm vibration feedback stops everywhere.
4. **Low-End / Lite UI & Screen-Off:** Toggle `Lite UI Mode` (disables heavy blurs and simplifies animations) and `Motion Mode = Reduced / Off`. Lock the screen while connected (`Screen Off`) and wake again — confirm battery drain remains flat when screen is off (`battery_efficiency` + `LocalAmbientAnimationsActive`).

---

## 5. Notifications, Quick Settings Tile & Launcher Icon Variants
1. **Foreground Notification (`nebula_vpn_status`):** Connect to a server and pull down the Android notification shade + lock screen:
   - Verify crisp monochrome `ic_stat_nebula` / `ic_stat_nebula_connecting` / `ic_stat_nebula_warning` small icon (never a solid white square), live throughput/timer (`Chronometer`), and `Diagnose` quick action opening `Doctor`.
   - Verify **no sound/vibration buzz** occurs on status updates.
2. **Quick Settings Tile (`VpnTileService`):** Edit Android Quick Settings, add the **Nebula** tile, toggle connect/disconnect directly from the notification shade, and verify tile icon + label match live tunnel state.
3. **6 Launcher Icon Variants:** Under `Appearance -> Launcher Icon`, switch across all 6 variants (`Default`, `Crimson`, `Violet`, `Monochrome`, `Stealth`, `Notes`). Confirm Android home screen updates without duplicating launcher icons and supports Android 13+ Material You themed icons.

---

## 6. Live sing-box Networking & Companion Checks *(UNVERIFIED on Emulator)*
Because emulator tests ran in isolated network/Demo mode without external VPN credentials, verify on real cellular + Wi-Fi networks:
1. **Subscription Import & Updates:** Import a real subscription URL (HTTPS link, QR scan, clipboard, and local file), confirm panel headers/HWID/traffic quota parse accurately, and run manual/periodic refresh.
2. **Server Selection & Latency:** Run `Ping All` (`TCP` and `URLTest`), sort by latency, switch active node while disconnected and while connected.
3. **Connection Lifecycle:** Connect -> background Nebula -> browse real sites/apps -> lock phone for 10+ minutes -> wake & switch Wi-Fi <-> Cellular -> Disconnect. Confirm zero ANR dialogs and no DNS/IPv6 leaks (`Settings -> DNS / IPv6`).
4. **Routing & Split Tunneling:** Test custom `DIRECT` / `BLOCK` / `PROXY` domain & IP rules plus `Per-App Routing` (`Bypass` / `Forward`).
5. **Paired Watch / Wearable:** With Wi-Fi disabled on a paired Galaxy Watch / Wear OS watch, run `Doctor -> Wearable Companion Test (15s)` while Nebula VPN is active and verify web queries succeed on the watch (`Settings -> Wear OS Compatibility`).

---

## 7. What to Send If Something Looks Wrong or Janky
If you encounter visual clipping, lag, notification glitches, or connection errors on a physical device:
1. **Exact Setup:** Phone model, Android/OEM version (e.g., HyperOS, OneUI, ColorOS), system font scale, app language, active `Appearance` preset (`Aurora Glass` / `Clean Mono` / `Soft Material` / custom `.nebulatheme`).
2. **Screenshots / Screen Recording:** Capture the screen showing the issue (plus `Settings -> Demo Data Mode -> Populated` if reproducing UI layout cleanly without exposing real server hosts).
3. **Exported Logs:** Open `Tools -> Logs` and share logs immediately after reproducing the bug, or via USB `adb`:
   ```bash
   adb logcat -d -v time > nebula_device_log.txt
   adb shell dumpsys gfxinfo app.nebula.vpn > nebula_gfxinfo.txt
   ```
   (Do not include private subscription URLs when sharing logs.)
