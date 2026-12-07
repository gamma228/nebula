# Nebula Android Baseline Design Critique (Milestone R1.4)

> **Methodology:** Every measurement, screenshot finding, and defect below was directly observed from source inspection (`app/src/main/java/app/nebula/vpn/ui/**`, `res/values*/strings.xml`), mathematical WCAG 2.1 contrast calculation on exact theme hex constants, Android `uiautomator` dumps, `adb shell dumpsys` metrics (`TotalTime`, `gfxinfo`, `meminfo`), and manual visual inspection of 31 baseline screenshots captured at `720×1600 @ 320dpi` (`360dp × 800dp`) on `emulator-5554` (`NebulaTest`, Android 14 API 34) under Demo Data Mode in `docs/design/baseline/`.

---

## 1. Baseline Telemetry & Performance Snapshot (Before Redesign)

Measured on `app-x86_64-debug.apk` (`emulator-5554`, `720×1600 @ 320dpi`):

| Metric | Measured Baseline Value | Source / Command |
|---|---|---|
| **Cold Start (`am start -W`)** | `TotalTime: 3410 ms`, `WaitTime: 3414 ms` | `adb shell am start -W -n app.nebula.vpn/.ui.MainActivity ...` |
| **Scroll Frame Jank (`Servers`, 5 scroll cycles)** | `Total frames: 132`, **Janky frames: `25` (`18.94%`)**, `p50: 31ms`, `p90: 61ms`, `p95: 85ms`, `p99: 117ms` | `adb shell dumpsys gfxinfo app.nebula.vpn` |
| **Resident Memory (`Connected` Demo)** | `TOTAL PSS: 165,180 KB` (~161.3 MB), `TOTAL RSS: 252,652 KB`, `Java Heap: 14,796 KB`, `Native Heap: 16,500 KB` | `adb shell dumpsys meminfo app.nebula.vpn` |
| **Baseline Screenshot Count** | 31 PNG files inspected in `docs/design/baseline/` (note: live foreground VPN notification pixel capture could not establish a real local loopback tunnel after onboarding intercept / input period issue — see Section 13) | Emulator capture sweep |

---

## 2. Critical Cross-Cutting Defects Discovered in Live Renderings

### 2.1 Widespread Double-Encoded UTF-8 Mojibake (`strings.xml`)
Inspecting live emulator renders immediately revealed UTF-8 text double-encoded through Windows-1251/Latin-1 across all 5 locales:
- **Onboarding (`01_onboarding.png`):** `"Bypasses Russian services (.ru, .su, .СЂС„)"` (`.рф` corrupted to `.СЂС„`).
- **Home Connecting (`04_home_connecting.png`):** Top-right status pill renders **`ConnectingвЂ¦`** (`…` corrupted to `вЂ¦`).
- **Servers (`08_servers_empty.png`, `09_servers_populated.png`, `21a_dialog_add_server.png`, `21b_server_options.png`):** **`16 servers В· 3 providers`**, **`Search serversвЂ¦`**, **`https://вЂ¦`**, and server context menu item **`TestingвЂ¦`**.
- **Routing (`11_routing_rules.png`, `13_routing_presets.png`):** **`Search rules, domains, appsвЂ¦`** and **`8 active rules · ...`** XML text **`РІР‚В¦` / `Р’В·`** across `values/`, `values-ru/`, `values-uk/`, `values-de/`, `values-zh-rCN/`.

### 2.2 Mixed-Language & Hardcoded Non-Localized UI Strings
Even in English locale:
- **About Nebula (`20b_dialog_about.png`):** Renders mixed Russian and English inside the same dialog: `"Nebula VPN v1.2.1 (Сборка 4)"` + `"Ядро прокси: SagerNet sing-box v1.14.4 (GPL-3.0)"` followed by `"Supported protocols: ..."` and `"Complete privacy: 0 trackers..."`.
- **Tools (`15_tools.png`):** Hardcoded English strings (`"Battery & CPU Report"`, `"PROCESS CPU"`, `"APP UPTIME"`, `"THREADS"`, `"POWER PROFILE"`, `"Smooth 1s live speed..."`, `"Traffic by App Diagnostics"`).
- **Doctor (`DoctorViewModel.kt`):** Non-demo diagnostic strings and remediation messages contain hardcoded Russian strings.
- **Import Flow (`MainActivity.kt`):** Hardcoded Russian confirmation dialogs (`"Импортировать подписку?"`, `"Загрузить"`, `"Импортирован: ..."`).
- **Add Connection Dialog (`21a_dialog_add_server.png`):** Dismiss button is mislabeled **`"Undo"`** instead of **`"Cancel"`**.

### 2.3 Touch Targets Below Material 48 dp Minimum
Verified via Compose modifiers and `uiautomator` bounds:
- `NebulaControls.kt:82` (`NebulaSegmentedTabs`): `height(36.dp)` -> `36dp < 48dp` minimum.
- `NebulaControls.kt:147` (`NebulaFilterChip`): `height(36.dp)` -> `36dp < 48dp` minimum, and uses `indication = null` (zero ripple feedback).
- `NebulaDialogs.kt:88` (`NebulaBottomSheetHeader` close icon button): `size(36.dp)` -> `36dp < 48dp`.
- `NebulaServerCard.kt:261,274` (favorite & options icon buttons): `size(36.dp)` -> `36dp < 48dp`, and row click uses `indication = null`.
- `HomeScreen.kt:615` (subscription refresh icon button): `size(36.dp)` -> `36dp < 48dp`.
- `NebulaColorPicker.kt:305,364,414,558`: `36.dp` interactive height/swatch touch targets.

### 2.4 Measured WCAG 2.1 Contrast Failures
Calculated directly from exact colors in `app/src/main/java/app/nebula/vpn/ui/theme/Theme.kt`:

| Foreground / Background Pair | Luminance Contrast Ratio | WCAG 2.1 Requirement | Result |
|---|---|---|---|
| **White `#FFFFFF` on Cyber Emerald `#00D084`** (`19b_appearance_scrolled.png` `"Sample"` pill) | **`2.03:1`** | `4.5:1` normal / `3.0:1` large | **FAIL** |
| **Light `textMuted` `#94A3B8` on Light Surface `#FFFFFF`** | **`2.56:1`** | `4.5:1` body text | **FAIL** |
| **Dark `textMuted` `#64748B` on Dark Elevated `#141922`** | **`3.70:1`** | `4.5:1` body text | **FAIL** |
| **AMOLED `textMuted` `#64748B` on AMOLED Surface `#090E14`** | **`4.07:1`** | `4.5:1` body text | **FAIL** |
| **AMOLED `textMuted` `#64748B` on Pure Black `#000000`** (`01_onboarding.png` `"Skip"`) | **`4.41:1`** | `4.5:1` body text | **FAIL** |
| Dark `textSecondary` `#94A3B8` on `#090E14` | `7.55:1` | `4.5:1` | Pass |
| Light `textSecondary` `#475569` on `#F8FAFC` | `7.24:1` | `4.5:1` | Pass |
| Black `#000000` on Cyber Emerald `#00D084` | `10.36:1` | `4.5:1` | Pass |

Also observed severe button inconsistency in `19b_appearance_scrolled.png`: `"Pure AMOLED"` pill renders **black text (`#000000`)** on `#00D084` (`10.36:1`), while the `"Sample"` pill ~240dp below renders **white text (`#FFFFFF`)** on the exact same `#00D084` (`2.03:1`).

---

## 3. Screen-by-Screen Design Critique (Supported by Captured Screenshots)

### 3.1 First Impressions & Onboarding (`01_onboarding.png`)
- **First Impression & Hierarchy:** Top ~160dp is empty black space; onboarding consists of a single card chooser ("Bypass Russian Sites" vs "Proxy All Traffic") rather than guiding a new user through language selection, theme mood preview, adding a subscription/server, and explaining VPN/notification permissions.
- **Android Permission Interrupt (`02_home_empty.png`, `03_home_disconnected.png`):** On cold first launch without pre-granted notification permission, the OS `POST_NOTIFICATIONS` system dialog immediately obscures Onboarding before the user reads a single word of welcome context.
- **Visual Polish:** Static circle shield + flat `#00D084` CTA + low-contrast `Skip` text (`4.41:1`) looks utilitarian and sparse rather than distinctive.

### 3.2 Home Screen (`02_home_empty.png` – `07_home_error.png`)
- **Broken Error State (`07_home_error.png`):** **Critical UX bug.** When `ConnectionState.Error` occurs, the Connect Orb switches to a red warning triangle, **yet the top-right status pill still displays `Disconnected` and the text directly below the orb displays `READY TO CONNECT`** — directly contradicting the red error orb and giving zero actionable error explanation or Retry/Doctor CTA.
- **Truncated Degraded Badge (`06_home_degraded.png`):** Top-right status pill clips to **`Connected (No In...`** because `NEBULA` + `CORE` + `DEMO` compete for the same single horizontal bar row at `360dp` width.
- **Contradictory / Indistinguishable Graph (`05_home_connected.png`, `06_home_degraded.png`):**
  - Bandwidth chart legend renders **`● DL ● UL` using nearly identical green dots**, making DL and UL series visually ambiguous.
  - When degraded (`06_home_degraded.png`), top bar shows `DOWN 0 KB/s`, `UP 0 KB/s`, `"VLESS · NO TRAFFIC (CHECK DOCTOR)"`, yet the large 35 KB/s sawtooth graph remains prominent below without visual dimming or stale indicator.
- **Jarring Layout Shift on Header Telemetry (`02_home_empty.png` vs `03_home_disconnected.png`):** In `02_home_empty.png`, the `PING` column vanishes completely so `DOWN | UP | TIME` expand to 3 columns, shifting horizontally as soon as a server is selected. Numbers do not use `tnum` (tabular numerals), risking horizontal jitter on 1-second updates.
- **Above-the-Fold Overflow (`05_home_connected.png`):** In Connected state with Bandwidth History visible, the Subscription card (`Nebula Cloud Pro`, expiry, used GB) is clipped right above the bottom navigation bar (`24d remaining` / `Used: 68.4 GB` cut in half).
- **Generic Connect Hero Icon:** Connected state displays a bulky white filled padlock inside flat dashed rings rather than a cohesive celestial Nebula signature.

### 3.3 Servers & Subscriptions (`08_servers_empty.png` – `10_servers_loading.png`, `21a`–`21b`)
- **Severe Name Truncation (`09_servers_populated.png`):** At standard `360dp` width (`100%` font scale), **every visible server name truncates at ~10–13 characters** (`DE Frankf...`, `NL Amsterda...`, `FI Helsinki Fa...`, `PL Warsaw E...`, `GB London C...`), and the subscription group header truncates to **`Nebula Cl...`**. Root cause: fixed single-line layout crams flag + title/protocol + latency pill + favorite star + overflow menu + active check all on one `72dp` row.
- **Vertical Clipping / FAB Occlusion (`09_servers_populated.png`):** The floating `+` FAB covers the right-side action buttons of the bottom-most visible server card; horizontal filter chip `Shadowsocks` clips to `Sha` with no gradient edge fade.
- **Missing Subscription Name on Card:** Even though `ThemeConfig` includes `showSubscriptionName`, `NebulaServerCard` never renders the subscription group badge on individual rows when ungrouped or filtered.
- **Broken Loading State (`10_servers_loading.png`):** Switching `DemoScenario.LOADING` leaves populated server cards visually identical to `09_servers_populated.png` with zero shimmer skeleton placeholders.
- **Limited Server Context Menu (`21b_server_options.png`):** Tapping `⋮` offers only two items: `TestingвЂ¦` and `Delete` (no Edit, Share/QR, Duplicate, or Copy URI).

### 3.4 Routing & Split Tunneling (`11_routing_rules.png` – `14_routing_rule_editor.png`)
- **Severe Chip Line-Wrap Bug (`13_routing_presets.png`):** In Preset cards (`Block Ads & Trackers`, `Socials via Proxy`), non-wrapping `Row` compresses the third domain chip vertically into **5 stacked fragments**: **`faceb / ook.c / om / (Proxy / )`**, breaking legibility completely.
- **Palette Collision (`11_routing_rules.png`, `12_routing_apps.png`, `14_routing_rule_editor.png`):** Selected filter chip `"ALL"` / `"Domain Suffix"` uses an off-brand **muted purple `#584E68`** inside an Emerald green theme — jarring color inconsistency between `NebulaControls` and the rest of the screen.
- **Cramped Rule Row & FAB Overlap (`11_routing_rules.png`):** Rule `#8` (`com.example.messagi...`) truncates, the delete trash icon is squeezed to the right card edge (`<4dp` margin), and the `+` FAB covers row `#8`'s switch and delete action.
- **Cramped App Routing Segmented Control (`12_routing_apps.png`):** `"Bypass Selected"` and `"Forward Selected"` wrap near capsule edges; no visual count summary of selected apps above list.

### 3.5 Tools, Connection Doctor & Logs (`15_tools.png`, `16_doctor.png`, `17b_tools_after_swipe.png`)
- **Non-Scrolling Screen Lockout (`15_tools.png`, `17b_tools_after_swipe.png`):** **Major structural bug.** `ToolsScreen` places non-scrolling cards above a `Modifier.weight(1f)` `Logs` container inside a root non-scrollable `Column`. When the `Traffic by App Diagnostics` card shows 3 captured rows, **Logs gets `0 dp` of visible content**, and downward swipe gestures (`17b_tools_after_swipe.png`) cannot scroll the screen!
- **Card Text Clipping (`15_tools.png`):** Inside `POWER PROFILE`, the third chip **`High Performance`** is literally **sliced off mid-word (`High Performa|`)** at the right card padding wall.
- **Confusing Navigation Hierarchy (`15_tools.png`, `18b_settings_scrolled.png`, `16_doctor.png`):**
  - Top right of `Tools` renders a huge `Auto (Lowest Latency)` button unrelated to battery/traffic/logs.
  - Meanwhile **Connection Doctor** and **Logs** live buried inside `Settings` under a confusing **`LOGS`** section header (`Connection Doctor [Fix >]`, `Logs [Logs >]`).
  - `Screen.Doctor` (`16_doctor.png`) shows duplicate titles (`<- Doctor` top bar + `Connection Doctor` headline below), keeps the bottom navigation bar visible on a push screen, allocates ~35% of above-the-fold space to `"Wearable Companion Test"` even when debugging standard proxy connectivity, and lacks expandable technical detail accordions.

### 3.6 Settings & Appearance Hub (`18_settings.png` – `20c_dialog_dns.png`)
- **Title Truncation (`18_settings.png`, `18b_settings_scrolled.png`):** `"Demo Data Mode"` truncates to **`Demo Dat...`** beside `POPULATED · CONNECTED`; settings subtitles (`"Force TCP HTTP/2 fallback for YouTu..."`, `"Route IPv6 traffic through proxy (disab..."`) truncate on line 1 instead of wrapping cleanly up to 2 lines.
- **Inconsistent Surfaces & Mystery Navigation (`18_settings.png`):** `SettingsScreen` mixes legacy hardcoded dark surfaces/dialog chrome with `NebulaTheme`, labels Kill Switch & Latency Method under `VPN PERMISSION`, hides Autostart & Bypass LAN inside the `Kill Switch` row, and provides zero search/filter across ~20+ settings rows.
- **Appearance Screen Flaws (`19_appearance.png`, `19b_appearance_scrolled.png`):**
  - Duplicate top bar (`<- Appearance` + `Appearance & Theme`).
  - **Card-within-card-within-card nesting (3 nested stroked borders)** creates visual clutter around HSV sliders.
  - Mode selector tab **`Secondary /`** truncates mid-label.
  - Preset value label in `SettingsScreen` maps only 4 preset IDs (`Cyber Emerald`, `OLED Crimson`, etc.) while newer presets display as `"Custom Theme"`.
  - No Basic vs Advanced structure and no in-screen search.

### 3.7 Launcher Icon & Branding (`17_logs.png` launcher shot)
- Stock launcher icon is a heavy angular dark/light-cyan `"N"` inside a flat shield badge with no subtle celestial Nebula depth, no monochrome themed XML layer support, and all 5 manifest `activity-alias` entries map identically to the same `@mipmap/ic_launcher` icon (and also have `.MainActivityAlias*` vs `.ui.MainActivity` target alignment issues to harden in R3/R4).

---

## 4. Summary Table of Redesign Priorities (Feeding R2–R6)

| Priority | Defect Area | Action in Redesign Milestones |
|---|---|---|
| **P0** | Complete Android Tor Removal | Purge `onionmasq.aar`, `IPtProxy`, `TorEngine`, bridges, Tor UI/strings/tests (keep `:core` & `desktop/` clean). |
| **P0** | Double-encoded UTF-8 mojibake + mixed Russian/English | Cleanly repair all 5 `strings.xml` files (`en`, `ru`, `uk`, `zh-rCN`, `de`) + add non-mojibake assertion to `StringsParityTest`. |
| **P0** | WCAG 2.1 contrast & 48 dp touch targets | Redesign token contrast roles (`4.5:1` text / `3.0:1` controls strictly enforced via `ContrastGuard`), upgrade every clickable icon/chip/tab to `>= 48dp` with crisp ripples. |
| **P1** | Home clarity (`Error`, `Degraded`, Graph colors, CTA hierarchy) | Distinct `Error` banner + action, distinct DL/UL colors, stable tabular stats grid (`tnum`), modular customizable layout fitting cleanly without overlap. |
| **P1** | `ToolsScreen` lockout & clipped chips + buried Doctor | Promote Doctor & Logs cleanly into unified Tools/Diagnostics hub with full scrolling / tabs; replace single-line chip rows with `FlowRow` or horizontal scroll with affordances. |
| **P1** | Server Card truncation & skeleton loading | Two-row generous hierarchy so 24+ char server names + subscription badge + ping + protocol display cleanly; true shimmer skeletons in loading state. |
| **P2** | Design System, 3 Directions, M3 Expressive & Fonts | Define **Aurora Glass** (default), **Clean Mono**, **Soft Material**; bundle Cyrillic+Latin UI sans + `JetBrains Mono` with licenses; build debug Design Lab & Appearance Hub V2. |
