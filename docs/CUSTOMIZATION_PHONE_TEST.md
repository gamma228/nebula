# Nebula UI Customization - Physical Phone Testing Guide

This guide describes how to test the deep UI customization features of Nebula on your physical Android phone (Samsung, Xiaomi, Pixel, etc.).

---

## 1. Installation
Install the signed release APK matching your device architecture:
- Most modern phones (64-bit ARM): `release/app-arm64-v8a-release.apk`
- Universal fallback: `release/app-universal-release.apk`

```bash
adb install -r release/app-arm64-v8a-release.apk
```

---

## 2. Test Scenarios & Checklist

### A. Presets Gallery & Instant Switching
1. Navigate to **Settings** -> **Appearance & Theme**.
2. In the **Presets** horizontal carousel, tap through the 12 curated styles:
   - **Cyber Emerald** (Default neon green/cyan)
   - **OLED Crimson** (Vivid red/violet)
   - **Cyber Violet** (Neon purple/cyan)
   - **Monochrome Minimal** (Pure white/slate with 4dp tight industrial corners)
   - **Nord Frost** (Arctic blue/ice)
   - **Solarized Amber** (Warm amber/golden)
   - **Sunset Blaze**, **Sakura Blossom**, **Deep Ocean**, **Forest Moss**, **Matrix Terminal**, **Midnight Gold**
3. **Verify:** The Live Preview card updates instantaneously with zero lag, and returning to the Home, Servers, Routing, and Tools screens immediately shows the selected theme tokens.

### B. Connect Control Styles & Touch Targets
1. In **Appearance & Theme**, scroll down to the **Connect Control** section.
2. Select each of the 5 styles:
   - **Classic Orb** (Living reactor with orbiting breathing particle rings)
   - **Large Round Button** (Clean tactile push button with glowing power icon)
   - **Rounded Square / Squircle** (Modern ergonomic squircle button)
   - **Pill Toggle** (Horizontal toggle switch with clear ON/OFF state indicators)
   - **Minimal Switch** (Ultra-compact toggle with zero visual clutter)
3. Adjust the **Button Size Scale** slider from 70% to 140%.
4. **Verify:** Even at 70%, the touch target maintains the safe $\ge 48\text{dp}$ touch floor. Tapping on the button triggers the connection state cleanly.

### C. Typography & Custom Fonts (.ttf / .otf)
1. In the **Typography & Sizing** section:
   - Switch between **System Default**, **Roboto** (bundled Open Source), and **Custom Font (.ttf / .otf)**.
   - For logs and developer tools, switch between **System Monospace** and **JetBrains Mono** (bundled OFL).
2. **Import Custom Font:**
   - Tap **Import Custom Font (.ttf / .otf)** and pick any TrueType or OpenType font file from your device downloads.
   - **Verify:** The font applies across the app without any main-thread hitch.
   - **Safety Check:** Try picking a non-font or corrupted file; verify the app displays an error toast and safely falls back to the default system font without crashing.

### D. Safety Nets & Crash Rollback
1. **10-Second Keep Confirmation:**
   - In Appearance, set an extreme scale ($\ge 125\%$ or $\le 85\%$) or switch to a custom font.
   - A sticky bottom safety banner appears: *"New appearance applied for 10 seconds. Keep changes? [Keep] [Revert]"* with a live countdown timer.
   - Do not tap anything; verify that after 10 seconds it automatically rolls back safely.
2. **Emergency Reset (Long-Press Version):**
   - If you ever configure an unreadable look, go to **Settings**, scroll to the bottom version card, and **long-press the version label** (500ms).
   - An emergency dialog prompts you to reset appearance back to default Cyber Emerald.
3. **Crash-Loop Guard:**
   - If the app crashes twice during startup with a custom theme, on the third launch it automatically resets to default Cyber Emerald.

### E. Theme Pack Export & Import (`.nebulatheme`)
1. Customize any combination of colors, shapes, and button styles.
2. Scroll to the **Theme Packs** section and tap **Export Theme Pack**.
3. Choose a destination or share via Telegram/Drive. The resulting `.nebulatheme` file is a clean, sanitized JSON package.
4. Tap **Import Theme Pack** and select a `.nebulatheme` file.
5. **Security Check:** Note that any file containing external `http://` / `https://` URLs or `<script>` tags is strictly rejected with a security error toast.

### F. System Font Scaling (Extreme Accessibility)
1. Open phone **System Settings** -> **Display** -> **Font size and style**.
2. Drag the system font scale slider to maximum (130%–150%).
3. Open Nebula and inspect Home, Servers, Routing, Tools, and Appearance:
   - **Verify:** Top bar pills and bottom navigation tabs use single-line ellipsis (`Discon...`, `Serv...`) without broken multi-line text wrapping or clipped containers.

---

## 3. What to Send if Something Looks Wrong
If you observe any unexpected behavior, please record:
1. Phone model and Android version (e.g., Samsung Galaxy S24, One UI 6.1, Android 14).
2. A screenshot or screen recording of the screen.
3. Logcat snippet:
   ```bash
   adb logcat -d -s NebulaTheme:V ThemeSafetyNet:V AndroidRuntime:E > phone_issue.log
   ```
