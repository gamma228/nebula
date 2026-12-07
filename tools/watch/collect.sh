#!/usr/bin/env bash
#
# Nebula Wearable Diagnostic Collector (Galaxy Watch 8)
# Dumps connectivity, bluetooth, tethering, routing, wearable services, and logcat.
#

set -euo pipefail

echo "=========================================================="
echo " Nebula Wearable Diagnostic Collector (Galaxy Watch 8) "
echo "=========================================================="

ADB_BIN="${ADB_BIN:-adb}"
if ! command -v "$ADB_BIN" &> /dev/null; then
    if [ -f "$HOME/Android/Sdk/platform-tools/adb" ]; then
        ADB_BIN="$HOME/Android/Sdk/platform-tools/adb"
    else
        echo "[-] ERROR: adb executable not found on PATH." >&2
        exit 1
    fi
fi

DEVICES=$("$ADB_BIN" devices | grep -E '\sdevice$' | awk '{print $1}')
if [ -z "$DEVICES" ]; then
    echo "[-] No connected Android devices detected via adb." >&2
    echo "    Please connect your phone via USB with USB Debugging enabled." >&2
    exit 1
fi

CHOSEN_DEVICE=$(echo "$DEVICES" | head -n 1)
echo "[+] Target device: $CHOSEN_DEVICE"

TIMESTAMP=$(date +"%Y%m%d_%H%M%S")
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
OUTPUT_DIR="${1:-$REPO_ROOT/docs/evidence/watch_evidence_$TIMESTAMP}"

mkdir -p "$OUTPUT_DIR"
echo "[+] Saving evidence to: $OUTPUT_DIR"

run_adb() {
    local file_name="$1"
    local cmd="$2"
    echo -n "  -> Collecting $file_name... "
    "$ADB_BIN" -s "$CHOSEN_DEVICE" shell "$cmd" > "$OUTPUT_DIR/$file_name" 2>&1 || true
    echo "OK"
}

echo ""
echo "[*] Dumping system routing and network states..."
run_adb "connectivity.txt" "dumpsys connectivity"
run_adb "bluetooth_manager.txt" "dumpsys bluetooth_manager"
run_adb "tethering.txt" "dumpsys tethering"
run_adb "ip_rules_routes.txt" "ip rule show; echo '--- IP ROUTE TABLE ALL ---'; ip route show table all; echo '--- IP ADDR ---'; ip addr show"
run_adb "netpolicy.txt" "dumpsys netpolicy"

echo ""
echo "[*] Dumping wearable and companion service states..."
run_adb "gms_wearable_services.txt" "dumpsys activity services com.google.android.gms/.wearable"
run_adb "samsung_accessory_services.txt" "dumpsys activity services com.samsung.accessory"
run_adb "watchmanager_package.txt" "dumpsys package com.samsung.android.app.watchmanager"
run_adb "installed_wearable_packages.txt" "pm list packages | grep -E 'wear|accessory|watch|samsung.health'"

echo ""
echo "[*] Capturing recent system logcat (connectivity / VPN / wearable / bluetooth)..."
run_adb "logcat_wearable_vpn.txt" "logcat -d -t 6000 -v time | grep -iE 'vpn|tun0|sing-box|libbox|wearable|clockwork|bt-pan|pan0|accessory|quic'"

MODEL=$("$ADB_BIN" -s "$CHOSEN_DEVICE" shell getprop ro.product.model | tr -d '\r')
ANDROID_VER=$("$ADB_BIN" -s "$CHOSEN_DEVICE" shell getprop ro.build.version.release | tr -d '\r')
ONEUI_VER=$("$ADB_BIN" -s "$CHOSEN_DEVICE" shell getprop ro.build.version.oneui | tr -d '\r')
VPN_RUNNING=$("$ADB_BIN" -s "$CHOSEN_DEVICE" shell "ip addr show tun0" 2>&1 | grep -q "tun0" && echo "true" || echo "false")

cat <<EOF > "$OUTPUT_DIR/summary.txt"
==========================================================
 Nebula Wearable Diagnostic Capture Summary
 Timestamp: $TIMESTAMP
 Device Model: $MODEL
 Android Version: $ANDROID_VER (One UI: $ONEUI_VER)
 VPN Interface (tun0) Active: $VPN_RUNNING
 Output Folder: $OUTPUT_DIR
==========================================================
Files collected:
 - connectivity.txt: Android framework NetworkAgent & Vpn details
 - bluetooth_manager.txt: Bluetooth bonded devices & active profiles
 - tethering.txt: Bluetooth / Wi-Fi tethering states
 - ip_rules_routes.txt: Linux kernel routing tables (ip rule, ip route)
 - netpolicy.txt: Network policy & background data rules
 - gms_wearable_services.txt: Google Play Services Wearable proxy state
 - samsung_accessory_services.txt: Samsung Accessory Protocol status
 - watchmanager_package.txt: Galaxy Wearable package metadata
 - installed_wearable_packages.txt: List of wearable related packages
 - logcat_wearable_vpn.txt: Filtered system logcat of recent events
EOF

echo ""
echo "=========================================================="
echo " Diagnostic collection completed successfully!"
echo " Evidence saved to: $OUTPUT_DIR"
echo "=========================================================="
