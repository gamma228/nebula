<#
.SYNOPSIS
    Collects comprehensive Android diagnostics for Wear OS / Samsung Galaxy Watch routing.
.DESCRIPTION
    Dumps connectivity, bluetooth, tethering, ip routing, netpolicy, wearable services,
    and logcat into docs/evidence/watch_evidence_<timestamp>/.
#>

[CmdletBinding()]
param (
    [string]$DeviceId = "",
    [string]$OutputDir = ""
)

$ErrorActionPreference = "Continue"

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " Nebula Wearable Diagnostic Collector (Galaxy Watch 8) " -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

# 1. Resolve ADB
$adbPath = "adb"
if (Get-Command "adb" -ErrorAction SilentlyContinue) {
    $adbPath = "adb"
} elseif (Test-Path "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe") {
    $adbPath = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
} elseif (Test-Path "C:\Users\User\Android\Sdk\platform-tools\adb.exe") {
    $adbPath = "C:\Users\User\Android\Sdk\platform-tools\adb.exe"
} else {
    Write-Error "ERROR: adb executable not found on PATH or Android SDK."
    exit 1
}

# 2. Check Devices
$devicesOutput = & $adbPath devices
$deviceLines = $devicesOutput | Where-Object { $_ -match "\tdevice$" }
if (-not $deviceLines) {
    Write-Host "[-] No connected Android devices detected via adb." -ForegroundColor Red
    Write-Host "    Please connect your Samsung phone via USB with USB Debugging enabled." -ForegroundColor Yellow
    exit 1
}

$chosenDevice = $DeviceId
if (-not $chosenDevice) {
    $firstDevice = ($deviceLines[0] -split "\t")[0]
    $chosenDevice = $firstDevice
    if ($deviceLines.Count -gt 1) {
        Write-Host "[!] Multiple devices detected ($($deviceLines.Count)). Defaulting to: $chosenDevice" -ForegroundColor Yellow
    }
}
Write-Host "[+] Target device: $chosenDevice" -ForegroundColor Green

# 3. Setup Output Directory
$timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
if (-not $OutputDir) {
    $repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
    $OutputDir = Join-Path $repoRoot "docs\evidence\watch_evidence_$timestamp"
}
if (-not (Test-Path $OutputDir)) {
    New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
}
Write-Host "[+] Saving evidence to: $OutputDir" -ForegroundColor Green

function Run-Adb([string]$fileName, [string]$command) {
    $targetFile = Join-Path $OutputDir $fileName
    Write-Host "  -> Collecting $fileName..." -NoNewline
    try {
        $result = & $adbPath -s $chosenDevice shell $command 2>&1
        $result | Out-File -FilePath $targetFile -Encoding utf8
        Write-Host " OK ($((Get-Item $targetFile).Length) bytes)" -ForegroundColor Gray
    } catch {
        Write-Host " FAILED: $_" -ForegroundColor Red
    }
}

# 4. Collect Diagnostics
Write-Host "`n[*] Dumping system routing and network states..." -ForegroundColor Cyan
Run-Adb "connectivity.txt" "dumpsys connectivity"
Run-Adb "bluetooth_manager.txt" "dumpsys bluetooth_manager"
Run-Adb "tethering.txt" "dumpsys tethering"
Run-Adb "ip_rules_routes.txt" "ip rule show; echo '--- IP ROUTE TABLE ALL ---'; ip route show table all; echo '--- IP ADDR ---'; ip addr show"
Run-Adb "netpolicy.txt" "dumpsys netpolicy"

Write-Host "`n[*] Dumping wearable and companion service states..." -ForegroundColor Cyan
Run-Adb "gms_wearable_services.txt" "dumpsys activity services com.google.android.gms/.wearable"
Run-Adb "samsung_accessory_services.txt" "dumpsys activity services com.samsung.accessory"
Run-Adb "watchmanager_package.txt" "dumpsys package com.samsung.android.app.watchmanager"
Run-Adb "installed_wearable_packages.txt" "pm list packages | grep -E 'wear|accessory|watch|samsung.health'"

Write-Host "`n[*] Capturing recent system logcat (connectivity / VPN / wearable / bluetooth)..." -ForegroundColor Cyan
Run-Adb "logcat_wearable_vpn.txt" "logcat -d -t 6000 -v time | grep -iE 'vpn|tun0|sing-box|libbox|wearable|clockwork|bt-pan|pan0|accessory|quic'"

# 5. Generate Summary
$summaryFile = Join-Path $OutputDir "summary.txt"
$model = (& $adbPath -s $chosenDevice shell getprop ro.product.model).Trim()
$androidVer = (& $adbPath -s $chosenDevice shell getprop ro.build.version.release).Trim()
$oneUiVer = (& $adbPath -s $chosenDevice shell getprop ro.build.version.oneui).Trim()
$vpnRunning = (& $adbPath -s $chosenDevice shell "ip addr show tun0" 2>&1 | Select-String "tun0") -ne $null

$summary = @"
==========================================================
 Nebula Wearable Diagnostic Capture Summary
 Timestamp: $timestamp
 Device Model: $model
 Android Version: $androidVer (One UI: $oneUiVer)
 VPN Interface (tun0) Active: $vpnRunning
 Output Folder: $OutputDir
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
"@

$summary | Out-File -FilePath $summaryFile -Encoding utf8
Write-Host "`n==========================================================" -ForegroundColor Green
Write-Host " Diagnostic collection completed successfully!" -ForegroundColor Green
Write-Host " Evidence saved to: $OutputDir" -ForegroundColor Green
Write-Host "==========================================================" -ForegroundColor Green
