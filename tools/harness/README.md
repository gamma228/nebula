# Nebula Android E2E VPN & Latency Test Harness (`tools/harness/`)

Self-contained reproducible end-to-end test harness for verifying real TUN traffic, proxy chaining, hostname resolution, VPN ON/OFF latency measurements, upgrade migrations, and connect/disconnect stability on a Windows PC + Android emulator **without any external VPN subscription**.

## Architecture

1. **Local HTTP Test Server (`harness_servers.py`)** on `127.0.0.1:18080`:
   - Responds `HTTP 200 NEBULA_HARNESS_OK nonce=<run_id>` and logs every arrival to `docs/evidence/<run_id>/http_server.log`.
2. **Local `sing-box.exe` Server (`desktop/resources/sing-box.exe`)** on `0.0.0.0:18388` (reachable by emulator at `10.0.2.2:18388`):
   - Synthetic Shadowsocks inbound (`aes-128-gcm`, test password `nebula-harness-2026`).
   - Route rule redirects the RFC 5737 TEST-NET-3 address `203.0.113.10:80` (unreachable directly from Android) via `"action": "route-options"` to `127.0.0.1:18080`.
3. **Host DNS Stub** (`UDP :15353`, wired temporarily via emulator `iptables -t nat` on `OUTPUT udp dport 53`):
   - Resolves `harness-node.nebula.test` -> `10.0.2.2` and `.invalid` -> `NXDOMAIN`, logging every query to `dns_stub.log`.
4. **Delaying Forwarder + Emulator `tc netem` Filter** (`port 18389` -> `18388`):
   - Adds deterministic `+200 ms` RTT via per-port `tc u32` `netem` + host TCP forwarder, keeping port `18388` fast (`10–50 ms`) and leaving port `18399` closed/unreachable.

## Usage (One-Command Runners)

```powershell
# Unified one-command G4/G5 integration suite (fresh 20c + matrix + hot-switch + upgrade 5c)
python tools/harness/run_full_suite.py --apk release\app-x86_64-release.apk --previous-apk release\nebula-universal-release.apk

# Single quick check on current release APK (fresh install, 20 cycles)
python tools/harness/run_harness.py --apk release\app-x86_64-release.apk --mode fresh --cycles 20

# Extended protocol/TLS/dual-stack DNS + hot-switch matrix
python tools/harness/run_harness.py --apk release\app-x86_64-release.apk --mode fresh --suite matrix --cycles 0

# Upgrade check over previous baseline APK
python tools/harness/run_harness.py --apk release\app-x86_64-release.apk --previous-apk release\nebula-universal-release.apk --mode upgrade --cycles 5
```

All evidence (`room_profiles_masked.txt`, `last_generated_config.json`, `settings_datastore_strings.txt`, `dumpsys_connectivity_vpn.txt`, `ip_rule.txt`, `ip_route.txt`, `netstats_uid.txt`, `logcat_app_core.txt`, `server_singbox.log`, `http_server.log`, `harness_summary.json`, `full_suite_summary.json`) is saved under `docs/evidence/<run_id>/` (git-ignored).
