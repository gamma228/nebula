"""One-command full E2E integration runner for Nebula (G4 / G5):
1. Fresh install + 20 connect/disconnect cycles + Direct-IP/Hostname/Delayed/Unreachable checks.
2. Protocol & hot-switch matrix (Shadowsocks, VLESS+WS+TLS, Trojan+TLS, DualStack-DNS, hot switch).
3. Upgrade install over release/nebula-universal-release.apk + 5 connect/disconnect cycles + backup verification.
"""
import argparse
import json
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HARNESS = Path(__file__).resolve().parent / "run_harness.py"


def run_step(cmd: list[str]) -> int:
    print(f"\n>>> EXEC: {' '.join(cmd)}", flush=True)
    proc = subprocess.run(cmd, cwd=str(ROOT))
    return proc.returncode


def main() -> int:
    parser = argparse.ArgumentParser(description="One-command Nebula full VPN/latency integration suite")
    parser.add_argument("--apk", type=Path, default=ROOT / "release" / "app-x86_64-release.apk")
    parser.add_argument("--previous-apk", type=Path, default=ROOT / "release" / "nebula-universal-release.apk")
    parser.add_argument("--cycles", type=int, default=20)
    parser.add_argument("--upgrade-cycles", type=int, default=5)
    parser.add_argument("--tag", default="full_suite")
    args = parser.parse_args()

    ts = datetime.now().strftime("%Y%m%d_%H%M%S")
    out_dir = ROOT / "docs" / "evidence" / f"{ts}_{args.tag}"
    out_dir.mkdir(parents=True, exist_ok=True)

    runs = [
        ("fresh_20c", [sys.executable, str(HARNESS), "--apk", str(args.apk), "--mode", "fresh", "--suite", "core", "--cycles", str(args.cycles), "--tag", f"{args.tag}_fresh"]),
        ("matrix", [sys.executable, str(HARNESS), "--apk", str(args.apk), "--mode", "fresh", "--suite", "matrix", "--cycles", "0", "--tag", f"{args.tag}_matrix"]),
        ("upgrade", [sys.executable, str(HARNESS), "--apk", str(args.apk), "--previous-apk", str(args.previous_apk), "--mode", "upgrade", "--suite", "core", "--cycles", str(args.upgrade_cycles), "--tag", f"{args.tag}_upgrade"]),
    ]

    results = {}
    all_ok = True
    for name, cmd in runs:
        rc = run_step(cmd)
        results[name] = (rc == 0)
        if rc != 0:
            all_ok = False

    summary = {
        "timestamp": ts,
        "apk": str(args.apk),
        "previous_apk": str(args.previous_apk),
        "runs": results,
        "overall_pass": all_ok,
    }
    (out_dir / "full_suite_summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(f"\n=== FULL SUITE SUMMARY: {json.dumps(summary)} ===", flush=True)
    return 0 if all_ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
