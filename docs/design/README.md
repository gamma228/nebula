# Nebula Android — Visual Verification & Design Gallery

## Chosen Default Direction: Aurora Glass (Dark)

- **Preset Identifier:** `PRESET_AURORA_GLASS` (`aurora_glass`)
- **Why Selected Over Clean Mono & Soft Material:**
  1. **Brand Signature & Hierarchy:** Luminous deep-space gradient (`#0B111E` canvas, translucent `#131C2E` @ 84% glass cards with crisp 2-px top specular highlight, `#24E5A9` primary shield accent) immediately reads as *Nebula* without sacrificing visual calm.
  2. **Guaranteed Accessibility:** Measured `18.03:1` primary text on background, `16.28:1` on surface, and `11.78:1` primary emerald on surface, with all custom accents guarded automatically by `ContrastGuard` (`>= 4.5:1` text/muted, `>= 3.0:1` controls).
  3. **Customizability & GPU Budget:** Works seamlessly over user wallpapers, gradients, Light/Dark/AMOLED modes, and `liteUiMode` without putting expensive per-item `RenderEffect` blurs inside scrolling `LazyColumn` lists.
- **Co-First-Class Alternatives Preserved:** `Clean Mono` (`CLEAN_MONO`, crisp `6.dp` architectural borders, `0.dp` shadow, `#F4F4F5` Dark / `#111827` Light ink) and `Soft Material` (`SOFT_MATERIAL`, Material 3 tonal pills, Android 12+ dynamic Material You).

---

## Screenshot Inventory (`120` Visually Inspected Captures Across R1–R7)

| Gallery Folder | Files | Purpose & Featured Highlights |
|---|---:|---|
| [`baseline/`](baseline/) | 31 | **R1 Pre-Redesign Audit (`720x1600`)** — Captured original defects (`вЂ¦` mojibake, low contrast `#00D084` white ink, `ToolsScreen` scroll lockout, header clipping). |
| [`directions/`](directions/) | 6 | **R2 Direction Shootout (`Home` + `Servers`)** — [`aurora_glass_home.png`](directions/aurora_glass_home.png), [`clean_mono_home.png`](directions/clean_mono_home.png), [`soft_material_home.png`](directions/soft_material_home.png) and matching `Servers` comparisons. |
| [`design_lab/`](design_lab/) | 18 | **R2 Component Library & Contrast Matrix** — [`01_aurora_dark_components_top.png`](design_lab/01_aurora_dark_components_top.png), [`04_aurora_light_components.png`](design_lab/04_aurora_light_components.png), [`06_clean_mono_light_components.png`](design_lab/06_clean_mono_light_components.png), [`07_soft_material_light_home.png`](design_lab/07_soft_material_light_home.png), [`13_aurora_dark_states_table.png`](design_lab/13_aurora_dark_states_table.png), [`16_aurora_dark_bottom_sheet.png`](design_lab/16_aurora_dark_bottom_sheet.png). |
| [`appearance/`](appearance/) | 12 | **R3 Searchable Appearance Hub & V2 Picker** — [`01_appearance_basic_top.png`](appearance/01_appearance_basic_top.png), [`03_appearance_basic_hex_tonal.png`](appearance/03_appearance_basic_hex_tonal.png), [`05_appearance_ru_basic_top.png`](appearance/05_appearance_ru_basic_top.png), [`06_appearance_advanced_surfaces_shapes.png`](appearance/06_appearance_advanced_surfaces_shapes.png), [`11_appearance_search_launcher.png`](appearance/11_appearance_search_launcher.png). |
| [`redesign/`](redesign/) | 20 | **R4 Complete Screen & Tablet Overhaul** — [`01_onboarding_step0_welcome_lang.png`](redesign/01_onboarding_step0_welcome_lang.png) through [`04_onboarding_step3_permissions.png`](redesign/04_onboarding_step3_permissions.png), [`06_home_connected_aurora_dark.png`](redesign/06_home_connected_aurora_dark.png), [`08_servers_populated_aurora.png`](redesign/08_servers_populated_aurora.png), [`11_routing_rules_tab.png`](redesign/11_routing_rules_tab.png), [`13_tools_power_tab.png`](redesign/13_tools_power_tab.png), [`15_doctor_checklist.png`](redesign/15_doctor_checklist.png), [`16_settings_grouped_search.png`](redesign/16_settings_grouped_search.png), and `1600x1000` Tablet Two-Pane [`19_tablet_servers_two_pane.png`](redesign/19_tablet_servers_two_pane.png) & [`20_tablet_routing_two_pane.png`](redesign/20_tablet_routing_two_pane.png). |
| [`redesign/r5_motion/`](redesign/r5_motion/) | 4 | **R5 Motion, Shimmer & Remove-Animations** — [`r5_01_home_disconnected.png`](redesign/r5_motion/r5_01_home_disconnected.png), [`r5_02_home_connected_pulse.png`](redesign/r5_motion/r5_02_home_connected_pulse.png), [`r5_03_servers_shimmer.png`](redesign/r5_motion/r5_03_servers_shimmer.png), [`r5_04_home_reduce_motion.png`](redesign/r5_motion/r5_04_home_reduce_motion.png). |
| [`redesign/r6_compat/`](redesign/r6_compat/) | 5 | **R6 Small Viewport, Landscape & RTL** — `320x640` [`01_small_phone_320x640_home.png`](redesign/r6_compat/01_small_phone_320x640_home.png) & [`02_small_phone_320x640_servers.png`](redesign/r6_compat/02_small_phone_320x640_servers.png), `800x360` [`03_landscape_800x360_home.png`](redesign/r6_compat/03_landscape_800x360_home.png), Mirrored `RTL` [`04_rtl_layout_home.png`](redesign/r6_compat/04_rtl_layout_home.png) & [`05_rtl_layout_routing.png`](redesign/r6_compat/05_rtl_layout_routing.png). |
| [`verification/`](verification/) | 24 | **R7 Final Verification Matrix (8 Appearances x 4 Font Scales x RU/DE)** — Featured highlights below. |

---

## R7 Final Verification Matrix Highlights ([`verification/`](verification/))

- **8 Distinct Appearances:**
  1. **Aurora Glass:** [`01_aurora_glass_home.png`](verification/01_aurora_glass_home.png)
  2. **Clean Mono:** [`02_clean_mono_home.png`](verification/02_clean_mono_home.png)
  3. **Soft Material (Floating Pill Nav):** [`03_soft_material_home.png`](verification/03_soft_material_home.png)
  4. **Light Mode (`Sakura Blossom`):** [`04_light_mode_home.png`](verification/04_light_mode_home.png)
  5. **AMOLED Pure Black (`OLED Crimson`):** [`05_amoled_mode_home.png`](verification/05_amoled_mode_home.png)
  6. **Glass Over Wallpaper + Blur:** [`06_glass_wallpaper_home.png`](verification/06_glass_wallpaper_home.png)
  7. **Large Accessible Font (150%+ with 2x2 telemetry grid):** [`07_large_font_150_home.png`](verification/07_large_font_150_home.png)
  8. **Compact Density:** [`08_compact_density_servers.png`](verification/08_compact_density_servers.png) & [`09_home_compact_density.png`](verification/09_home_compact_density.png)
- **Every Screen + Modal Under Final Redesign:** [`10_routing_soft_material.png`](verification/10_routing_soft_material.png), [`11_tools_aurora_glass.png`](verification/11_tools_aurora_glass.png), [`12_doctor_oled_crimson.png`](verification/12_doctor_oled_crimson.png), [`13_settings_clean_mono.png`](verification/13_settings_clean_mono.png), [`14_appearance_aurora_glass.png`](verification/14_appearance_aurora_glass.png), [`15_dialog_servers_add.png`](verification/15_dialog_servers_add.png).
- **Font Scales (`85%`, `100%`, `130%`, `150%`):** [`16_fontscale_085_home.png`](verification/16_fontscale_085_home.png), [`17_fontscale_100_home.png`](verification/17_fontscale_100_home.png), [`18_fontscale_130_home.png`](verification/18_fontscale_130_home.png), [`19_fontscale_150_servers.png`](verification/19_fontscale_150_servers.png).
- **Russian & German Long Strings:** [`20_lang_ru_home.png`](verification/20_lang_ru_home.png), [`21_lang_ru_servers.png`](verification/21_lang_ru_servers.png), [`22_lang_de_home.png`](verification/22_lang_de_home.png), [`23_lang_de_settings.png`](verification/23_lang_de_settings.png), [`24_lang_de_routing.png`](verification/24_lang_de_routing.png).

---

## Known Limitations & Hardware Checks Queued for Phone Test
- **Live VPN Traffic / Credentials:** All emulator UI verification used the isolated `DemoModeManager` RFC 5737 dataset (`198.51.100.*`, `.example`); end-to-end encrypted traffic throughput, real subscription fetches, and Wear OS watch tethering require physical testing per [`docs/REDESIGN_PHONE_TEST.md`](../REDESIGN_PHONE_TEST.md).
- **Hardware-Only Effects:** Physical haptic motor feel, live Android notification shade & Quick Settings tile visuals during an active `VpnService` tunnel, TalkBack audio focus playback, and launcher adaptive/monochrome icon switching across custom OEM launchers are marked `PARTIAL` or `UNVERIFIED` until verified on device.
- **Extreme `1.55x` Combined Header Note:** Under `settings put system font_scale 1.5` **combined** with `ThemeConfig.fontScale = 1.5` (guarded cleanly in `Theme.kt` at `1.55x` max), the compact header `"DEMO"` developer badge trims slightly (`07_large_font_150_home.png`) while all production controls, `"NEBULA"`, `"Connected"`, `2x2` telemetry, and `"Total ↓ ... · ↑ ..."` remain legible and unclipped.
