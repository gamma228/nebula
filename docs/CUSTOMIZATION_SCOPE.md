# Nebula UI Customization Scope Specification

**Document Version:** 1.0.0  
**Target Milestone:** C1 (Audit and Research)  
**Date:** 2026-11-22  

---

## 1. Scope Overview & Objectives

The primary goal of the UI Customization enhancement is to provide deep, reliable, and fluid visual personalization on Android—matching or exceeding clients like FlClashX, INCY, and Hiddify—while strictly preserving rock-solid stability, zero ANR regressions, zero memory leaks, and WCAG AA accessibility.

---

## 2. Categorized Scope Breakdown

### 2.1 MUST (P0 - Non-Negotiable Core Deliverables)

#### Milestone C2: Theme Model V2 & Engine
- **Theme Model V2 (`ThemeConfigV2` / expanded `ThemeConfig`):**
  - Fully serializable, backward-compatible model storing:
    - Colors: Mode (`AMOLED`, `DARK`, `LIGHT`, `SYSTEM`), seed color, primary, accent, surface, background, border, glow.
    - Shapes: Corner radius scale ($0\text{dp}$ to $28\text{dp}$), per-component overrides (cards, buttons, chips, dialogs).
    - Borders: Width ($0.5\text{dp}$ to $2\text{dp}$), style (subtle, outlined, neon glow), opacity.
    - Surfaces: Style (`SOLID`, `GLASS`, `TONAL`), glass blur radius ($0$ to $25\text{dp}$), glass container alpha, background scrim alpha.
    - Density & Spacing: Density scale (`COMPACT`, `COMFORTABLE`, `SPACIOUS`), global UI scale ($0.85\times$ to $1.30\times$).
    - Typography: Font family choice (`SYSTEM`, `BUNDLED_VARIABLE`, `CUSTOM_USER`), font size scale ($0.85\times$ to $1.50\times$), monospace font selection.
    - Iconography: Style (`ROUNDED`, `OUTLINED`, `SHARP`), icon size scale ($0.85\times$ to $1.25\times$).
    - Motion: Mode (`FULL`, `REDUCED`, `OFF`), animation duration multiplier ($0.5\times$ to $1.5\times$).
    - Connect Control Style: (`CLASSIC_ORB`, `ROUND_BUTTON`, `SQUIRCLE`, `PILL_TOGGLE`, `MINIMAL_SWITCH`), scale ($0.70\times$ to $1.40\times$).
    - Home Layout Config: Module order list, module visibility map, layout preset.
    - Navigation Bar Config: Style (`CLASSIC`, `FLOATING_PILL`, `ICON_ONLY`), tab order list, tab visibility map.
- **WCAG AA Dynamic Contrast Guard:**
  - Automated mathematical contrast check: relative luminance formula $Y = 0.2126R + 0.7152G + 0.0722B$.
  - Contrast ratio $C = \frac{Y_1 + 0.05}{Y_2 + 0.05}$. Enforces $\ge 4.5:1$ for regular text and $\ge 3:1$ for large text/controls.
  - Automatically auto-tunes text color (e.g. Pure White vs Dark Slate `#0A0F14`) or adjusts accent luminance when violated.
- **Surface & Glass Engine with Lite UI Mode:**
  - Efficient frosted glass overlay using Compose `Modifier.blur` / `RenderEffect` on Android 12+ (API 31+).
  - Graceful fallback for API $<31$.
  - Automatic **Lite UI Mode** on devices with $\le 3\text{GB}$ RAM or when battery saver is active (disables blurs, simplifies card shaders, reduces motion).

#### Milestone C3: Component Customization
- **Main Connect Control Centerpiece:**
  - 5 interactive styles:
    1. `Classic Orb`: Quantum reactor with animated orbital particle tracks and breathing halo.
    2. `Large Round Button`: Bold tactile circular button with icon, state border, and glowing ring.
    3. `Squircle Reactor`: Modern geometric squircle card with centered reactor core and subtle accent rim.
    4. `Pill Toggle`: Horizontal capsule control with status badge, icon, and spring toggle.
    5. `Minimal Switch`: Compact, sleek slider toggle for ultra-dense minimalists.
  - Slider for connect control scale ($70\%$ to $140\%$), with an inviolable safety floor of $\ge 48\text{dp}$ touch target.
  - Toggleable haptic feedback and glow intensity.
- **Panels & Cards:**
  - Corner radius scale smoothly mapped across all screen cards.
  - Card density affecting inner padding ($8\text{dp}$ compact, $14\text{dp}$ comfortable, $18\text{dp}$ spacious).
  - Configurable card border width and neon glow.
- **Modular Home Screen Layout:**
  - Dynamic module ordering and toggleable visibility:
    - `ActiveServerCard`
    - `TelemetryHeader` (Download/Upload/Time/Ping)
    - `BandwidthChart` (Rolling traffic oscilloscope)
    - `SubscriptionCard` (Quota, expiration, plan)
    - `QuickActions` (1-tap ping, mode switch, doctor)
  - 1-tap layout presets:
    - *Minimal:* Connect control + Active server only.
    - *Classic:* Title, Telemetry header, Connect control, Server card, Subscription card.
    - *Dashboard:* All telemetry, bandwidth chart, server card, subscription stats, quick tools.
- **Navigation Bar & Responsive Shell:**
  - 3 styles: `Classic` (full bar with labels), `Floating Pill` (elevated pill container), `Icon Only` (compact icons).
  - Reorderable tabs.
  - Hideable non-essential tabs (Routing, Tools, Doctor can be toggled; `Home` and `Settings` are strictly permanent and unhideable).
  - Navigation Rail automatically enabled on wide screens / landscape / tablets ($\ge 600\text{dp}$ width).
- **List & Data Presentation (Servers & Rules):**
  - Configurable server card density (compact $54\text{dp}$, normal $64\text{dp}$, spacious $74\text{dp}$).
  - Toggleable badges: Ping latency, protocol tag, TLS/security warning badge, country flag.

#### Milestone C4: Typography, Sizes, Density & Icons
- **Bundled Open-License Variable Font:**
  - High-quality open-license variable font (OFL) with complete Cyrillic and Latin glyph coverage (e.g., Inter Variable / Roboto Flex).
  - Zero APK bloat (subsetting or single variable font file under 400KB).
- **Custom User Font Loader:**
  - File picker allowing user to load `.ttf` or `.otf` font files.
  - Strict background validation: file size limit ($< 15\text{MB}$), try/catch typeface parsing off the main thread (`Dispatchers.IO`), automatic safe fallback to default font on any failure.
- **Monospace Font for Diagnostics:**
  - Monospace font family option for logs, route tracing, and Connection Doctor telemetry.
- **Global Scales & Clamps:**
  - Font scale slider ($85\%$ to $150\%$).
  - Global UI scale slider ($85\%$ to $130\%$).
  - Strict layout clamps preventing text clipping or overflow at extreme scaling combinations.
- **Live Preview:**
  - Real-time interactive preview card in Appearance screen reflecting colors, shapes, typography, and button styles instantly without screen reload or lag.

#### Milestone C5: Presets, Import/Export & Safety Net
- **Appearance Hub in Settings:**
  - Clean, organized categorization: *Colors & Theme*, *Button & Centerpiece*, *Shapes & Panels*, *Typography & Scale*, *Layout & Navigation*, *Theme Packs*.
  - Individual "Reset Section" buttons and a global "Reset All Appearance" action.
- **Curated Theme Gallery (12 Presets):**
  - 12 built-in presets: *Cyber Emerald*, *OLED Crimson*, *Cyber Violet*, *Monochrome Minimal*, *Nord Frost*, *Solarized Amber*, *Sunset Blaze*, *Sakura Blossom*, *Deep Ocean*, *Forest Moss*, *Matrix Terminal*, *Midnight Gold*.
- **`.nebulatheme` Import & Export:**
  - Versioned JSON document (`NebulaThemePackage`).
  - Import sanitization: file size limit ($< 5\text{MB}$), strict schema parsing, removal of executable or dangerous URIs, clamped numeric bounds, pre-apply preview sheet.
  - Export to device storage or Android system share sheet.
- **Triple-Lock Safety Net:**
  1. *10-Second Keep Confirmation:* When applying extreme font scale ($>130\%$), extreme UI scale ($>120\%$), or custom user fonts, a floating countdown dialog prompts the user to confirm. If unconfirmed in 10s, settings auto-revert.
  2. *Startup Crash-Loop Guard:* Tracks startup crashes. If the app encounters 2 consecutive crashes during startup with a custom theme, it automatically resets to the default *Cyber Emerald* preset.
  3. *Emergency External Reset:* Long-press (3 seconds) on the version label in Settings or emergency intent triggers an immediate hard reset of all appearance tokens.

#### Milestone C6 & C7: Performance, Compatibility & Tests
- Zero main-thread disk I/O in theme loading (verified by StrictMode tests).
- Automated unit tests covering serialization, migration, clamping, malformed JSON fuzzing, contrast guard mathematics, and layout invariants.
- Screenshot verification across 6 distinct themes and 4 font scales ($85\%$, $100\%$, $130\%$, $150\%$).
- Full 5-language localization parity (`en`, `ru`, `uk`, `zh`, `de`) with `StringsParityTest` 100% green.

---

## 3. SHOULD (P1 - High-Value Secondary Features)

1. **Launcher Icon Switching (Expanded):**
   - Provide 6 themed launcher icon aliases via `activity-alias` (Default, Crimson, Violet, Monochrome, Emerald, Stealth).
2. **Monospace Font Palette in Tools:**
   - Allow user to toggle font size and line height inside the live log console.

---

## 4. DEFERRED (P2 - Explicitly Out of Scope)

1. **Deep Dynamic Theming of Android Glance App Widget:**
   - *Rationale:* Android homescreen widgets run in the launcher's process (`RemoteViews`). Applying complex custom variable fonts, dynamic SVG canvas shaders, and arbitrary glass effects to `RemoteViews` causes OEM-specific widget crashes (notably on Xiaomi HyperOS and Samsung One UI) and severe IPC latency. The existing Glance widget remains fully functional with clean system styling.
2. **Dynamic Android App Shortcuts Reordering:**
   - *Rationale:* Modifying dynamic app shortcuts according to theme colors adds unnecessary background complexity without meaningful user benefit. Existing shortcuts remain stable.
3. **Animated Live Video / Lottie Backgrounds:**
   - *Rationale:* Heavy battery consumption and CPU wakeups; conflicts with our battery optimization guarantees. Static images with customizable blur and scrim provide superior performance.
