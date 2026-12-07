import argparse
import datetime
import json
import os
import re
import shlex
import sqlite3
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Dict, List, Optional, Tuple

sys.path.insert(0, str(Path(__file__).resolve().parent))
from harness_servers import (
    DEFAULT_DELAY_PORT,
    DEFAULT_DNS_PORT,
    DEFAULT_SB_PORT,
    DEFAULT_TROJAN_PORT,
    DEFAULT_UNREACHABLE_PORT,
    DEFAULT_VLESS_PORT,
    HARNESS_HOSTNAME,
    HarnessEnvironment,
    TARGET_MARKER_IP,
    build_ss_uri,
    build_trojan_tls_uri,
    build_vless_ws_tls_uri,
)

REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_APK = REPO_ROOT / "release" / "app-x86_64-release.apk"
DEFAULT_PREV_APK = REPO_ROOT / "release" / "nebula-universal-release.apk"
SING_BOX_EXE = REPO_ROOT / "desktop" / "resources" / "sing-box.exe"
ADB = Path(os.environ.get("LOCALAPPDATA", r"C:\Users\User\AppData\Local")) / "Android" / "Sdk" / "platform-tools" / "adb.exe"
PKG = "app.nebula.vpn"
ACT = "app.nebula.vpn/.ui.MainActivity"


def run(cmd: List[str], check: bool = True, timeout: int = 30) -> subprocess.CompletedProcess:
    return subprocess.run(
        cmd,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=check,
        timeout=timeout,
    )


def adb(*args: str, check: bool = True, timeout: int = 30) -> subprocess.CompletedProcess:
    return run([str(ADB), *args], check=check, timeout=timeout)


def adb_shell(script: str, check: bool = True, timeout: int = 30) -> subprocess.CompletedProcess:
    return adb("shell", script, check=check, timeout=timeout)


def screencap(path: Path) -> None:
    res = subprocess.run([str(ADB), "exec-out", "screencap", "-p"], capture_output=True, timeout=15)
    if res.returncode == 0 and res.stdout.startswith(b"\x89PNG"):
        path.write_bytes(res.stdout)


def dump_ui_xml(save_to: Optional[Path] = None) -> ET.Element:
    last_err = ""
    for attempt in range(4):
        flags = "--compressed " if attempt < 2 else ""
        try:
            res_dump = adb_shell(f"uiautomator dump {flags}/sdcard/nebula_harness_ui.xml", check=False, timeout=22)
            res = adb_shell("cat /sdcard/nebula_harness_ui.xml", check=False, timeout=10)
            adb_shell("rm -f /sdcard/nebula_harness_ui.xml", check=False, timeout=10)
            xml_txt = res.stdout.strip()
            if xml_txt.startswith("<"):
                if save_to:
                    save_to.write_text(xml_txt, encoding="utf-8")
                return ET.fromstring(xml_txt)
            last_err = f"{res_dump.stdout.strip()} {res_dump.stderr.strip()}"
        except Exception as exc:
            last_err = str(exc)
        adb_shell("pkill -f uiautomator 2>/dev/null || true", check=False, timeout=10)
        time.sleep(0.8)
    raise RuntimeError(f"Failed to dump UI XML from emulator ({last_err})")


def node_center(node: ET.Element) -> Optional[Tuple[int, int]]:
    bounds = node.attrib.get("bounds", "")
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
    if not m:
        return None
    return (int(m.group(1)) + int(m.group(3))) // 2, (int(m.group(2)) + int(m.group(4))) // 2


def tap_bounds(x: int, y: int, wait_s: float = 0.8) -> None:
    adb("shell", "input", "tap", str(x), str(y))
    if wait_s > 0:
        time.sleep(wait_s)


def find_and_tap(predicate, wait_s: float = 1.0, save_xml: Optional[Path] = None) -> bool:
    root = dump_ui_xml(save_xml)
    for node in root.iter("node"):
        if predicate(node):
            c = node_center(node)
            if c:
                tap_bounds(c[0], c[1], wait_s=wait_s)
                return True
    return False


def get_all_texts(root: ET.Element) -> List[Tuple[str, str, str]]:
    out = []
    for n in root.iter("node"):
        t = n.attrib.get("text", "")
        cd = n.attrib.get("content-desc", "")
        b = n.attrib.get("bounds", "")
        if t or cd:
            out.append((t, cd, b))
    return out


def screen_size() -> Tuple[int, int]:
    out = adb_shell("wm size", check=False).stdout
    m = re.search(r"Override size:\s*(\d+)x(\d+)", out) or re.search(r"Physical size:\s*(\d+)x(\d+)", out)
    return (int(m.group(1)), int(m.group(2))) if m else (320, 640)


def setup_emulator_network(dns_port: int, delay_port: int) -> None:
    # Ensure root on emulator, clean any stale rules first
    adb("root", check=False)
    time.sleep(0.4)
    cleanup_emulator_network(dns_port)

    # Force netd DNS lookups onto IPv4 UDP 53 -> Host DNS stub (avoids IPv6 fec0::3 bypassing ip4 nat)
    adb_shell("ip6tables -I OUTPUT 1 -p udp --dport 53 -j REJECT 2>/dev/null || true", check=False)
    adb_shell("ip6tables -I OUTPUT 1 -p tcp --dport 53 -j REJECT 2>/dev/null || true", check=False)
    adb_shell(f"iptables -t nat -I OUTPUT 1 -p udp --dport 53 -j DNAT --to-destination 10.0.2.2:{dns_port}")

    # Inject +200ms kernel netem delay ONLY for delay_port on wlan0 & eth0 (leaving sb_port fast!)
    for iface in ("wlan0", "eth0"):
        adb_shell(
            f"tc qdisc replace dev {iface} root handle 1: prio bands 4 && "
            f"tc qdisc add dev {iface} parent 1:4 handle 40: netem delay 200ms && "
            f"tc filter add dev {iface} protocol ip parent 1:0 prio 1 u32 match ip dport {delay_port} 0xffff flowid 1:4",
            check=False,
        )


def cleanup_emulator_network(dns_port: int = DEFAULT_DNS_PORT) -> None:
    adb_shell(f"while iptables -t nat -D OUTPUT -p udp --dport 53 -j DNAT --to-destination 10.0.2.2:{dns_port} 2>/dev/null; do :; done", check=False)
    adb_shell("while ip6tables -D OUTPUT -p udp --dport 53 -j REJECT 2>/dev/null; do :; done", check=False)
    adb_shell("while ip6tables -D OUTPUT -p tcp --dport 53 -j REJECT 2>/dev/null; do :; done", check=False)
    for iface in ("wlan0", "eth0"):
        adb_shell(f"tc qdisc del dev {iface} root 2>/dev/null || true", check=False)


def http_check_through_emulator(target_ip: str = TARGET_MARKER_IP, port: int = 80, uid2000: bool = True) -> Tuple[bool, str]:
    probe_cmd = f"(printf 'GET /check HTTP/1.1\\r\\nHost: {target_ip}\\r\\nConnection: close\\r\\n\\r\\n'; sleep 1) | nc -w 4 {target_ip} {port} 2>&1\n"
    cmd = [str(ADB), "shell", "su", "2000", "sh"] if uid2000 else [str(ADB), "shell", "sh"]
    res = subprocess.run(cmd, input=probe_cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=12)
    combined = (res.stdout + "\n" + res.stderr).strip()
    ok = "NEBULA_HARNESS_OK" in combined
    return ok, combined


def pass_onboarding_via_ui(max_steps: int = 12) -> None:
    """Completes Onboarding via actual UI clicks (or returns quickly if already on Home)."""
    for step in range(max_steps):
        root = dump_ui_xml()
        nodes = list(root.iter("node"))
        texts = {n.attrib.get("text", "").strip().lower(): n for n in nodes if n.attrib.get("text", "").strip()}
        cds = {n.attrib.get("content-desc", "").strip().lower(): n for n in nodes if n.attrib.get("content-desc", "").strip()}

        in_onboarding = any(t.startswith("step ") and " of " in t for t in texts) or ("welcome to nebula" in texts) or ("skip" in texts)
        has_nav = any(k in texts for k in ("servers", "settings", "routing", "tools")) or any(
            k in cds for k in ("servers", "settings", "home")
        )
        if has_nav and not in_onboarding:
            print(f"[ONBOARDING] Main UI active at step={step}", flush=True)
            return

        tapped = False
        for key in ("skip", "get started", "complete", "finish", "allow", "continue", "next"):
            for txt, node in texts.items():
                if txt == key or txt.startswith(key):
                    c = node_center(node)
                    if c:
                        print(f"[ONBOARDING] step={step} tapping '{txt}' at {c}", flush=True)
                        tap_bounds(c[0], c[1], wait_s=1.2)
                        tapped = True
                        break
            if tapped:
                break
        if not tapped:
            print(f"[ONBOARDING] step={step} waiting (visible={list(texts.keys())[:6]})", flush=True)
            time.sleep(1.2)


def accept_system_vpn_dialog_if_present() -> bool:
    root = dump_ui_xml()
    all_t = " ".join(n.attrib.get("text", "") for n in root.iter("node")).lower()
    if "connection request" in all_t or "vpn connection" in all_t:
        for n in root.iter("node"):
            t = n.attrib.get("text", "").strip().lower()
            if t in ("ok", "accept", "allow"):
                c = node_center(n)
                if c:
                    tap_bounds(c[0], c[1], wait_s=1.2)
                    return True
    return False


def import_profile_real_path(ss_uri: str, label: str) -> bool:
    """Imports profile through MainActivity deep-link confirmation dialog (real LinkParser + Room path)."""
    adb_shell(f"am start -a android.intent.action.VIEW -n {ACT} -d {shlex.quote(ss_uri)}")
    time.sleep(1.5)
    tapped = False
    for _ in range(5):
        root = dump_ui_xml()
        for btn_text in ("import", "add", "ok", "импортировать", "добавить"):
            for n in root.iter("node"):
                if n.attrib.get("text", "").strip().lower() == btn_text:
                    c = node_center(n)
                    if c:
                        tap_bounds(c[0], c[1], wait_s=0.5)
                        tapped = True
                        break
            if tapped:
                break
        if tapped:
            break
        time.sleep(0.8)

    if tapped:
        # Wait up to 6s for MainActivity dialog to dismiss after saveProfile + snackbar
        deadline = time.time() + 6.5
        while time.time() < deadline:
            root = dump_ui_xml()
            texts = " ".join(n.attrib.get("text", "") for n in root.iter("node")).lower()
            if "add profile" not in texts:
                print(f"[IMPORT] Imported {label}", flush=True)
                return True
            time.sleep(0.6)
        print(f"[IMPORT] Confirmed {label} (dialog waited)", flush=True)
        return True
    print(f"[WARN] Could not auto-confirm import dialog for {label}", flush=True)
    return False


_TAB_CACHE: Dict[str, Tuple[int, int]] = {}


def navigate_tab(tab_name: str, use_cache: bool = True) -> bool:
    tlow = tab_name.lower()
    if use_cache and tlow in _TAB_CACHE:
        c = _TAB_CACHE[tlow]
        tap_bounds(c[0], c[1], wait_s=0.9)
        return True
    root = dump_ui_xml()
    for n in root.iter("node"):
        txt = n.attrib.get("text", "").strip().lower()
        cd = n.attrib.get("content-desc", "").strip().lower()
        if txt == tlow or cd == tlow:
            c = node_center(n)
            if c:
                _TAB_CACHE[tlow] = c
                tap_bounds(c[0], c[1], wait_s=1.0)
                return True
    w, h = screen_size()
    frac = {"home": 0.10, "servers": 0.30, "routing": 0.50, "tools": 0.70, "settings": 0.90}
    if tlow in frac:
        c = (int(w * frac[tlow]), h - 28)
        _TAB_CACHE[tlow] = c
        tap_bounds(c[0], c[1], wait_s=1.0)
        return True
    return False


def select_server_in_list(server_name: str) -> bool:
    navigate_tab("Servers")
    w, h = screen_size()
    # Scroll all the way back to top first so cards don't start mid-list
    for _ in range(7):
        adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.35)), str(w // 2), str(int(h * 0.80)), "220")
        time.sleep(0.2)
    for _ in range(10):
        root = dump_ui_xml()
        for n in root.iter("node"):
            if server_name.lower() in n.attrib.get("text", "").lower():
                c = node_center(n)
                if c:
                    tap_bounds(c[0], c[1], wait_s=0.9)
                    return True
        adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.78)), str(w // 2), str(int(h * 0.28)), "280")
        time.sleep(0.45)
    return False


def _scan_visible_latencies(root: ET.Element, target_names: List[str], out: Dict[str, str]) -> None:
    nodes = list(root.iter("node"))
    latency_pat = re.compile(r"^(\d+\s*ms|Timeout|Error|Err|--|--\s*ms|\u2013|-)$", re.IGNORECASE)
    for name in target_names:
        name_y = None
        for n in nodes:
            if name.lower() in n.attrib.get("text", "").lower():
                c = node_center(n)
                if c:
                    name_y = c[1]
                    break
        if name_y is None:
            continue
        best = None
        best_dist = 9999
        for n in nodes:
            txt = n.attrib.get("text", "").strip()
            if latency_pat.match(txt):
                c = node_center(n)
                if c and -30 <= (c[1] - name_y) <= 150:
                    dist = abs(c[1] - name_y)
                    if dist < best_dist:
                        best_dist = dist
                        best = txt
        if best and (name not in out or out[name] in ("NOT_VISIBLE", "NO_BADGE")):
            out[name] = best


def extract_server_latencies(target_names: List[str], xml_save_path: Optional[Path] = None, allow_scroll: bool = True) -> Dict[str, str]:
    """Reads each server card's rendered latency badge, scrolling cleanly top-to-bottom on compact screens."""
    results: Dict[str, str] = {n: "NOT_VISIBLE" for n in target_names}
    w, h = screen_size()
    if allow_scroll:
        for _ in range(6):
            adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.35)), str(w // 2), str(int(h * 0.80)), "220")
            time.sleep(0.2)
    root0 = dump_ui_xml(xml_save_path)
    _scan_visible_latencies(root0, target_names, results)
    if allow_scroll and any(v in ("NOT_VISIBLE", "NO_BADGE") for v in results.values()):
        for idx in range(9):
            adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.78)), str(w // 2), str(int(h * 0.28)), "280")
            time.sleep(0.45)
            root_s = dump_ui_xml()
            _scan_visible_latencies(root_s, target_names, results)
            if all(v not in ("NOT_VISIBLE", "NO_BADGE") for v in results.values()):
                break
        # Scroll back up
        for _ in range(9):
            adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.35)), str(w // 2), str(int(h * 0.80)), "220")
            time.sleep(0.2)
    return results


def parse_ms(badge: str) -> Optional[int]:
    m = re.match(r"^(\d+)\s*ms$", badge.strip(), re.IGNORECASE)
    return int(m.group(1)) if m else None


def trigger_ping_all_and_wait(expected_names: List[str], tag: str, evidence_dir: Path) -> Dict[str, str]:
    navigate_tab("Servers")
    time.sleep(0.6)
    w, h = screen_size()
    # Ensure scrolled to top so toolbar is clean
    tapped = find_and_tap(
        lambda n: "testing" in n.attrib.get("content-desc", "").lower()
        or "ping" in n.attrib.get("content-desc", "").lower()
        or "ping" in n.attrib.get("text", "").lower(),
        wait_s=0.6,
    )
    if not tapped:
        tap_bounds(int(w * 0.58), 64, wait_s=0.6)

    time.sleep(4.5)
    deadline = time.time() + 18.0
    while time.time() < deadline:
        root = dump_ui_xml()
        all_txt = " ".join(n.attrib.get("text", "") for n in root.iter("node")).lower()
        running = bool(re.search(r"testing\s+\d+/", all_txt))
        if not running:
            time.sleep(0.8)
            break
        time.sleep(2.5)

    screencap(evidence_dir / f"ping_{tag}.png")
    final_map = extract_server_latencies(expected_names, evidence_dir / f"ping_{tag}.xml", allow_scroll=True)
    return final_map


_CACHED_CONNECT_CENTER: Optional[Tuple[int, int]] = None


def tap_connect_control(wait_s: float = 0.6, use_cache: bool = False) -> None:
    global _CACHED_CONNECT_CENTER
    if use_cache and _CACHED_CONNECT_CENTER is not None:
        tap_bounds(_CACHED_CONNECT_CENTER[0], _CACHED_CONNECT_CENTER[1], wait_s=wait_s)
        return
    navigate_tab("Home")
    root = dump_ui_xml()
    for n in root.iter("node"):
        cd = n.attrib.get("content-desc", "").lower()
        if "tap to connect" in cd or "tap to disconnect" in cd:
            c = node_center(n)
            if c:
                _CACHED_CONNECT_CENTER = c
                tap_bounds(c[0], c[1], wait_s=wait_s)
                return
    w, h = screen_size()
    _CACHED_CONNECT_CENTER = (w // 2, int(h * 0.50))
    tap_bounds(*_CACHED_CONNECT_CENTER, wait_s=wait_s)


def get_ui_connection_status() -> Tuple[str, bool]:
    """Returns (status_label, has_demo_badge)."""
    root = dump_ui_xml()
    has_demo = False
    status = "UNKNOWN"
    for n in root.iter("node"):
        t = n.attrib.get("text", "").strip()
        cd = n.attrib.get("content-desc", "").strip()
        if t.upper() in ("DEMO", "ДЕМО"):
            has_demo = True
        tl = t.lower()
        cdl = cd.lower()
        if tl == "disconnected" or "tap to connect" in cdl or tl == "not connected":
            if status == "UNKNOWN":
                status = t or "Disconnected"
        elif tl == "connected" or "tap to disconnect" in cdl or tl == "limited traffic":
            status = t or "Connected"
        elif tl in ("connecting", "connecting…", "reconnecting") or "state_connecting" in cdl:
            if status == "UNKNOWN":
                status = t or "Connecting"
        elif (tl in ("error", "failed") or "connection error" in cdl) and status == "UNKNOWN":
            status = t or "Error"
    return status, has_demo


def has_tun0() -> bool:
    res = adb_shell("ip -o link show 2>/dev/null", check=False)
    for line in res.stdout.splitlines():
        if re.search(r"\btun\d+:\s*<[^>]*\bUP\b", line):
            return True
    return False


def has_vpn_service_notification() -> bool:
    res = adb_shell("dumpsys notification --noredact | grep -c 'nebula_vpn_status'", check=False)
    try:
        return int(res.stdout.strip().splitlines()[0]) > 0
    except Exception:
        return False


def is_vpn_dialog_focused() -> bool:
    res = adb_shell("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp|mPackageName=com\\.android\\.vpndialogs'", check=False, timeout=10)
    return "vpndialogs" in res.stdout.lower()


def connect_and_wait(timeout_s: float = 30.0, fast_poll: bool = False) -> Tuple[bool, float, str]:
    t0 = time.monotonic()
    if has_tun0():
        return True, 0.0, "Connected"

    tap_connect_control(wait_s=1.1, use_cache=fast_poll)
    if not fast_poll and is_vpn_dialog_focused():
        accept_system_vpn_dialog_if_present()

    deadline = time.time() + timeout_s
    last_status = "Waiting"
    while time.time() < deadline:
        if has_tun0():
            if fast_poll:
                return True, (time.monotonic() - t0) * 1000.0, "Connected(tun0)"
            st, _ = get_ui_connection_status()
            if st.lower().startswith("connected"):
                return True, (time.monotonic() - t0) * 1000.0, st
            last_status = st
        elif not fast_poll and is_vpn_dialog_focused():
            accept_system_vpn_dialog_if_present()
        time.sleep(0.5)
    return False, (time.monotonic() - t0) * 1000.0, last_status


def disconnect_and_wait(timeout_s: float = 12.0, fast_poll: bool = False) -> Tuple[bool, float, str]:
    t0 = time.monotonic()
    tap_connect_control(wait_s=0.6, use_cache=fast_poll)
    if not fast_poll:
        find_and_tap(
            lambda n: n.attrib.get("text", "").strip().lower() in ("disconnect", "yes", "ok")
            and "tap to disconnect" not in n.attrib.get("content-desc", "").lower(),
            wait_s=0.6,
        )
    deadline = time.time() + timeout_s
    last_status = "Waiting"
    while time.time() < deadline:
        if not has_tun0():
            if fast_poll:
                return True, (time.monotonic() - t0) * 1000.0, "Disconnected"
            st, _ = get_ui_connection_status()
            if "disconnected" in st.lower():
                return True, (time.monotonic() - t0) * 1000.0, st
            last_status = st
        time.sleep(0.4)
    return False, (time.monotonic() - t0) * 1000.0, last_status


def capture_evidence(evidence_dir: Path, run_tag: str) -> None:
    sub = evidence_dir / run_tag
    sub.mkdir(parents=True, exist_ok=True)

    # 1. Pull last_generated_config.json (already sanitized by ProxyVpnService if enabled)
    cfg = adb_shell(f"cat /data/data/{PKG}/files/last_generated_config.json 2>/dev/null || echo 'MISSING'", check=False).stdout
    (sub / "last_generated_config.json").write_text(cfg, encoding="utf-8")

    # 2. Pull Room DB and mask secrets for profile/subscription inspection
    local_db = sub / "nebula_pull.db"
    for suffix in ("", "-wal", "-shm"):
        adb("pull", f"/data/data/{PKG}/databases/nebula.db{suffix}", str(sub / f"nebula_pull.db{suffix}"), check=False)
    if local_db.exists():
        try:
            conn = sqlite3.connect(str(local_db))
            cur = conn.cursor()
            tables = [r[0] for r in cur.execute("SELECT name FROM sqlite_master WHERE type='table'").fetchall()]
            dump_lines = [f"Tables: {tables}"]
            for tbl in tables:
                if "profile" in tbl.lower() or "subscription" in tbl.lower() or "routing" in tbl.lower():
                    cols = [d[0] for d in cur.execute(f"SELECT * FROM {tbl} LIMIT 1").description or []]
                    rows = cur.execute(f"SELECT * FROM {tbl}").fetchall()
                    dump_lines.append(f"\n=== TABLE {tbl} ({len(rows)} rows) ===")
                    for row in rows:
                        rec = {}
                        for k, v in zip(cols, row):
                            kl = k.lower()
                            if any(s in kl for s in ("password", "uuid", "secret", "private", "publickey", "shortid", "token")):
                                rec[k] = "[REDACTED]" if v else ""
                            elif "url" in kl and isinstance(v, str) and "http" in v:
                                rec[k] = re.sub(r"([?&](token|key|pass)=)[^&]+", r"\1[REDACTED]", v)
                            else:
                                rec[k] = v
                        dump_lines.append(json.dumps(rec, ensure_ascii=False))
            conn.close()
            (sub / "room_profiles_masked.txt").write_text("\n".join(dump_lines), encoding="utf-8")
        except Exception as exc:
            (sub / "room_profiles_masked.txt").write_text(f"SQLite read error: {exc}", encoding="utf-8")
        finally:
            for suffix in ("", "-wal", "-shm"):
                p = sub / f"nebula_pull.db{suffix}"
                if p.exists():
                    p.unlink()

    # 3. Pull DataStore / SharedPreferences readable strings (masked)
    ds_list = adb_shell(f"ls -la /data/data/{PKG}/files/datastore /data/data/{PKG}/shared_prefs 2>/dev/null", check=False).stdout
    (sub / "datastore_files.txt").write_text(ds_list, encoding="utf-8")
    ds_pb = sub / "nebula_settings.preferences_pb"
    adb("pull", f"/data/data/{PKG}/files/datastore/nebula_settings.preferences_pb", str(ds_pb), check=False)
    if ds_pb.exists():
        raw = ds_pb.read_bytes()
        ascii_strings = re.findall(rb"[a-zA-Z0-9_.:/\-]{4,}", raw)
        (sub / "settings_datastore_strings.txt").write_text(
            "\n".join(s.decode("ascii", errors="replace") for s in ascii_strings),
            encoding="utf-8",
        )
        ds_pb.unlink()

    # 4. System network & VPN dumps
    (sub / "dumpsys_connectivity_vpn.txt").write_text(
        adb_shell("dumpsys connectivity | grep -A 35 -E 'NetworkAgentInfo.*VPN|Active default network|NetId'", check=False).stdout,
        encoding="utf-8",
    )
    (sub / "ip_rule.txt").write_text(adb_shell("ip rule", check=False).stdout, encoding="utf-8")
    (sub / "ip_route.txt").write_text(adb_shell("ip route show table all | head -n 120", check=False).stdout, encoding="utf-8")

    uid_out = adb_shell(f"dumpsys package {PKG} | grep -E 'userId=|appId=|uid=' | head -n 1", check=False).stdout.strip()
    m_uid = re.search(r"(?:userId|appId|uid)=(\d+)", uid_out)
    uid = m_uid.group(1) if m_uid else "unknown"
    netstats = adb_shell(f"dumpsys netstats detail | grep -A 8 -E 'uid={uid}|tun0' | head -n 80", check=False).stdout
    tun_stats = adb_shell("ip -s link show tun0 2>/dev/null; ip -s link show wlan0; ip -s link show eth0", check=False).stdout
    (sub / "netstats_uid.txt").write_text(f"APP_UID={uid}\n{tun_stats}\n\n{netstats}", encoding="utf-8")

    # 5. App & core logcat + Builder log markers
    (sub / "logcat_app_core.txt").write_text(
        adb_shell("logcat -d -v time -t 1200", check=False).stdout,
        encoding="utf-8",
    )
    screencap(sub / "screen_state.png")


def main() -> int:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(line_buffering=True)
    parser = argparse.ArgumentParser(description="Nebula Android VPN & Latency End-to-End Harness")
    parser.add_argument("--apk", type=Path, default=DEFAULT_APK, help="Target APK to test")
    parser.add_argument("--previous-apk", type=Path, default=DEFAULT_PREV_APK, help="Previous release APK for --mode upgrade")
    parser.add_argument("--mode", choices=["fresh", "upgrade"], default="fresh")
    parser.add_argument("--host-mode", choices=["ip", "hostname", "both"], default="both")
    parser.add_argument("--suite", choices=["core", "matrix"], default="core", help="core=Shadowsocks IP+Host+20cycles; matrix=also VLESS+WS+TLS, Trojan+TLS, Dual-Stack DNS")
    parser.add_argument("--dual-stack-dns", action="store_true", help="Make DNS stub return AAAA alongside A for all *.nebula.test queries")
    parser.add_argument("--cycles", type=int, default=20, help="Connect/disconnect stress cycles (default 20)")
    parser.add_argument("--tag", type=str, default="", help="Optional evidence subdirectory suffix")
    args = parser.parse_args()

    if not args.apk.exists():
        print(f"ERROR: Target APK not found: {args.apk}", file=sys.stderr)
        return 2
    if not SING_BOX_EXE.exists():
        print(f"ERROR: sing-box.exe not found: {SING_BOX_EXE}", file=sys.stderr)
        return 2

    run_id = datetime.datetime.now().strftime("%Y%m%d_%H%M%S") + (f"_{args.tag}" if args.tag else f"_{args.mode}")
    evidence_dir = REPO_ROOT / "docs" / "evidence" / run_id
    nonce = run_id

    env = HarnessEnvironment(evidence_dir, SING_BOX_EXE, nonce, dual_stack_dns=args.dual_stack_dns)
    summary: Dict[str, object] = {
        "run_id": run_id,
        "mode": args.mode,
        "suite": args.suite,
        "dual_stack_dns": args.dual_stack_dns,
        "apk": str(args.apk),
        "previous_apk": str(args.previous_apk) if args.mode == "upgrade" else None,
        "cycles_requested": args.cycles,
        "checks": {},
    }

    print(f"=== Nebula E2E Harness [{run_id}] ===")
    print(f"Evidence directory: {evidence_dir}")
    print(f"Target APK: {args.apk}")

    try:
        env.start()
        adb("wait-for-device")
        adb_shell(f"am force-stop {PKG}", check=False)
        for _ in range(10):
            if not has_tun0():
                break
            time.sleep(0.4)
        setup_emulator_network(DEFAULT_DNS_PORT, DEFAULT_DELAY_PORT)
        adb_shell("ndc resolver flushdefaultif 2>/dev/null || true", check=False)

        # Ground-truth ping & direct 203.0.113.10 block check
        gt_ping = adb_shell("ping -c 4 -W 2 10.0.2.2", check=False).stdout
        (evidence_dir / "ground_truth_ping.txt").write_text(gt_ping, encoding="utf-8")
        print("--- Ground-truth adb shell ping 10.0.2.2 ---")
        print(gt_ping.strip())

        test_hostname = f"node-{run_id[:8]}.nebula.test"
        host_dns_ping = adb_shell(f"ping -c 2 -W 3 {test_hostname} 2>&1", check=False).stdout
        (evidence_dir / "ground_truth_hostname_dns.txt").write_text(host_dns_ping, encoding="utf-8")
        print(f"--- DNS resolution check ({test_hostname}) ---")
        print(host_dns_ping.splitlines()[0] if host_dns_ping else "NO RESPONSE")

        direct_before_ok, direct_before_raw = http_check_through_emulator(uid2000=True)
        summary["checks"]["pre_vpn_203_0_113_10_blocked"] = not direct_before_ok
        print(f"[PRE-CHECK] Direct 203.0.113.10 unreachable with VPN OFF: {not direct_before_ok}")

        # Install build(s)
        uninst = adb("uninstall", PKG, check=False)
        print(f"[UNINSTALL] rc={uninst.returncode} out={uninst.stdout.strip()}", flush=True)
        time.sleep(0.5)
        ip_uri = build_ss_uri("10.0.2.2", DEFAULT_SB_PORT, "Harness-Direct-IP")
        host_uri = build_ss_uri(test_hostname, DEFAULT_SB_PORT, "Harness-Hostname")
        delay_uri = build_ss_uri("10.0.2.2", DEFAULT_DELAY_PORT, "Harness-Delayed-200ms")
        dead_uri = build_ss_uri("10.0.2.2", DEFAULT_UNREACHABLE_PORT, "Harness-Unreachable")

        if args.mode == "upgrade":
            if not args.previous_apk.exists():
                raise FileNotFoundError(f"Previous APK missing: {args.previous_apk}")
            print(f"[INSTALL] Installing previous APK first: {args.previous_apk.name}")
            adb("install", "-r", str(args.previous_apk), timeout=90)
            adb_shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)
            adb("shell", "am", "start", "-S", "-W", "-n", ACT)
            time.sleep(2.0)
            pass_onboarding_via_ui()
            import_profile_real_path(ip_uri, "PreUpgrade-Direct-IP")
            print(f"[UPGRADE] Upgrading to target APK: {args.apk.name}")
            adb("install", "-r", "-d", str(args.apk), timeout=90)
            adb_shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)
        else:
            print(f"[INSTALL] Fresh install: {args.apk.name}")
            adb("install", "-r", str(args.apk), timeout=90)
            adb_shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)

        adb_shell("logcat -c", check=False)
        adb("shell", "am", "start", "-S", "-W", "-n", ACT)
        time.sleep(2.0)
        pass_onboarding_via_ui()

        # Verify DEMO marker NOT shown in normal launch
        ui_status, has_demo = get_ui_connection_status()
        summary["checks"]["no_demo_marker"] = not has_demo
        print(f"[CHECK] Normal launch has no DEMO badge: {not has_demo} (status={ui_status})")

        # Import test profiles via real deep-link confirmation path
        if args.mode == "fresh":
            import_profile_real_path(ip_uri, "Harness-Direct-IP")
        import_profile_real_path(host_uri, "Harness-Hostname")
        import_profile_real_path(delay_uri, "Harness-Delayed-200ms")
        import_profile_real_path(dead_uri, "Harness-Unreachable")

        names = ["Harness-Direct-IP", "Harness-Hostname", "Harness-Delayed-200ms", "Harness-Unreachable"]

        # Check (3): In-app latency test with VPN OFF
        pings_off = trigger_ping_all_and_wait(names, "vpn_off", evidence_dir)
        print(f"[CHECK 3 - VPN OFF PINGS] {pings_off}")
        ip_ms_off = parse_ms(pings_off.get("Harness-Direct-IP", ""))
        host_ms_off = parse_ms(pings_off.get("Harness-Hostname", ""))
        delay_ms_off = parse_ms(pings_off.get("Harness-Delayed-200ms", ""))
        dead_badge_off = pings_off.get("Harness-Unreachable", "")
        dead_ms_off = parse_ms(dead_badge_off)

        delay_ok_off = (delay_ms_off is not None and ip_ms_off is not None and (delay_ms_off - ip_ms_off) >= 120 and delay_ms_off >= 160)
        dead_ok_off = (dead_ms_off is None)  # Must fail/Timeout/-- rather than return tiny ms!
        ip_plausible_off = (ip_ms_off is not None and ip_ms_off >= 1)
        summary["checks"]["vpn_off_pings"] = pings_off
        summary["checks"]["vpn_off_delay_sensitive"] = delay_ok_off
        summary["checks"]["vpn_off_unreachable_fails"] = dead_ok_off
        summary["checks"]["vpn_off_hostname_ok"] = (host_ms_off is not None and host_ms_off >= 1)

        # Select Harness-Direct-IP and connect
        selected_ok = select_server_in_list("Harness-Direct-IP")
        print(f"[SELECT] Harness-Direct-IP selected={selected_ok}")
        connect_timeout = 50.0 if args.mode == "upgrade" else 30.0
        conn_ok, conn_ms, conn_status = connect_and_wait(timeout_s=connect_timeout)
        summary["checks"]["connect_direct_ip"] = conn_ok
        summary["checks"]["connect_direct_ip_ms"] = round(conn_ms, 1)
        print(f"[CONNECT - Direct IP] ok={conn_ok} ({conn_ms:.0f} ms, ui='{conn_status}', tun0={has_tun0()})")

        # Check (1) & (2): Tunnel data-path proof (203.0.113.10:80)
        if conn_ok:
            tunnel_ok, tunnel_raw = http_check_through_emulator(uid2000=True)
            host_hits = [r for r in env.http_server.request_log if nonce in r.get("path", "") or r.get("path") == "/check"]
            sb_log = (evidence_dir / "server_singbox.log").read_text(encoding="utf-8", errors="replace") if (evidence_dir / "server_singbox.log").exists() else ""
            chain_logged = (TARGET_MARKER_IP in sb_log) and (len(host_hits) > 0)
        else:
            tunnel_ok, tunnel_raw = False, "Skipped because VPN failed to reach Connected+tun0"
            chain_logged = False
            host_hits = []
        summary["checks"]["tunnel_http_203_0_113_10"] = tunnel_ok
        summary["checks"]["host_server_chain_logged"] = chain_logged
        summary["checks"]["http_hits_count"] = len(host_hits)
        (evidence_dir / "tunnel_http_probe.txt").write_text(tunnel_raw, encoding="utf-8")
        print(f"[CHECK 1 - TUNNEL HTTP] pass={tunnel_ok} raw={tunnel_raw[:160].replace(chr(10), ' ')}")
        print(f"[CHECK 2 - HOST CHAIN LOG] pass={chain_logged} http_hits={len(host_hits)}")

        # Check (4): In-app latency test WITH VPN ON
        pings_on = trigger_ping_all_and_wait(names, "vpn_on", evidence_dir)
        print(f"[CHECK 4 - VPN ON PINGS] {pings_on}")
        ip_ms_on = parse_ms(pings_on.get("Harness-Direct-IP", ""))
        delay_ms_on = parse_ms(pings_on.get("Harness-Delayed-200ms", ""))
        dead_ms_on = parse_ms(pings_on.get("Harness-Unreachable", ""))
        delay_ok_on = (delay_ms_on is not None and ip_ms_on is not None and (delay_ms_on - ip_ms_on) >= 120 and delay_ms_on >= 160)
        dead_ok_on = (dead_ms_on is None)
        summary["checks"]["vpn_on_pings"] = pings_on
        summary["checks"]["vpn_on_delay_sensitive"] = delay_ok_on
        summary["checks"]["vpn_on_unreachable_fails"] = dead_ok_on

        # Capture full system & app evidence while connected
        capture_evidence(evidence_dir, "connected_direct_ip")

        # Check (5): Clean disconnect
        disc_ok, disc_ms, disc_st = disconnect_and_wait(timeout_s=12.0)
        post_disc_blocked, _ = http_check_through_emulator(uid2000=True)
        summary["checks"]["disconnect_clean"] = disc_ok and not post_disc_blocked
        summary["checks"]["disconnect_ms"] = round(disc_ms, 1)
        print(f"[CHECK 5 - DISCONNECT] ok={disc_ok} ({disc_ms:.0f} ms, ui='{disc_st}', post_203_blocked={not post_disc_blocked})")

        # Hostname server connect check (H2 proof)
        if args.host_mode in ("hostname", "both"):
            select_server_in_list("Harness-Hostname")
            h_conn_ok, h_conn_ms, _ = connect_and_wait(timeout_s=connect_timeout)
            h_http_ok, h_http_raw = http_check_through_emulator(uid2000=True) if h_conn_ok else (False, "Not connected")
            capture_evidence(evidence_dir, "connected_hostname")
            h_disc_ok, _, _ = disconnect_and_wait(timeout_s=15.0)
            summary["checks"]["hostname_connect_and_traffic"] = h_conn_ok and h_http_ok and h_disc_ok
            print(f"[HOSTNAME CHECK] connect={h_conn_ok} traffic={h_http_ok} disconnect={h_disc_ok}")
            select_server_in_list("Harness-Direct-IP")

        # Extended matrix checks: VLESS+WS+TLS, Trojan+TLS, Dual-Stack DNS (AAAA + A with IPv6 OFF)
        if args.suite == "matrix":
            dual_host = f"dual-{run_id[:8]}.nebula.test"
            matrix_cases = [
                ("Harness-VLESS-WSTLS", build_vless_ws_tls_uri("10.0.2.2", DEFAULT_VLESS_PORT, "Harness-VLESS-WSTLS", sni=test_hostname)),
                ("Harness-Trojan-TLS", build_trojan_tls_uri("10.0.2.2", DEFAULT_TROJAN_PORT, "Harness-Trojan-TLS", sni=test_hostname)),
                ("Harness-DualStack-DNS", build_ss_uri(dual_host, DEFAULT_SB_PORT, "Harness-DualStack-DNS")),
            ]
            matrix_results: Dict[str, dict] = {}
            for m_label, m_uri in matrix_cases:
                imp_ok = import_profile_real_path(m_uri, m_label)
                pings_m = trigger_ping_all_and_wait([m_label], f"matrix_{m_label}", evidence_dir)
                sel_ok = select_server_in_list(m_label)
                m_conn_ok, m_conn_ms, m_conn_st = connect_and_wait(timeout_s=connect_timeout)
                m_http_ok, m_http_raw = http_check_through_emulator(uid2000=True) if m_conn_ok else (False, "Not connected")
                capture_evidence(evidence_dir, f"matrix_{m_label}")
                m_disc_ok, _, _ = disconnect_and_wait(timeout_s=15.0) if has_tun0() else (True, 0.0, "Disconnected")
                matrix_results[m_label] = {
                    "imported": imp_ok,
                    "ping": pings_m.get(m_label, "MISSING"),
                    "selected": sel_ok,
                    "connect_ok": m_conn_ok,
                    "connect_ms": round(m_conn_ms, 1),
                    "connect_ui": m_conn_st,
                    "traffic_ok": m_http_ok,
                    "traffic_raw": m_http_raw[:160],
                    "disconnect_ok": m_disc_ok,
                }
                print(f"[MATRIX {m_label}] {matrix_results[m_label]}", flush=True)
            # Live hot-switch / reloadConfig cycle while connected (VLESS+WS+TLS -> Trojan+TLS)
            select_server_in_list("Harness-VLESS-WSTLS")
            sw_c1, _, _ = connect_and_wait(timeout_s=connect_timeout)
            sw_sel = select_server_in_list("Harness-Trojan-TLS") if sw_c1 else False
            time.sleep(2.5)
            sw_http_ok, _ = http_check_through_emulator(uid2000=True) if sw_sel else (False, "hot switch skip")
            sw_disc_ok, _, _ = disconnect_and_wait(timeout_s=15.0) if has_tun0() else (True, 0.0, "Disconnected")
            summary["checks"]["hot_switch_cycle"] = {
                "connected_first": sw_c1,
                "switched_selected": sw_sel,
                "post_switch_traffic_ok": sw_http_ok,
                "disconnect_ok": sw_disc_ok,
            }
            print(f"[HOT-SWITCH CHECK] {summary['checks']['hot_switch_cycle']}", flush=True)
            summary["checks"]["matrix"] = matrix_results
            summary["checks"]["matrix_all_ok"] = (
                all(
                    r["imported"] and r["connect_ok"] and r["traffic_ok"] and r["disconnect_ok"]
                    for r in matrix_results.values()
                )
                and sw_c1 and sw_sel and sw_http_ok and sw_disc_ok
            )
            select_server_in_list("Harness-Direct-IP")

        # Check (6): 20 connect/disconnect cycles
        cycle_failures = []
        cycles_passed = 0
        if args.cycles > 0:
            # Ensure we are on Home & cache exact Connect control bounds before fast cycles
            navigate_tab("Home")
            for c_idx in range(1, args.cycles + 1):
                c_ok, _, c_st = connect_and_wait(timeout_s=15.0, fast_poll=True)
                d_ok, _, d_st = disconnect_and_wait(timeout_s=12.0, fast_poll=True)
                if c_ok and d_ok:
                    cycles_passed += 1
                    if c_idx % 5 == 0 or c_idx == args.cycles:
                        print(f"[CYCLE {c_idx}/{args.cycles}] OK", flush=True)
                else:
                    cycle_failures.append({"cycle": c_idx, "connect_ok": c_ok, "conn_st": c_st, "disc_ok": d_ok, "disc_st": d_st})
                    print(f"[CYCLE {c_idx}/{args.cycles}] FAIL connect={c_ok}({c_st}) disc={d_ok}({d_st})", flush=True)
                    break
            print(f"[CHECK 6 - CYCLES] {cycles_passed}/{args.cycles} passed", flush=True)
        summary["checks"]["cycles_passed"] = cycles_passed
        summary["checks"]["cycle_failures"] = cycle_failures

        # Check ANRs
        anr_lines = [
            ln for ln in adb_shell("logcat -d -b events -t 800", check=False).stdout.splitlines()
            if "am_anr" in ln and PKG in ln
        ]
        summary["checks"]["anr_count"] = len(anr_lines)
        (evidence_dir / "anr_events.txt").write_text("\n".join(anr_lines), encoding="utf-8")

        all_passed = all([
            summary["checks"]["pre_vpn_203_0_113_10_blocked"],
            summary["checks"]["no_demo_marker"],
            ip_plausible_off,
            delay_ok_off,
            dead_ok_off,
            conn_ok,
            tunnel_ok,
            chain_logged,
            delay_ok_on,
            dead_ok_on,
            summary["checks"]["disconnect_clean"],
            summary["checks"].get("hostname_connect_and_traffic", True),
            summary["checks"].get("matrix_all_ok", True),
            cycles_passed == args.cycles,
            len(anr_lines) == 0,
        ])
        summary["overall_pass"] = all_passed
        (evidence_dir / "harness_summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
        print(f"\n=== OVERALL HARNESS VERDICT: {'PASS' if all_passed else 'FAIL'} ===")
        print(f"Summary saved to: {evidence_dir / 'harness_summary.json'}")
        return 0 if all_passed else 1
    finally:
        cleanup_emulator_network()
        env.stop()


if __name__ == "__main__":
    raise SystemExit(main())
