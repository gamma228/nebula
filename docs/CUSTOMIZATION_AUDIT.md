# Nebula UI Customization Audit

**Document Version:** 1.0.0  
**Target Milestone:** C1 (Audit and Research)  
**Date:** 2026-11-22  

---

## 1. Executive Summary

This audit assesses the existing UI theming, styling, and visual architecture of the Nebula Android application (`app.nebula.vpn`). It catalogs:
1. What is currently configurable via `ThemeConfig`, `SettingsDataStore`, and Room database.
2. What is hardcoded across screens and reusable components.
3. How colors, sizes, shapes, spacings, and typography tokens flow from the theme engine to the UI.
4. Specific hardcoded values that must be migrated into dynamic theme tokens in Milestone C2–C5.

---

## 2. Existing Theming Architecture

### 2.1 State Storage & Injection
- **Data Model:** `core/src/main/kotlin/app/nebula/vpn/core/model/ThemeConfig.kt`
  - Defines `ThemeConfig` with: `presetId`, `mode` (`LIGHT`, `DARK`, `AMOLED`, `SYSTEM`), `primaryColorHex`, `accentColorHex`, `surfaceColorHex`, `backgroundColorHex`, `cornerRadiusDp`, `buttonShape` (`ROUNDED`, `SQUIRCLE`, `SHARP`), `neonBordersEnabled`, `glassBlurEnabled`, `reduceMotion`, `hapticFeedbackEnabled`, `fontScale`, `backgroundType`, `backgroundImageUri`, `backgroundBlurRadius`, `backgroundDimAlpha`.
- **Persistence:**
  - `ThemeRepository.kt` stores the active theme as JSON in `SettingsRepository` (DataStore), and custom user themes in Room `ThemeDao` / `ThemeEntity`.
- **Compose Token Distribution:**
  - `Theme.kt`: Provides `LocalThemeConfig`, `LocalNebulaColors`, `LocalNebulaSpacing`, `LocalNebulaShapes`, `LocalNebulaMotion`, `LocalReduceMotion`, and `LocalNebulaTypography` via `CompositionLocalProvider`.
  - Wraps content in Material 3 `MaterialTheme` with derived `ColorScheme`, `Shapes`, and `Typography`.

---

## 3. Audit of Configurable vs. Hardcoded Elements

### 3.1 Color System
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Theme Presets** | 4 presets (`emerald_cyber`, `oled_crimson`, `cyber_violet`, `monochrome`) | Limited palette variety; hardcoded color constants in `Theme.kt`. Needs expansion to 10+ diverse presets. |
| **Theme Mode** | AMOLED, DARK, LIGHT, SYSTEM | Supported, but luminance contrast between text and background is not dynamically guarded. |
| **Custom Colors** | HSL sliders for Primary & Accent | Only primary and accent can be customized. Surface, background, elevated surface, and border colors are auto-derived or hardcoded. |
| **Hardcoded Color Invocations** | Spread across screens | `SettingsScreen.kt` directly uses `EmeraldGreen`, `MintTeal`, `StatusRed`, `Color(0xFFFFB703)`, `Color(0xFF3B82F6)` instead of tokens. `ToolsScreen.kt` hardcodes log level colors. |
| **Contrast Guard** | None | User-picked primary/accent colors can lead to unreadable text on low-contrast backgrounds (violating WCAG AA 4.5:1 / 3:1). |

### 3.2 Shapes & Corner Radii
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Corner Radius Token** | `buttonShape` enum maps to 3 hardcoded sets (ROUNDED: 24dp card / 50% button; SQUIRCLE: 16dp card / 14dp button; SHARP: 4dp card / 4dp button) | `ThemeConfig.cornerRadiusDp` is ignored. No smooth corner slider. |
| **Hardcoded Shapes** | In multiple screens | `SettingNavigationCard` hardcodes `RoundedCornerShape(16.dp)`. `ActiveServerCard` in `HomeScreen` hardcodes `RoundedCornerShape(4.dp)`. `ToolsScreen` traffic list hardcodes `RoundedCornerShape(8.dp)`. |
| **Per-Component Shapes** | Fixed | Cannot independently tune card radius vs button radius vs chip radius. |

### 3.3 Typography & Text Sizing
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Font Family** | Strictly `FontFamily.Default` across all styles | No bundled Cyrillic/Latin variable font. No user-imported font (.ttf/.otf) support. |
| **Monospace Font** | Hardcoded `FontFamily.Monospace` in `ToolsScreen.kt` | No choice of monospace font for diagnostic logs. |
| **Font Scale** | `ThemeConfig.fontScale` exists in data model | Not wired to `NebulaTypographyTokens`. Typography uses fixed `sp` sizes (e.g., `fontSize = 14.sp`, `12.sp`). |
| **Hardcoded Font Sizes** | Pervasive across screens | `HomeScreen.kt` has `letterSpacing = 2.sp`, `1.sp`. `SettingsScreen.kt` has `fontSize = 14.sp`, `13.sp`, `12.sp`, `11.sp`, `10.sp`. `ServersScreen.kt` has `fontSize = 11.sp`. |

### 3.4 Spacing, Density & Scale
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Spacing Tokens** | Static `NebulaSpacing(xxs=4.dp, xs=8.dp, sm=12.dp, md=16.dp, lg=24.dp, xl=32.dp)` | No density modes (Compact, Comfortable, Spacious). |
| **Global UI Scale** | None | Whole-app UI scale factor slider (0.85x – 1.30x) missing. |
| **Server Card Row Height** | Hardcoded `height(64.dp)` in `NebulaServerCard.kt` | Density does not scale row height or padding. |
| **Card Padding** | Hardcoded `padding(horizontal = 16.dp, vertical = 14.dp)` in settings cards | Fixed irrespective of screen size or user preference. |

### 3.5 Connect Control (Centerpiece)
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Style Choices** | Only `NebulaOrb` (Quantum Reactor) | No alternatives (Large Round Button, Rounded Square / Squircle, Pill Toggle, Minimal Switch). |
| **Size** | Hardcoded `190.dp` / `180.dp` | No size scaling slider (70% – 140%). |
| **Glow & Aura** | Fixed radial gradient glow in Canvas | Intensity and glow toggle not customizable. |
| **Touch Target** | Fixed size | Must guarantee $\ge 48\text{dp}$ touch target safety invariant. |

### 3.6 Home Screen Layout & Modularity
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Module Ordering** | Hardcoded vertical column: Title -> StatusHeader -> Orb -> TrafficChart -> ServerCard -> SubCard | Fixed layout. User cannot reorder or prioritize components. |
| **Show / Hide Modules** | Bandwidth chart animated only on connection | User cannot hide speed chart, telemetry header, or subscription card. |
| **Layout Presets** | None | No 1-tap presets like "Minimal", "Classic", "Dashboard". |

### 3.7 Navigation Bar & Shell
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Navigation Tabs** | Hardcoded 5 tabs: Home, Servers, Routing, Tools, Settings | Order cannot be changed. Non-essential tabs cannot be hidden. |
| **Navigation Style** | Standard Material 3 `NavigationBar` | No Floating Pill, Icon-only, or Compact style. |
| **Screen Size Adaptation** | Standard bottom bar on all devices | No Navigation Rail on tablets, foldables, or landscape orientation. |

### 3.8 Surfaces, Glass & Blur
| Feature | Current State | Audit Finding / Gap |
| :--- | :--- | :--- |
| **Wallpaper Support** | Coil `AsyncImage` with blur and scrim alpha | Well-implemented in `MainActivity.kt`. |
| **Card Glass Effect** | Cards use opaque `colors.surface` | `glassBlurEnabled` not applied to cards or panels. |
| **Low-RAM Fallback** | None | Expensive `RenderEffect` can cause frame drops on low-RAM devices; needs automatic Lite UI mode. |

---

## 4. Comprehensive Catalog of Hardcoded Values to Tokenize

### 4.1 Component Dimensions & Spacings
1. `NebulaOrb`: Fixed `190.dp` -> Token `theme.connectControlScale` $\times$ `180.dp` ($\ge 48\text{dp}$).
2. `NebulaServerCard`: Fixed `height(64.dp)` -> Token `density.serverCardHeight` (54dp compact, 64dp normal, 74dp spacious).
3. `SettingNavigationCard`: Fixed `padding(horizontal = 16.dp, vertical = 14.dp)` -> Token `density.cardPadding`.
4. `SettingNavigationCard`: Fixed icon container `38.dp` and radius `10.dp` -> Token `density.iconContainerSize` and `theme.chipRadius`.
5. `NebulaStatusHeader`: Fixed divider height `28.dp` -> Token `density.dividerHeight`.
6. `NebulaTrafficChart`: Fixed height `120.dp` -> Token `density.chartHeight`.

### 4.2 Borders & Outlines
1. `NebulaServerCard`: Hardcoded `border(if (isSelected) 1.5.dp else 1.dp, ...)` -> Token `theme.borderWidth` (0.5dp, 1dp, 1.5dp, 2dp).
2. Card borders: Hardcoded `border(1.dp, colors.borderSubtle, shapes.card)` -> Token `theme.cardBorderWidth` and `theme.borderStyle`.
3. Neon border glow: Hardcoded alpha `0.45f` -> Token `theme.neonBorderAlpha`.

### 4.3 Typography
1. Fixed font family: Hardcoded `FontFamily.Default` -> Token `theme.fontFamily` (System, Bundled variable fonts, Custom font).
2. Monospace logs: Hardcoded `FontFamily.Monospace` -> Token `theme.monospaceFontFamily`.
3. Fixed sp sizes: All 11 TextStyle tokens in `NebulaTypographyTokens` must be scaled by `theme.fontScale`.
4. Letter spacing: Scaled by `theme.letterSpacingMultiplier`.

### 4.4 Colors
1. `SettingsScreen.kt`: Direct references to `EmeraldGreen`, `MintTeal`, `StatusRed`, `Color(0xFFFFB703)`, `Color(0xFF3B82F6)` -> Replace with `NebulaTheme.colors.primary`, `accent`, `statusError`, `statusWarning`, `secondary`.
2. Dialog backgrounds & scrims: Hardcoded `Color(0xCC000000)` -> Token `theme.scrimColor`.

---

## 5. Architectural Invariants for Customization Engine
1. **Zero ANR / Zero Main-Thread I/O:** Theme model serialization, font validation, and wallpaper bitmap loading must occur on background dispatchers (`Dispatchers.IO` / `Dispatchers.Default`).
2. **Recomposition Stability:** Theme tokens provided via `@Immutable` data classes in `CompositionLocalProvider`. Changing theme state must not trigger unbounded recomposition storms.
3. **Safety Fallbacks:**
   - Maximum/minimum clamps on all numeric tokens (font scale 0.85x – 1.5x, UI scale 0.85x – 1.3x, corner radius 0dp – 32dp).
   - "Apply for 10 seconds, keep?" confirmation dialog for extreme scale or font changes.
   - Startup crash guard automatically reverting to default preset if app crashes during startup twice consecutively.
   - External reset action (long-press on version label in Settings or emergency intent).
4. **License Integrity:** All third-party concepts from GPL apps are used as ideas only; zero GPL code copied. All bundled fonts/assets must be under permissive licenses (OFL, Apache-2.0, MIT) and recorded in `THIRD_PARTY_NOTICES.md`.
