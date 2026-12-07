# Nebula Design References Analysis

**Milestone:** R1 (Critique and Research)  
**Date:** 2026-11-26  
**Status:** Verified against repository state (`docs/design/references/` absent; baseline derived from `DESIGN.md`, `docs/REFERENCES_CUSTOMIZATION.md`, and live project inspection)

---

## 1. Repository Reference Directory Check
- Checked `docs/design/references/` in project root: **Does not exist** (`Test-Path "docs/design"` returned `False`).
- As a result, all visual and structural extraction in this analysis synthesizes:
  1. Nebula's existing [DESIGN.md](file:///C:/Users/User/.gemini/antigravity/scratch/nebula/DESIGN.md) ("Quantum Core & Deep Void" specification).
  2. Publicly observable UX & Material 3 patterns across modern VPN / tunneling clients (analyzed ethically for UX concepts only—no proprietary binaries decoded, no GPL/AGPL code copied).

---

## 2. Extracted Target Visual & Structural Principles

### A. Preferred Layouts
- **Single-Focus Connect Hub (Home):** Centered hero connection reactor (`35–45%` of vertical visual weight above the fold), flanked above by compact session telemetry + active route/server pill and below by at most 2–3 high-signal cards (selected server, subscription quota summary, sparkline speed chart when active). Avoid "widget sprawl" where 6+ cards compete equally for attention.
- **Responsive Dual-Pane on Large Screens (`>= 600dp`):** Permanent left `NavigationRail` + optional secondary detail pane for Servers (group/filter rail on left, node list on right) and Routing (categories on left, rule/app list on right).
- **Searchable, Scannable Lists (Servers & Routing):** Compact fixed-rhythm rows grouped under collapsible subscription headers that expose traffic quota (`used / total`) and days remaining directly inside the group header.

### B. Shapes & Surface Language
- **Cohesive Luminance Stepping (Elevation via Tone, Not Muddy Drop Shadows):**
  - Canvas base (`#000000` in AMOLED, `#0D1117`–`#12161F` in Dark, `#F6F8FB` in Light)
  - Elevated surface containers (`+4%` to `+8%` luminance step) with hairline structural outlines (`1dp` border at `8%–12%` opacity)
- **Expressive Geometry Hierarchy (per Material 3 & M3 Expressive):**
  - Hero controls and action pills use generous curvatures (`24dp–32dp` or pill radius) unless switched to Sharp Industrial mode (`4dp–8dp`).
  - Subtle interactive shape morphing on press/selection (e.g., toggle chips and split action buttons gently easing radii on active state).

### C. Color Moods
- **Original Nebula Identity ("Celestial Precision"):** Deep obsidian night skies paired with controlled, tasteful luminous accents (Aurora Cyan-Violet gradients, Solarized Amber warmth, Monochrome precision)—avoiding loud cyberpunk overuse or default generic cream/terracotta SaaS templates.
- **Strict WCAG AA Contrast Discipline:** Every text token dynamically guarded ($\ge 4.5:1$ body text, $\ge 3.0:1$ large headings & interactive borders), even when users import wallpapers or pick unusual custom HSV seeds.

### D. Spacing Density
- Strict **`4dp` baseline grid** (`4 / 8 / 12 / 16 / 24 / 32 dp`).
- Three user-selectable densities (`Compact`, `Comfortable`, `Spacious`) that scale vertical card gaps and row padding without violating `48dp` interactive touch-target floors or wrapping multi-line badge text on narrow screens.

### E. Typography
- Paired typeface system supporting **English, Russian, Ukrainian, Simplified Chinese (`zh-CN`), and German** out of the box:
  - **UI Sans:** Crisp grotesque sans-serif with tabular numerals (`tnum` / aligned monospace speeds & timers so `0 KB/s -> 14.8 MB/s` never jitters horizontally).
  - **Technical Mono:** Dedicated monospace (`JetBrains Mono`) for logs, diagnostics, CIDRs, ports, and hex color codes.
- Sentence case for section labels and UI controls instead of excessive ALL-CAPS micro-text.

### F. Navigation & Interaction Patterns
- Bottom bar limited to **5 core destinations** (`Home`, `Servers`, `Routing`, `Tools`, `Settings`), using Material 3 `NavigationRail` cleanly at widths `>= 600dp`.
- Persistent state preservation across tab switches (`rememberSaveableStateHolder` / Compose Navigation) so scrolling in Servers or Settings is never reset when inspecting Home.
- **Direct Manipulation & Micro-Feedback:** Subtle press spring scale (`0.96f`), tactile haptics (configurable), smooth wavy/circular connecting progress indicator, and unified Bottom Sheets instead of jarring generic modal popups.
