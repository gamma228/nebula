# Reference Architecture & Customization Benchmark

**Document Version:** 1.0.0  
**Target Milestone:** C1 (Audit and Research)  
**Date:** 2026-11-22  

---

## 1. Executive Summary & Legal Guardrails

This document benchmarks customization paradigms in leading modern proxy and VPN clients, as well as flagship Material 3 Android applications. 

### Hard License Guardrail
- **GPL/AGPL Projects (FlClashX, Hiddify, v2rayNG, NekoBox, sing-box-for-android):** Analyzed strictly as **IDEAS AND UX CONCEPTS ONLY**. Under NO circumstances is any code, asset, or binary directly copied or ported from GPL/AGPL repositories into Nebula.
- **Permissive / Open-Source Projects (Apache-2.0, MIT, BSD, OFL):** Permitted for direct integration or adaptation, provided notices and licenses are documented in `THIRD_PARTY_NOTICES.md`.
- **Proprietary Applications (INCY):** Studied from public UI/UX reviews and screenshots for aesthetic feel, latency display, and minimal battery consumption.

---

## 2. Competitive Landscape & Customization Matrix

| Client / Reference | Core / Framework | License | Primary Customization Strengths | Key Weaknesses |
| :--- | :--- | :--- | :--- | :--- |
| **FlClash / FlClashX** | Flutter (Clash Meta) | GPL-3.0 (Ideas only) | Highly modular dashboard; drag-and-drop widget arrangement; custom background blur; seed color picker; navigation rail support. | Heavy Flutter engine footprint; complex nested config menus; high memory consumption on low-end devices. |
| **Hiddify** | Flutter (sing-box) | GPL-3.0 (Ideas only) | Modern UI presets (Nord, Cyberpunk, AMOLED); font size scaling; dynamic color harmonizer; quick theme switching. | UI micro-stutters during rapid animations; large APK size; complex settings hierarchy. |
| **v2rayNG / Forks (Matsuri, NekoBox)** | Android Native Kotlin (Xray/sing-box) | GPL-3.0 (Ideas only) | Monospace logs viewer; custom font file loader; server card density options; rule group reordering. | Dated Holo/Material 2 legacy UI; visual fragmentation; lacking edge-to-edge polish. |
| **INCY** | Native Android / Kotlin | Proprietary (Ideas only) | Ultra-minimalist connection button; micro-haptics; clean latency badges; high power efficiency; distraction-free dashboard. | Almost zero customization: fixed colors, fixed layout, no theme presets, no font controls. |
| **SagerNet / sing-box Android** | Kotlin + Go (sing-box) | GPL-3.0 (Ideas only) | Native Material You dynamic theming; AMOLED black mode toggle; basic log viewer. | Barebones customization; no layout flexibility; fixed rectangular cards. |
| **Material 3 Showcase Apps (Now in Android, ReadYou)** | Jetpack Compose | Apache-2.0 (Permissible) | WCAG AA contrast ratio harmonizer; responsive layout grids (WindowSizeClass); navigation rail for foldables/tablets; fluid state transitions. | Not proxy-specific; requires custom tailoring to connection telemetry and server lists. |

---

## 3. Feature Comparison & Prioritization Table

| Customization Feature | Seen in Clients | Effort | Priority | Nebula Implementation Strategy |
| :--- | :--- | :--- | :--- | :--- |
| **Color Presets Gallery (10+ themes)** | Hiddify, FlClash | Medium | **MUST (P0)** | Built-in gallery of 12 distinct curated palettes (AMOLED, Dark, Light) with real-time preview cards. |
| **WCAG AA Dynamic Contrast Guard** | Material 3 Spec | Medium | **MUST (P0)** | Algorithmic contrast calculator adjusting foreground luminance automatically when seed colors conflict. |
| **Connect Control Styles** | INCY, FlClash | Medium | **MUST (P0)** | 5 styles: Classic Quantum Orb, Large Round Button, Squircle Reactor, Pill Toggle, Minimal Switch. Scalable 70%–140%, $\ge 48\text{dp}$ touch target safety floor. |
| **Corner Radius & Shape Tokens** | FlClash, v2rayNG | Low | **MUST (P0)** | Unified corner radius scale (0dp to 28dp) applying seamlessly to cards, buttons, chips, and dialogs. |
| **Home Layout Modularity** | FlClash | Medium | **MUST (P0)** | Enable reordering and show/hide of modules (Server Card, Telemetry Header, Bandwidth Chart, Duration, Subscriptions). Layout presets: Minimal, Classic, Dashboard. |
| **Card Density & Global UI Scale** | v2rayNG, FlClash | Medium | **MUST (P0)** | Density modes (Compact, Comfortable, Spacious) + Global UI scale factor slider (0.85x – 1.30x) with extreme scale protection. |
| **Typography & Variable Fonts** | Hiddify, v2rayNG | Medium | **MUST (P0)** | Bundle high-quality variable font with full Latin & Cyrillic coverage (OFL/Apache-2.0). Support custom TTF/OTF file import with background validation and fallback. Monospace choice for logs. |
| **Navigation Bar Customization** | FlClash, Material 3 | Medium | **MUST (P0)** | Navigation styles (Classic, Floating Pill, Icon-only, Compact). Hideable non-essential tabs (Home & Settings permanent). Navigation Rail for tablets/landscape. |
| **Theme Import / Export (`.nebulatheme`)** | Hiddify, FlClash | Medium | **MUST (P0)** | Strict JSON schema serialization, payload validation, sanitization (no external URLs/scripts), share sheet integration. |
| **Safety Net (10s Keep Dialog & Crash Guard)** | Windows / macOS display settings | Medium | **MUST (P0)** | "Apply for 10 seconds, keep?" confirmation for risky scaling/fonts; startup crash guard resetting to default preset upon 2 crashes; outside emergency reset. |
| **Glass / Blur Surfaces & Lite UI Mode** | FlClash | Low | **SHOULD (P1)** | Semi-transparent frosted glass cards over wallpaper with RenderEffect where supported; auto Lite UI on low RAM ($\le 3\text{GB}$). |
| **Lists Customization (Servers / Rules)** | v2rayNG, FlClash | Low | **SHOULD (P1)** | Row density, show/hide badges (ping, protocol, TLS security badge, country flag), flag emoji vs country code. |
| **App Launcher Icon Aliases** | Hiddify | Low | **SHOULD (P1)** | Built-in activity-alias switcher with multiple color variations and stealth icon. |
| **Home Screen Glance Widget Themed** | Material 3 Spec | High | **DEFERRED (P2)** | Optional feature per prompt; basic widget exists, deep theme sync deferred to preserve context and test budget. |
| **Dynamic App Shortcuts Reordering** | Android Spec | High | **DEFERRED (P2)** | Out of core visual scope; existing static shortcuts are stable. |

---

## 4. Architectural Lessons & Best Practices

1. **Avoid Whole-Tree Recompositions:**
   - FlClash suffered from full widget tree rebuilds when updating color pickers in early versions.
   - *Nebula Solution:* Isolate transient slider drags in local Compose `remember` state; update DataStore and Room only on `onValueChangeFinished`. Provide immutable, stable theme token classes (`@Immutable`) via static or memoized `CompositionLocal`.
2. **Prevent ANR on Font Loading:**
   - Loading large 15MB TTF fonts synchronously on the main thread causes instantaneous frame drops and ANR on Android.
   - *Nebula Solution:* Font parsing, glyph verification, and fallback resolution must run on `Dispatchers.IO` inside a supervised coroutine scope. Fallback to `FontFamily.Default` on any parse error.
3. **Contrast Failure Handling:**
   - Picking bright yellow or cyan primary colors in light mode leads to unreadable white-on-cyan button text.
   - *Nebula Solution:* Dynamic luminance thresholding: calculate relative luminance $Y = 0.2126R + 0.7152G + 0.0722B$. If contrast ratio $< 4.5:1$ against surface/background, auto-invert text to deep dark slate `#0B0F14` or darken accent.
4. **Resilient Import/Export Format:**
   - Hiddify config imports occasionally corrupted core settings due to lack of schema versioning.
   - *Nebula Solution:* `.nebulatheme` format contains explicit `version: Int`, schema definition, strict value clamping, and checksum validation.
