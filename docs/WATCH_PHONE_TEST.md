# Samsung Galaxy Watch 8 & Phone VPN Compatibility Test Guide

This document outlines the exact, step-by-step verification procedure for testing the Nebula Android VPN on a Samsung host smartphone paired with a Samsung Galaxy Watch 8 (non-cellular model routing internet via Bluetooth/Companion proxy).

---

## 1. Test Setup & Prerequisites

1. **Hardware:**
   - Host device: Samsung Galaxy smartphone running One UI (Android 14/15).
   - Wearable: Samsung Galaxy Watch 8 (Wear OS 5 / One UI 6 Watch) paired to the smartphone via the **Galaxy Wearable** app.
2. **Watch Connectivity Configuration:**
   - On the Galaxy Watch 8, navigate to **Settings -> Connections -> Wi-Fi** and switch Wi-Fi **OFF**.
   - Ensure Bluetooth remains **ON** and the watch indicates it is connected to the phone (a small cloud icon with a line through it should **NOT** be visible).
   - *Reason:* When Wi-Fi is OFF, the watch is strictly forced to route all DNS and internet requests through the phone via the Google Play Services `WearableService` Bluetooth RFCOMM companion channel and Samsung Accessory Framework (`com.samsung.accessory`).

---

## 2. In-App Wearable Diagnostic (Connection Doctor)

1. Connect to any server profile in Nebula on the phone.
2. Navigate to **Doctor** (Доктор) tab.
3. Scroll to the **Wearable Companion Test** (*Тест носимых устройств*) card.
4. On the Galaxy Watch 8, open the Google Assistant or web browser / Google Search app and initiate a search query (e.g., search for *"weather"* or *"test"*).
5. Immediately tap **Run Wearable Test (15s)** (*Запустить тест часов*) on the phone.
6. The Doctor will analyze packet flows from Google Play Services (`com.google.android.gms`) and Samsung Wearable services.
7. Observe the diagnostic verdict:
   - **PASS (Green):** Companion traffic detected and routed through the tunnel without rule refusals.
   - **WARNING/FAIL (Yellow/Red):** Displays the exact root cause (e.g. UDP 443 rejected, GMS omitted from selective app forward list, or no companion traffic reaching the VPN interface).

---

## 3. Real-Time Packet Capture (Tools Tab)

For detailed traffic flow inspection:
1. Open Nebula -> **Tools** (Инструменты).
2. Under **Traffic by App Diagnostics** (*Диагностика трафика по приложениям*), tap **Record 60s** (*Запись 60 с*).
3. On the Galaxy Watch, execute 2–3 web searches and open a weather or store app.
4. Inspect the captured app list:
   - `Google Play Services (Wearable Proxy)` (`com.google.android.gms` / UID 10xxx)
   - `Samsung Galaxy Wearable` (`com.samsung.accessory` / UID 10xxx)
   - Protocol: `UDP` (HTTP/3 Cronet) and `TCP`
   - Destination Category: `Search / Google` or `Samsung Cloud / Sync`
   - Rule Hit: `proxy`
   - Result: `connected` (not `refused by rule`)
5. Tap **Copy Report** (*Копировать отчет*) to copy the sanitized diagnostic table to the clipboard.

---

## 4. Automated Host Diagnostics Collection

If an issue occurs, capture the complete device networking and Bluetooth companion state from your PC:

1. Connect your Samsung phone to your computer via USB (with USB Debugging enabled).
2. Open PowerShell and run:
   ```powershell
   cd tools/watch
   ./collect.ps1
   ```
   *(Or on Linux/macOS: `./collect.sh`)*
3. The script automatically executes non-invasive dumpsys commands:
   - `dumpsys connectivity` (active VPN interfaces and routes)
   - `dumpsys bluetooth_manager` (connected profiles, RFCOMM channels, PAN state)
   - `dumpsys tethering` (Bluetooth PAN tethering status)
   - `ip rule`, `ip route show table all`, `ip addr`
   - Filtered logcat for Wear OS companion proxy (`ClockworkProxy`, `ClockworkProxyUdp`, `WearableService`)
4. The output is saved into `docs/evidence/watch_dump_<timestamp>/` (automatically git-ignored to prevent accidental commits of personal network info).

---

## 5. Step-by-Step Compatibility Matrix Testing

Test each configuration variant one at a time on the phone, execute a web search on the Galaxy Watch 8, and record the result:

| Test # | Setting in Nebula -> Settings -> Compatibility | Expected Watch Behavior | Verified Result |
| :--- | :--- | :--- | :--- |
| **Test 1 (Default)** | **UDP/QUIC:** Allow all UDP (Default)<br>**Wearable Protection:** ON<br>**Allow System Bypass:** ON | Search completes instantly. Watch loads search results without *"Server not responding"* error. | `[ ] PASS / [ ] FAIL` |
| **Test 2 (Anti-DPI)** | **UDP/QUIC:** Block QUIC (UDP 443)<br>**Wearable Protection:** ON | YouTube/browser on phone forces TCP HTTP/2 (anti-censorship), but Galaxy Watch search STILL WORKS because companion packages (`com.google.android.gms`) are exempt from the reject rule. | `[ ] PASS / [ ] FAIL` |
| **Test 3 (Split Apps)** | **Routing Mode:** Forward Apps (Selective)<br>**Target Apps:** Telegram only<br>**Wearable Protection:** ON | Telegram routes through VPN; Watch search STILL WORKS because Companion Protection automatically includes GMS and Samsung accessory packages into VPN allowed applications. | `[ ] PASS / [ ] FAIL` |
| **Test 4 (IPv6 Check)**| **IPv6 Mode:** OFF (Default) vs ON | OFF prevents silent IPv6 timeout drops on mobile networks without IPv6 routes. | `[ ] PASS / [ ] FAIL` |
| **Test 5 (LAN Sharing)**| **Share VPN:** ON (Port 2081, Password set) | Mixed SOCKS5/HTTP inbound active on `0.0.0.0:2081` with authentication for devices connected via Bluetooth PAN or Wi-Fi hotspot. | `[ ] PASS / [ ] FAIL` |

---

## 6. What Information to Provide

When reporting test results, submit only:
1. The **sanitized report** copied from the **Traffic by App Diagnostics** card (no IP addresses or secrets are included).
2. The verdict output from the **Doctor Wearable Companion Test**.
3. If a failure persists, the generated `docs/evidence/watch_dump_*.txt` file.
