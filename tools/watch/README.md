# Watch Diagnostic Collection Tools

## Purpose
This tool collects full Android networking, Bluetooth, tethering, and wearable service diagnostic data to troubleshoot routing issues between a paired smartwatch (e.g. Samsung Galaxy Watch 8) and the phone running Nebula VPN.

Outputs are saved in `docs/evidence/watch_evidence_<timestamp>/` (git-ignored to protect user environment details).

## Usage

### Prerequisites
1. Connect your Android phone to your PC via USB.
2. Ensure **USB Debugging** is enabled in Developer Options.
3. Reproduce the watch issue (turn off watch Wi-Fi, open web search on watch, observe error).

### Windows (PowerShell)
```powershell
.\tools\watch\collect.ps1
```
Or to target a specific adb device:
```powershell
.\tools\watch\collect.ps1 -DeviceId "DEVICE_SERIAL"
```

### Linux / macOS (Bash)
```bash
chmod +x tools/watch/collect.sh
./tools/watch/collect.sh
```

## Collected Files
- `summary.txt`: Device model, Android OS version, One UI version, and active VPN status.
- `connectivity.txt`: Full `dumpsys connectivity` output (NetworkAgents, VpnService, active default network).
- `bluetooth_manager.txt`: Active Bluetooth profiles, bonded Galaxy Watch status.
- `tethering.txt`: Tethering status and downstream client configuration.
- `ip_rules_routes.txt`: Kernel routing tables (`ip rule`, `ip route show table all`, `ip addr`).
- `netpolicy.txt`: Data saver and background network policies.
- `gms_wearable_services.txt`: Google Play Services Wearable proxy state and endpoints.
- `samsung_accessory_services.txt`: Samsung Accessory Framework service state.
- `watchmanager_package.txt`: Galaxy Wearable package information.
- `installed_wearable_packages.txt`: List of installed wearable-related packages on the device.
- `logcat_wearable_vpn.txt`: Recent system logcat entries filtered for connectivity, VPN, wearable, and Bluetooth events.
