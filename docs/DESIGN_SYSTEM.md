# Nebula Android — Design System Specification

> **Package:** `app.nebula.vpn.ui.theme` (`Theme.kt`, `NebulaColors.kt`, `NebulaSpacing.kt`, `NebulaShapes.kt`, `NebulaTypography.kt`, `NebulaMotion.kt`, `NebulaIcons.kt`, `FontLoader.kt`) + `:core` (`ThemeConfig.kt`, `ContrastGuard.kt`)
> **Verified Inspection:** Debug Design Lab (`app/src/debug/.../DesignLabScreen.kt`), Light/Dark/AMOLED states on `emulator-5554` (`720×1600 @ 320dpi`).

---

## 1. Color System & Contrast Guard

All surface/foreground pairs pass through `ContrastGuard` (`core/theme/ContrastGuard.kt`) at runtime:
- **Body / Small Text & Muted Copy:** Minimum `4.5:1` WCAG AA enforced (`ensureTextContrast` & `tuneAccentForBackground`).
- **Large Text, Icons & Interactive Controls:** Minimum `3.0:1` enforced (`ensureControlContrast` & `tuneAccentForBackground`).
- **Tonal Generation:** `ContrastGuard.generateTonalPalette(primarySeedHex, accentSeedHex, surfaceHex, isDark)` generates cohesive `primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, `secondary`, `onSecondary`, `secondaryContainer`, `onSecondaryContainer`, and `mutedText` tokens from any custom seed or Android 12+ Material You dynamic scheme (`dynamicDarkColorScheme` / `dynamicLightColorScheme`).

### 1.1 Surface & Canvas Roles (Default / Direction Baselines)

| Role | Light (`AURORA_GLASS` / `CLEAN_MONO` / `SOFT_MATERIAL`) | Dark (`AURORA_GLASS` / `CLEAN_MONO` / `SOFT_MATERIAL`) | AMOLED (All Directions) |
|---|---|---|---|
| `background` | `#F1F5F9` / `#FAFAFA` / `#F7F5FA` | `#0B111E` / `#0D0E12` / `#13131A` | `#000000` |
| `surface` | `#FFFFFF` | `#131C2E` / `#15171E` / `#1C1D26` | `#0A101B` / `#0B0C0F` / `#0F1016` |
| `surfaceElevated` | `#E6EEF7` / `#F0F0F3` / `#EDE9F5` | `#1B2740` / `#1E212B` / `#262834` | `#121C2E` / `#14161C` / `#1A1B24` |
| `surfaceContainerHigh` | `#DAE5F2` / `#E4E4E9` / `#E2DCF0` | `#22314F` / `#282C38` / `#303342` | `#1A2740` / `#1E212A` / `#242632` |
| `surfaceSubtle` | `55%` blend of `surface` over `background` | `55%` blend of `surface` over `background` | `55%` blend over `#000000` |
| `surfaceGlass` | `surface.copy(alpha = glassContainerAlpha)` (default `0.84f`, clamped `0.60f..0.96f`; falls back to `surfaceElevated` under `liteUiMode`) | Same | Same |

### 1.2 Brand, Semantic & Connection State Tokens

| Token Group | Light Baseline (Contrast-Tuned) | Dark / AMOLED Baseline (Contrast-Tuned) | Purpose |
|---|---|---|---|
| `primary` / `onPrimary` | Tuned `>= 3.0:1` vs `surface`; `Clean Mono` forced to `#111827` | `#24E5A9` / `#0A0F14` (`11.78:1` on Aurora Dark) | Main CTAs, active borders, hero highlight |
| `secondary` / `accent` | `#5CC8FF` / `#7C8CFF` tuned `>= 3.0:1` vs `surface` | `#5CC8FF` / `#7C8CFF` (`6.46:1` on primary) | Focus indicators, active timers, badges |
| `statusOk` / `statusOkContainer` | Tuned from `#077A5C` (`>= 4.5:1`; `#FFFFFF` ink `5.35:1`) | `#24E5A9` / `28%` container | Healthy tunnel, low ping (`< 150 ms`) |
| `statusWarning` / `statusWarningContainer` | Tuned from `#A15C07` (`>= 4.5:1`) | `#FBBF24` / `28%` container | Moderate latency (`150–400 ms`), degraded tunnel, no-cert alert |
| `statusError` / `statusErrorContainer` | Tuned from `#C81E37` (`>= 4.5:1`; `#FFFFFF` ink) | `#FB7185` / `28%` container | Failed handshake, no-TLS danger, destructive confirm |
| `connDisconnected` | `#64748B` (tuned `>= 3.0:1` on surface) | `#94A3B8` | Idle / standby status pill & orb |
| `connConnecting` | `accent` | `#5CC8FF` | Connecting / reconnecting state |
| `connConnected` | `statusOk` | `statusOk` (`#24E5A9`) | Encrypted active tunnel |
| `connDegraded` | `statusWarning` | `statusWarning` (`#FBBF24`) | Connected with 0 traffic stall |
| `connError` | `statusError` | `statusError` (`#FB7185`) | Connection failure / timeout |
| `chartDownload` / `chartUpload` | `statusOk` / `#4F46E5` (or `#6B7280` Mono) | `statusOk` / `accent` (or `#818CF8` Soft / `#9CA3AF` Mono) | Live dual-line speed chart (`NebulaTrafficChart`) |
| `textPrimary` / `textSecondary` / `textMuted` | `#0F172A` / `#334155` (`10.35:1`) / `#526075` (`6.39:1`) | `#F8FAFC` (`16.28:1`) / `#CBD5E1` / `#94A3B8` (`>= 4.5:1`) | Body hierarchy enforced across all backgrounds |

---

## 2. Spacing — Consistent `4.dp` Grid (`NebulaSpacing.kt`)

All layout spacing snaps to exact multiples of `4.dp` via `snap4dp(...)` across three density profiles (`CardDensity.COMPACT`, `COMFORTABLE`, `SPACIOUS`) and user UI scale (`0.85f..1.30f`):

| Token | Compact (`1.0x`) | Comfortable (Default `1.0x`) | Spacious (`1.0x`) | Usage |
|---|---|---|---|---|
| `xxs` | `4.dp` | `4.dp` | `4.dp` | Tight badge gaps, inline icon-text gaps |
| `xs` | `8.dp` | `8.dp` | `12.dp` | Telemetry cell gaps, button row gaps |
| `sm` | `12.dp` | `12.dp` | `16.dp` | Inner card gaps, section spacing |
| `md` | `12.dp` | `16.dp` | `20.dp` | Standard screen horizontal & card padding |
| `mlg` | `16.dp` | `20.dp` | `24.dp` | Group separations |
| `lg` | `20.dp` | `24.dp` | `28.dp` | Empty state illustration margins |
| `xl` | `24.dp` | `32.dp` | `36.dp` | Bottom scroll breathing space |
| `xxl` / `xxxl` | `32.dp` / `40.dp` | `40.dp` / `48.dp` | `44.dp` / `52.dp` | Hero padding & header anchors |
| **`minTouchTarget`** | **`48.dp`** | **`48.dp`** | **`48.dp`** | Hard accessibility minimum on EVERY clickable button, icon button, switch, tab, and row |
| `serverCardMinHeight` | `64.dp` | `72.dp` | `80.dp` | Two-tier server list card minimum height |
| `iconContainerSize` | `36.dp` | `40.dp` | `44.dp` | Flag/icon rounded badge container |
| `chartHeight` | `100.dp` | `120.dp` | `140.dp` | Sparkline / live throughput container |

---

## 3. Shapes (`NebulaShapes.kt`)

- **Fixed Scale Anchors:** `xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `xl = 24.dp`, `pill = 50%`.
- **Shape Modes & User Overrides** (`cornerRadiusDp` clamped `0..32`, individual overrides for `card`, `button`, `chip`):

| Shape Token | `SHARP` (`CLEAN_MONO`) | `SQUIRCLE` (`AURORA_GLASS` `20dp`) | `ROUNDED` (`16dp`+) | `PILL` (`SOFT_MATERIAL` `24dp`) |
|---|---|---|---|---|
| `card` | `min(6, r).dp` (`6.dp`) | `r.dp` (`20.dp`) | `max(18, r).dp` | `max(20, r).dp` (`24.dp`) |
| `button` | `4.dp` | `max(6, r - 2).dp` (`18.dp`) | `50%` (pill) | `50%` (pill) |
| `chip` | `4.dp` | `max(6, r/2 + 2).dp` (`12.dp`) | `50%` (pill) | `50%` (pill) |
| `bottomSheet` | `8.dp` top corners | `24.dp` top corners | `28.dp` top corners | `28.dp` top corners |
| `dialog` | `8.dp` | `min(32, r + 4).dp` (`24.dp`) | `28.dp` | `28.dp` |

---

## 4. Elevation, Borders, Glow & Shadows (`NebulaSurface.kt`)

Nebula minimizes expensive elevation shadows across dark screens and separates layers cleanly by direction:
- **`SurfaceStyle.GLASS` (`Aurora Glass`):** Uses `surfaceGlass` translucent fill (`alpha = 0.84f`), `1.dp` border (`0x1EFFFFFF` dark / `0xFFE2E8F0` light), and a 2-px top-edge specular gradient highlight (`glassHighlight -> Transparent`) via lightweight `drawBehind`. Blur radius is clamped (`0..24`), and heavy blur automatically downgrades to solid tonal under `liteUiMode`.
- **`SurfaceStyle.OUTLINED` (`Clean Mono`):** Uses solid `surface`, `max(1.dp, borderWidth)` strong hairline border (`borderStrong`), `0.dp` drop shadow, and `0.0f` orb glow intensity.
- **`SurfaceStyle.TONAL` (`Soft Material`):** Uses Material 3 tonal step (`surfaceElevated` unselected, `primaryContainer` selected) with `0.dp` default border and gentle surface elevation (`0..16 dp` user-configurable).
- **`SurfaceStyle.NEON_MINIMAL`:** Uses solid dark surface with `primary.copy(alpha = 0.55f)` outline stroke.
- **Active Selection Border:** `max(1.5.dp, shapes.borderWidth)` colored in `colors.primary`.

---

## 5. Typography & Bundled Fonts (`NebulaTypography.kt`, `FontLoader.kt`)

### 5.1 Bundled Open-Source Variable Fonts (`app/src/main/res/font/`)

| Font Asset | Axis Support (API 26+) | Glyph Coverage | License |
|---|---|---|---|
| `inter_variable.ttf` | Variable `opsz` (`14..32`), `wght` (`400`, `500`, `600`, `700` mapped via `FontVariation.weight`) | `2,818` BMP glyphs: full Latin, Russian Cyrillic, Ukrainian (`ЄІЇҐ`), German (`ÄÖÜß`) | **SIL OFL-1.1** (`THIRD_PARTY_NOTICES.md`) |
| `jetbrains_mono_variable.ttf` | Variable `wght` (`400`, `500`, `600`) mapped via `FontVariation.weight` | `976` BMP glyphs: Cyrillic + Latin monospace with strict **`tnum` tabular numerals** | **SIL OFL-1.1** (`THIRD_PARTY_NOTICES.md`) |

- Zero external network font fetching — 100% bundled offline in APK.
- Custom `.ttf`/`.otf` import remains supported via `FontLoader` on `Dispatchers.IO` (`15 MB` cap + SFNT magic byte check).
- User adjustments supported with safe clamping: `fontScale` (`0.85f..1.50f`), `fontWeightOffset` (`-200..+200` clamped `300..800`), `lineHeightScale` (`0.80f..1.50f`), `letterSpacingScale` (`0.70f..1.50f`).

### 5.2 Complete Type Scale (`fontScale = 1.0f`)

| Role | Base Size / Line Height | Weight | Features / Tracking | Usage |
|---|---|---|---|---|
| `displayLarge` | `32.sp` / `40.sp` | Bold (`700`) | `-0.5.sp` letter spacing | Onboarding hero headers |
| `displayMedium` | `24.sp` / `32.sp` | Bold (`700`) | `-0.25.sp` letter spacing | Top-level Screen titles |
| `titleLarge` | `20.sp` / `26.sp` | SemiBold (`600`) | — | Sub-screen headers, Bottom Sheet titles, Dialog titles |
| `titleMedium` | `16.sp` / `22.sp` | SemiBold (`600`) | — | Active server banner, error titles |
| `titleSmall` | `14.sp` / `20.sp` | Medium (`500`) / SemiBold | — | Server card node names, settings row titles |
| `bodyLarge` | `15.sp` / `22.sp` | Regular (`400`) | — | Primary dialog body copy |
| `bodyMedium` | `13.sp` / `18.sp` | Regular (`400`) | — | Subtitles, banners, descriptions |
| `bodySmall` | `12.sp` / `16.sp` | Regular (`400`) | — | Helper captions, subscription expiry metadata |
| `labelLarge` | `13.sp` / `18.sp` | SemiBold (`600`) | `0.1.sp` letter spacing | Primary/Secondary/Outlined/Danger button labels |
| `labelMedium` | `12.sp` / `16.sp` | Medium (`500`) | — | Chips, 4-tab segmented bars, nav hints |
| `labelSmall` | `11.sp` / `14.sp` | Medium (`500`) | — | Uppercase section headers, telemetry labels |
| `telemetryValue` | `15.sp` (Header: `14.sp`) / `20.sp` | SemiBold (`600`) | `fontFeatureSettings = "tnum"` | Live `DOWN`, `UP`, `TIME`, `PING` digits (zero jitter when digits tick) |
| `telemetryMono` | `12.sp` / `16.sp` | SemiBold (`600`) | Monospace + `tnum` | IP/ports (`198.51.100.42:443`), `VLESS`, `38 ms` badges |
| `logMonospace` | `12.sp` / `17.sp` | Regular (`400`) | Monospace + `tnum` | Virtualized core/tunnel logs |

---

## 6. Iconography (`NebulaIcons.kt`)

- **Supported Styles (`IconStyle`):** `ROUNDED` (Aurora Glass & Soft Material), `OUTLINED` (Clean Mono), `SHARP`, `FILLED`.
- **Standardized Sizes (scalable `0.85x..1.25x`):**
  - `small = 16.dp` (inline check, chip icons, compact telemetry arrows)
  - `medium = 20.dp` (row leading icons, toolbar icon buttons inside `48.dp` hit boxes)
  - `large = 24.dp` (bottom navigation & navigation rail destinations)
  - `hero = 36.dp` (center connect control emblem & modal headers)
- **Active vs. Inactive Navigation Rules:** Unselected top-level navigation icons resolve outlined (`active = false`) while the selected tab fills (`active = true`) inside the active pill indicator (`NavigationBar` / `NavigationRail`).
- **Mirrored Icons:** Navigation arrows (`BACK`) resolve strictly via `Icons.AutoMirrored.*` so RTL locales flip automatically.

---

## 7. Motion Architecture & Budgets (`NebulaMotion.kt`)

- **Modes:** `FULL` (default on standard hardware), `REDUCED` (automatic under `liteUiMode` or user choice), `OFF` (instantaneous `snap()` transitions). Automatically mirrors Android system setting `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` via `isSystemRemoveAnimationsEnabled(context)`.
- **Durations (clamped multiplier `0.5x..1.5x`):**
  - `durationPress = 110 ms` (`60 ms` Reduced, `0 ms` Off)
  - `durationSelection = 180 ms` (`110 ms` Reduced, `0 ms` Off)
  - `durationCard = 240 ms` (`140 ms` Reduced, `0 ms` Off)
  - `durationState = 340 ms` (`160 ms` Reduced, `0 ms` Off)
  - `durationAmbientPulse = 2600 ms` (**`0 ms` in Reduced and Off modes** — zero background ambient loops!)
- **Easings & Springs:**
  - `easingStandard`: `CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)`
  - `easingExpressive`: `CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)`
  - `easingEnter`: `CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)`
  - `snappySpring()`: `dampingRatio = 0.78f`, `stiffness = 520f`
  - `gentleSpring()`: `dampingRatio = 0.85f`, `stiffness = 320f`
- **Performance Budgets:**
  - Pre-allocated `Path()` instances in `NebulaTrafficChart` & `NebulaSparkline` — zero per-frame allocations inside `Canvas`.
  - No `BlurMaskFilter` or `RenderEffect` shaders inside scrolling `LazyColumn` items (`NebulaServerCard`, `NebulaSurfaceCard`).
  - All infinite transitions (`NebulaOrb`, `NebulaConnectControl`, `NebulaSkeletonLoader`) are gated on `LocalAmbientAnimationsActive` (reacting automatically to `Lifecycle.State.STARTED`, `PowerManager.isInteractive`, `liteUiMode`, `motionMode`, and `ANIMATOR_DURATION_SCALE`).

### 7.1 R5–R7 Accessibility, Scaling & Performance Refinements

- **Font Scale Compounding Guard (`Theme.kt`):** Prevents Android Accessibility `LocalDensity.current.fontScale` and Nebula `ThemeConfig.fontScale` from multiplying past readable bounds by capping `(sysScale * themeScale)` to `0.85f..1.55f`.
- **Responsive Large-Font Telemetry & Headers:** At combined scale `>= 1.25x`, `NebulaStatusHeader` automatically switches from a 4-column bar to a `2x2` grid (`DOWN | UP` above `TIME | PING`), while `ServersScreen` uses `FlowRow` so localized (`RU`/`DE`) and `150%` titles never ellipsize next to the 4 `48.dp` toolbar actions.
- **Baseline Profile & StrictMode:** [`app/src/main/baseline-prof.txt`](../app/src/main/baseline-prof.txt) embeds `assets/dexopt/baseline.prof` (`6,741 B`) into all release APKs, paired with async `LibboxCore` setup (`Dispatchers.IO`) and in-memory `FontLoader` reads (`0` app-owned StrictMode violations in Debug audit).

---

## 8. Component Library (`app/src/main/java/app/nebula/vpn/ui/components/`)

| Category | Reusable Components | Highlights |
|---|---|---|
| **Hero & Telemetry** | `NebulaConnectHero`, `NebulaConnectControl`, `NebulaOrb`, `NebulaStatusPill`, `NebulaStatusHeader`, `NebulaTrafficWidget`, `NebulaTrafficChart`, `NebulaSparkline` | 5 distinct hero visualizers, `tnum` 4-col tabular telemetry bar, 30s responsive dual-line chart |
| **Containers & Lists** | `NebulaSurfaceCard`, `NebulaServerCard`, `NebulaListRow`, `NebulaSectionHeader` | Two-tier server cards (flag, 2-line node name, protocol chip, subscription label, security alert pill, ping badge, `48.dp` favorite/menu icons) |
| **Buttons & Controls** | `NebulaPrimaryButton`, `NebulaSecondaryButton`, `NebulaOutlinedButton`, `NebulaDangerButton`, `NebulaIconButton`, `NebulaSegmentedTabs`, `NebulaFilterChip`, `NebulaSwitch`, `NebulaSlider`, `NebulaTabRow`, `NebulaColorPicker` | Unified `>= 48.dp` touch target guarantee, press micro-scale, accessible loading contrast, icon-hugged notification dot |
| **Navigation & Overlays** | `NebulaTopBar`, `NebulaBottomNav`, `NebulaNavigationRail`, `NebulaBottomSheetHeader`, `NebulaConfirmationDialog`, `NebulaBanner`, `NebulaSnackbar` | Edge-to-edge `WindowInsets` support, classic/floating-pill/icon-only bottom bars, medium/expanded rail, tonal/error banners |
| **States** | `NebulaEmptyState`, `NebulaErrorState`, `NebulaSkeletonLoader`, `NebulaServerRowSkeleton` | Direction-aware geometric canvas empty emblem, actionable error cards, animated shimmer skeletons |

### 8.1 Debug-Only Design Lab (`R2.5`)

- Implemented via build-variant source set isolation (`src/debug/java/app/nebula/vpn/ui/designlab/DesignLabScreen.kt` vs zero-op stub in `src/release/java/app/nebula/vpn/ui/designlab/DesignLabScreen.kt`), plus `BuildConfig.DEBUG` gates in `MainActivity.kt` and `SettingsScreen.kt`.
- Deep-linkable in debug builds via `adb shell am start -a android.intent.action.VIEW -n app.nebula.vpn/.ui.MainActivity -d 'nebula://designlab?direction=aurora_glass&mode=dark&tab=components'`.
- Verified visual screenshots archived in `docs/design/design_lab/` (`01`–`19`) and `docs/design/directions/`.
