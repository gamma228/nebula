# Nebula Android — Design Directions & Default Selection

## 1. Visual Exploration Overview

To establish an unmistakable yet disciplined everyday product identity for Nebula Android (sing-box VPN client), three distinct design directions were designed, implemented in code via `DesignDirection` (`core/model/ThemeConfig.kt`) and `NebulaTheme`, and inspected directly on the Android emulator (`emulator-5554`, `720×1600 @ 320dpi`, Synthetic Demo Data Mode) across Light, Dark, and AMOLED modes.

All three directions remain selectable as built-in presets in `ThemeRepository` (`PRESET_AURORA_GLASS`, `PRESET_CLEAN_MONO`, `PRESET_SOFT_MATERIAL`).

---

## Direction A — Aurora Glass (Selected Default)

- **Mood:** Calm celestial telemetry instrument — deep navy atmospheric depth illuminated by bioluminescent emerald and cyan accents, translucent glass surfaces, and tightly controlled specular borders. Refined for daily readability rather than noisy gaming/cyberpunk clutter.
- **Color Palette (Dark Default):**
  - Background: `#0B111E` (Deep Midnight Navy); AMOLED override: `#000000`
  - Surface / Glass Container: `#131C2E` at `84%` opacity (`surfaceGlass`), Elevated: `#1B2740`
  - Primary: `#24E5A9` (Bioluminescent Mint) · OnPrimary: `#0A0F14` (`11.78:1` contrast)
  - Secondary / Accent: `#7C8CFF` / `#5CC8FF` (Sky/Indigo Aurora)
  - Light Mode: Background `#F1F5F9`, Surface `#FFFFFF`, Status OK tuned to `#077A5C` (`>= 4.5:1` / `#FFFFFF` ink)
- **Shapes & Surfaces:**
  - `ButtonShape.SQUIRCLE` with `20.dp` card radius, `18.dp` buttons, `12.dp` chips, `1.dp` translucent border (`0x1EFFFFFF` dark / `0xFFE2E8F0` light) plus subtle top-edge specular gradient (`glassHighlight`).
- **Typography:**
  - Bundled `Inter Variable` (`opsz`, `wght 400–700`) for headers and prose + `JetBrains Mono Variable` (`tnum` tabular numerals) for throughput speeds, session clock, protocol pills, and latency badges.
- **Iconography:**
  - `IconStyle.ROUNDED` (`20.dp` action icons, `24.dp` navigation active icons with filled/rounded differentiation).
- **Motion:**
  - Snappy spring (`damping = 0.78f`, `stiffness = 520f`) on press/toggle; gentle breathing halo & slow orbital tick rotation when connecting/connected (capped `durationAmbientPulse = 2600 ms`, disabled cleanly under Lite UI Mode / Reduced Motion / System Remove Animations).
- **Signature Connect Hero (`ConnectControlStyle.CLASSIC_ORB`):**
  - Dual concentric orbital tick rings surrounding a frosted circular shield emblem backlit by a lightweight GPU-safe `Brush.radialGradient` glow halo.

| Aurora Glass — Home (`Dark`) | Aurora Glass — Servers (`Dark`) |
|---|---|
| ![Aurora Glass Home](design/directions/aurora_glass_home.png) | ![Aurora Glass Servers](design/directions/aurora_glass_servers.png) |

---

## Direction B — Clean Mono

- **Mood:** Braun/swiss architectural minimalism — crisp planar grid, stark typographic hierarchy, zero luminous glow or translucency noise, sharp contrast borders, high-precision technical utility.
- **Color Palette:**
  - Dark Default: Background `#0D0E12`, Surface `#15171E`, Primary `#F4F4F5` (Pure Ink White), Secondary `#A1A1AA`, Border `#2B2E3B`
  - Light Mode: Background `#FAFAFA`, Surface `#FFFFFF`, Primary tuned explicitly to crisp jet ink `#111827`, hairline `#E2E8F0` borders
  - Connection Connected accents switch cleanly to verified semantic emerald (`#24E5A9` dark / `#077A5C` light) without ambient backdrop halo.
- **Shapes & Surfaces:**
  - `ButtonShape.SHARP` / `SurfaceStyle.OUTLINED` with tight architectural geometry (`6.dp` card radius, `4.dp` button & chip radius, `1.dp` crisp structural outline, `0.0f` orb glow).
- **Typography:**
  - Strong weight contrast (`Inter Variable` SemiBold/Bold headers, tight negative tracking on `displayLarge`/`displayMedium`, prominent `JetBrains Mono Variable` tabular labels and `tnum` metrics).
- **Iconography:**
  - `IconStyle.OUTLINED` matching the geometric `1.dp` hairline grid.
- **Motion:**
  - Crisp, taut transitions (`snappySpring()`), mechanical 24-tick radial ring (`CLEAN_MONO` stroke ticks) with zero blurred bloom or continuous particle motion.
- **Signature Connect Hero (`ConnectControlStyle.ROUND_BUTTON`):**
  - Solid high-contrast circular switch (`onStatusOk` shield icon over saturated state surface when active, sharp outlined ink disc when idle).

| Clean Mono — Home (`Dark`) | Clean Mono — Servers (`Dark`) |
|---|---|
| ![Clean Mono Home](design/directions/clean_mono_home.png) | ![Clean Mono Servers](design/directions/clean_mono_servers.png) |

---

## Direction C — Soft Material

- **Mood:** Material 3 Expressive calm — pillowy rounded surfaces, warm tonal container differentiation instead of hard hairline borders, pastel aqua/lavender ink harmony, gentle organic elevation and friendly pill controls.
- **Color Palette:**
  - Dark Default: Background `#13131A`, Surface `#1C1D26`, Elevated Tonal Surface `#262834`, Primary `#7BDFF2` (Sky Aqua), Secondary `#C3B1FF` (Soft Lavender), Secondary Emerald `#74F0C1`
  - Optional Android 12+ (`API 31+`) `dynamicMaterialYou` seed integration pulls user wallpaper colors automatically when enabled.
  - Light Mode: Background `#F7F5FA`, Surface `#FFFFFF`, Tonal Elevated `#EDE9F5`, distinct indigo `#4F46E5` upload chart separation.
- **Shapes & Surfaces:**
  - `ButtonShape.PILL` / `SurfaceStyle.TONAL` with `24.dp` card corners, `50%` full-pill buttons and chips, `0.dp` card borders relying on tonal surface contrast (with explicit contrast pill separation on selected `NebulaServerCard`).
  - `NavigationStyle.FLOATING_PILL` / tonal capsule active indicators.
- **Typography:**
  - `Inter Variable` with friendly open hierarchy and calm `JetBrains Mono` latency/protocol pills.
- **Iconography:**
  - `IconStyle.ROUNDED` echoing pillowy corners throughout cards and bottom sheets.
- **Motion:**
  - Soft spring (`gentleSpring()`, `damping = 0.85f`, `stiffness = 320f`) with smooth tonal crossfades (`AnimateColorAsState`) across connection states.
- **Signature Connect Hero (`ConnectControlStyle.SQUIRCLE`):**
  - Rounded squircle reactor frame with inner tonal container pill displaying direct state caption (`PROTECTED`, `CONNECTING`, `STANDBY`, `ERROR`).

| Soft Material — Home (`Dark`) | Soft Material — Servers (`Dark`) |
|---|---|
| ![Soft Material Home](design/directions/soft_material_home.png) | ![Soft Material Servers](design/directions/soft_material_servers.png) |

---

## 2. Selected Default Rationale — Aurora Glass (`ThemeMode.DARK`)

`ThemeRepository.DEFAULT_THEME` selects **Direction A (`PRESET_AURORA_GLASS`, Dark Mode)** for new installations while keeping **Clean Mono** and **Soft Material** immediately accessible as built-in presets in Appearance Hub.

| Axis | Evaluation & Why Aurora Glass Wins |
|---|---|
| **Usability** | High-scannability connect orb and clear glass borders establish unmistakable touch boundaries and card separation on every phone size, reducing accidental taps while keeping primary actions (connect, active server, latency ping, telemetry) instantly separable. |
| **Visual Identity** | Distinctively "Nebula": deep orbital midnight canvas + luminous mint/cyan ring geometry feels bespoke to an encrypted tunnel companion rather than generic stock Android gray or stark utilitarian monospace. |
| **Readability** | Measured WCAG contrast ratios on default Dark surfaces: `18.03:1` primary text on background, `16.28:1` on surface cards, `11.78:1` on primary controls, `>= 4.5:1` enforced dynamically for `textSecondary` and `textMuted` via `ContrastGuard`. Works effortlessly across Light, Dark, and AMOLED. |
| **Performance** | Translucent glass surfaces use pre-computed alpha layers (`surfaceGlass = surface.copy(alpha = 0.84f)`) + lightweight `Brush.radialGradient` ambient halos without per-frame offscreen `RenderEffect` blur on scrolling lists; automatically downgrades translucent layers to solid tonal under weak-device `liteUiMode`. |
| **Customization** | Acts as the cleanest anchor for user accents, HSV color seeds, custom wallpapers (glass panels preserve readability over user photos), corner radius overrides (`0–32 dp`), and interchangeable hero styles (`Orb`, `Button`, `Squircle`, `Toggle`, `Minimal`). |
| **Long-Term Maintainability** | Clean separation between semantic surface roles (`NebulaColors`), direction behavior tokens (`DesignDirection`), shape geometry (`NebulaShapes`), and contrast safety (`ContrastGuard`) ensures future screens inherit accessible polish automatically. |
