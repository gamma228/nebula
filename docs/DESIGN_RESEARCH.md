# Nebula Redesign & Engineering Research (Milestone R1)

**Date:** 2026-11-26  
**Scope:** UX/UI Architecture, Visual Identity, Motion Physics, Accessibility, Modern Jetpack Compose Patterns

---

## 1. Copyright & Clean-Room Research Guardrails
- **Proprietary Applications (INCY, Proton VPN Android UX concepts, Mullvad, Cloudflare WARP, Tailscale, Happ):** Inspected purely through public app-store documentation, screenshots, and UX articles. Zero proprietary icons, assets, illustrations, names, or binary code copied or decompiled.
- **GPL/AGPL Open-Source Clients (Hiddify, FlClashX, v2rayNG, SagerNet sing-box-for-android):** Studied strictly for **architectural UX concepts and interaction ideas only**. Zero source code, XML, shaders, or assets copied into Nebula.
- **Permissive & Official References (Android Developers Guide, Material 3 / M3 Expressive, Now in Android, Apache-2.0 / SIL OFL typography):** Direct adoption of official Compose APIs, Material 3 Expressive patterns, and documented open-license fonts recorded in [THIRD_PARTY_NOTICES.md](file:///C:/Users/User/.gemini/antigravity/scratch/nebula/THIRD_PARTY_NOTICES.md).

---

## 2. Industry & Material 3 Expressive Research Matrix

| Idea | Source | Effort | Value | License restrictions |
| :--- | :--- | :--- | :--- | :--- |
| **Focal Connect Hero with Clear State Readability (Color + Icon + Motion + Subtitle)** | INCY, Proton VPN, Cloudflare WARP | Medium | High | Ideas only (Original Nebula orbital vector artwork & animations authored cleanly) |
| **Compact Telemetry Trio with Tabular Numerals & Live Sparkline** | INCY, FlClashX | Medium | High | Ideas only (Custom Canvas/Compose sparkline & tabular speed formatters) |
| **Signal-Style Ping Bars & Color-Coded Latency Badges (`<100ms / <300ms / Timeout`)** | Hiddify, v2rayNG | Low | High | Ideas only (Clean Material Compose chips) |
| **Collapsible Subscription Groups Showing Used/Total Quota Bar & Days Remaining** | Hiddify, FlClashX | Medium | High | Ideas only (Reuses Nebula's `SubscriptionEntity` metadata cleanly) |
| **Material 3 Expressive Physics Springs (`MotionScheme` / Asymmetric Ease-Out + Morphing Chips)** | Material 3 1.3–1.5 / M3 Expressive | Medium | High | Apache-2.0 AndroidX Material3 patterns & standard Compose `spring` specs |
| **Quick-Action Strip on Home (Switch Server, Routing Profile, Import Sub, Doctor)** | Tailscale, Proton VPN | Low | High | Original Compose action strip replacing hidden nested dialog discovery |
| **Unified Bottom Sheets with Drag Handles Instead of Stark AlertDialogs for Pickers/Forms** | Material 3 Guidelines | Medium | High | Standard Compose `ModalBottomSheet` (Apache-2.0) |
| **Progressive Disclosure Split Buttons & Segmented Controls** | Material 3 Expressive | Low | Medium | Compose `SingleChoiceSegmentedButtonRow` / custom pill groups |
| **Connection Path / Health Checklist with Expandable Fix Rows** | Hiddify, Cloudflare WARP | Medium | High | Ideas only (Feeds Nebula's real `DoctorViewModel` sing-box checks) |
| **Alphabetical / Country-Grouped Server Accordions + Filter Chips (All / Faves / Protocol / Fast)** | Mullvad VPN, Proton VPN | Medium | High | Ideas only (Original Compose sticky group headers & lazy list keys) |
| **Skeleton Shimmer Loading States & Rich Actionable Empty States** | Material 3, Android UX Guide | Low | High | Original Compose shimmer modifier & `NebulaEmptyState` |
| **Two-Pane Responsive Layout (`>= 600dp` Tablets / Foldables / Landscape) + NavigationRail** | Android Adaptive Layout Guide | Medium | High | Apache-2.0 `WindowSizeClass` / width breakpoints |
| **Android 12+ `SplashScreen` API + Animated Brand Entry** | Android Core SplashScreen | Low | Medium | Apache-2.0 `androidx.core:core-splashscreen` |
| **Predictive Back Gesture Opt-In & Seamless Modal/Subscreen Back** | Android 14/15/16 Platform Guide | Low | High | Standard Android manifest `enableOnBackInvokedCallback` + Compose `BackHandler` |
| **Edge-to-Edge WindowInsets Padding (`safeDrawing` / `navigationBars` / `ime`)** | Android Compose Edge-to-Edge | Medium | High | Standard Compose `WindowInsets` APIs |
| **WCAG 2.1/2.2 Algorithmic Contrast Guard + Non-Color State Indicators** | WCAG 2.2 / Android A11y | Medium | Critical | Original Kotlin relative luminance harmonizer in `ContrastGuard` |
| **Adaptive Wallpaper Scrim + Downscaled Image Decode + Lite Mode Fallback** | Material You / Android Perf | Medium | High | Original Compose/Coil bitmap sizing + `ActivityManager.isLowRamDevice` |
| **Hidden Release-Safe Demo Data Mode (7-Tap Trigger)** | Android Developer Options Pattern | Medium | High | Original synthetic fixture manager strictly isolated from sing-box/Room |
| **Virtualized Monospace Log Viewer with Level Filter Pills, Sticky Auto-Scroll & Clear** | v2rayNG, FlClashX | Medium | High | Ideas only (Bounded `ArrayDeque` buffer + `LazyColumn` with `JetBrains Mono`) |
| **Three Built-In Cohesive Design Directions (Aurora Glass, Clean Mono, Soft Material)** | Material 3, Nebula Product Brief | High | High | 100% original Nebula token presets built atop `ThemeConfig` V2 |

---

## 3. Nebula Original Identity Synthesis ("Celestial Precision")
To stand alongside top-tier clients like INCY and Proton VPN without imitating them:
1. **Orbital Hero Geometry (Not Generic Radar Circles):** A calm, mathematically balanced celestial ring & corona reactor whose micro-motion communicates real connection physics (breath when idle, orbital acceleration during handshake, calm luminous lock when encrypted, clear amber warning ring when degraded).
2. **Deliberate Spatial Breathing Room:** Rather than cramming every toggle into flat boxes, group related metrics via proximity and subtle tonal steps (`Canvas -> Surface -> Elevated`), reserving sharp hairline outlines or glass borders (`Aurora Glass`) for interactive containers.
3. **Three Authentic Built-In Directions:**
   - **Aurora Glass (Default Recommendation Analysis in R2):** Obsidian cosmic backdrop (`#070B14`), subtle indigo-cyan-emerald celestial nebula gradients, crisp glass translucency (`72%–84%` fill with conditional blur), tabular metrics.
   - **Clean Mono:** Crisp architectural daylight & onyx editorial typography, ultra-high contrast monochrome with razor-sharp structural rules (`6dp` radii), single semantic emerald/crimson dot accents.
   - **Soft Material:** Calm Material 3 Expressive tonal pastel surfaces, warm oceanic slate/mint dynamic tones, generous `24dp–28dp` pill radii, friendly bouncy springs.
