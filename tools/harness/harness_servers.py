import base64
import datetime
import http.server
import ipaddress
import json
import os
import socket
import socketserver
import struct
import subprocess
import threading
import time
from pathlib import Path
from typing import Dict, List, Optional, Tuple


DEFAULT_HTTP_PORT = 18080
DEFAULT_SB_PORT = 18388
DEFAULT_VLESS_PORT = 18443
DEFAULT_TROJAN_PORT = 18444
DEFAULT_DELAY_PORT = 18389
DEFAULT_UNREACHABLE_PORT = 18399
DEFAULT_DNS_PORT = 15353
DEFAULT_SS_METHOD = "aes-128-gcm"
DEFAULT_SS_PASSWORD = "nebula-harness-2026"
DEFAULT_VLESS_UUID = "11111111-2222-3333-4444-555555555555"
DEFAULT_TROJAN_PASSWORD = "nebula-trojan-2026"
TARGET_MARKER_IP = "203.0.113.10"
HARNESS_HOSTNAME = "harness-node.nebula.test"
DUAL_STACK_IPV6 = "2001:db8::99"


def build_ss_uri(host: str, port: int, name: str, method: str = DEFAULT_SS_METHOD, password: str = DEFAULT_SS_PASSWORD) -> str:
    userinfo = base64.urlsafe_b64encode(f"{method}:{password}".encode("utf-8")).decode("ascii").rstrip("=")
    return f"ss://{userinfo}@{host}:{port}#{name}"


def build_vless_ws_tls_uri(
    host: str,
    port: int,
    name: str,
    uuid_str: str = DEFAULT_VLESS_UUID,
    sni: str = HARNESS_HOSTNAME,
    ws_path: str = "/ws",
) -> str:
    return (
        f"vless://{uuid_str}@{host}:{port}"
        f"?encryption=none&security=tls&type=ws&path={ws_path}&sni={sni}&allowInsecure=1#{name}"
    )


def build_trojan_tls_uri(
    host: str,
    port: int,
    name: str,
    password: str = DEFAULT_TROJAN_PASSWORD,
    sni: str = HARNESS_HOSTNAME,
) -> str:
    return f"trojan://{password}@{host}:{port}?security=tls&sni={sni}&allowInsecure=1#{name}"


def generate_self_signed_tls_files(cert_path: Path, key_path: Path) -> None:
    """Generates a self-signed ECDSA P-256 certificate for local sing-box TLS/VLESS/Trojan testing."""
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import ec
    from cryptography.x509.oid import NameOID

    key = ec.generate_private_key(ec.SECP256R1())
    now = datetime.datetime.now(datetime.timezone.utc)
    subject = issuer = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "*.nebula.test")])
    alt_names = x509.SubjectAlternativeName(
        [
            x509.DNSName("harness-node.nebula.test"),
            x509.DNSName("*.nebula.test"),
            x509.IPAddress(ipaddress.ip_address("10.0.2.2")),
            x509.IPAddress(ipaddress.ip_address("127.0.0.1")),
        ]
    )
    cert = (
        x509.CertificateBuilder()
        .subject_name(subject)
        .issuer_name(issuer)
        .public_key(key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(now - datetime.timedelta(days=1))
        .not_valid_after(now + datetime.timedelta(days=365))
        .add_extension(alt_names, critical=False)
        .sign(key, hashes.SHA256())
    )
    key_path.write_bytes(
        key.private_bytes(
            serialization.Encoding.PEM,
            serialization.PrivateFormat.PKCS8,
            serialization.NoEncryption(),
        )
    )
    cert_path.write_bytes(cert.public_bytes(serialization.Encoding.PEM))


class _TrackingHTTPHandler(http.server.BaseHTTPRequestHandler):
    server_version = "NebulaHarnessHTTP/1.0"

    def log_message(self, format: str, *args) -> None:
        return  # handled via structured file/memory log

    def do_GET(self) -> None:
        ts = datetime.datetime.now().isoformat(timespec="milliseconds")
        entry = {
            "timestamp": ts,
            "peer": f"{self.client_address[0]}:{self.client_address[1]}",
            "method": "GET",
            "path": self.path,
            "host": self.headers.get("Host", ""),
            "user_agent": self.headers.get("User-Agent", ""),
        }
        self.server.request_log.append(entry)
        with self.server.log_lock:
            with self.server.log_path.open("a", encoding="utf-8") as fh:
                fh.write(json.dumps(entry) + "\n")
        body = f"NEBULA_HARNESS_OK nonce={self.server.nonce} path={self.path}\n".encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(body)


class TrackingHTTPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, bind_addr: Tuple[str, int], log_path: Path, nonce: str):
        self.log_path = log_path
        self.nonce = nonce
        self.log_lock = threading.Lock()
        self.request_log: List[dict] = []
        super().__init__(bind_addr, _TrackingHTTPHandler)


class DelayingTcpForwarder:
    """Forwards TCP connections from listen_port -> target_port, logging connections."""

    def __init__(
        self,
        listen_host: str,
        listen_port: int,
        target_host: str,
        target_port: int,
        log_path: Path,
        post_accept_delay_ms: int = 0,
    ):
        self.listen_host = listen_host
        self.listen_port = listen_port
        self.target_host = target_host
        self.target_port = target_port
        self.log_path = log_path
        self.post_accept_delay_ms = post_accept_delay_ms
        self._stop_event = threading.Event()
        self._sock: Optional[socket.socket] = None
        self._thread: Optional[threading.Thread] = None
        self.connection_count = 0

    def start(self) -> None:
        self._sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self._sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self._sock.bind((self.listen_host, self.listen_port))
        self._sock.listen(64)
        self._sock.settimeout(0.5)
        self._thread = threading.Thread(target=self._serve, daemon=True)
        self._thread.start()

    def _serve(self) -> None:
        while not self._stop_event.is_set():
            try:
                client, addr = self._sock.accept()
            except socket.timeout:
                continue
            except OSError:
                break
            self.connection_count += 1
            threading.Thread(target=self._handle_client, args=(client, addr), daemon=True).start()

    def _handle_client(self, client: socket.socket, addr: Tuple[str, int]) -> None:
        upstream = None
        try:
            if self.post_accept_delay_ms > 0:
                time.sleep(self.post_accept_delay_ms / 1000.0)
            upstream = socket.create_connection((self.target_host, self.target_port), timeout=5.0)
            with self.log_path.open("a", encoding="utf-8") as fh:
                fh.write(f"{datetime.datetime.now().isoformat(timespec='milliseconds')} forward {addr[0]}:{addr[1]} -> {self.target_host}:{self.target_port}\n")

            def pipe(src: socket.socket, dst: socket.socket) -> None:
                try:
                    while not self._stop_event.is_set():
                        data = src.recv(16384)
                        if not data:
                            break
                        dst.sendall(data)
                except OSError:
                    pass
                finally:
                    try:
                        dst.shutdown(socket.SHUT_WR)
                    except OSError:
                        pass

            t1 = threading.Thread(target=pipe, args=(client, upstream), daemon=True)
            t2 = threading.Thread(target=pipe, args=(upstream, client), daemon=True)
            t1.start()
            t2.start()
            t1.join(timeout=15.0)
            t2.join(timeout=15.0)
        except OSError:
            pass
        finally:
            try:
                client.close()
            except OSError:
                pass
            if upstream:
                try:
                    upstream.close()
                except OSError:
                    pass

    def stop(self) -> None:
        self._stop_event.set()
        if self._sock:
            try:
                self._sock.close()
            except OSError:
                pass


def _parse_dns_qname(packet: bytes) -> Tuple[str, int, int, int]:
    """Returns (qname, qtype, qclass, question_end_offset)."""
    idx = 12
    labels = []
    n = len(packet)
    while idx < n:
        length = packet[idx]
        idx += 1
        if length == 0:
            break
        if length >= 192:
            idx += 1
            break
        labels.append(packet[idx : idx + length].decode("ascii", errors="replace"))
        idx += length
    if idx + 4 > n:
        return ".".join(labels).lower(), 1, 1, n
    qtype, qclass = struct.unpack("!HH", packet[idx : idx + 4])
    return ".".join(labels).lower(), qtype, qclass, idx + 4


def _build_dns_a_response(query: bytes, qend: int, ip_str: str, ttl: int = 30) -> bytes:
    txid = query[:2]
    # Standard response, recursion available, NOERROR, 1 question, 1 answer
    flags = b"\x81\x80"
    header = txid + flags + struct.pack("!HHHH", 1, 1, 0, 0)
    question = query[12:qend]
    rdata = socket.inet_aton(ip_str)
    answer = struct.pack("!HHHIH", 0xC00C, 1, 1, ttl, 4) + rdata
    return header + question + answer


def _build_dns_nxdomain(query: bytes, qend: int, rcode: int = 3) -> bytes:
    txid = query[:2]
    flags = struct.pack("!H", 0x8180 | (rcode & 0x0F))
    header = txid + flags + struct.pack("!HHHH", 1, 0, 0, 0)
    return header + query[12:qend]


def _build_dns_aaaa_response(query: bytes, qend: int, ipv6_str: str, ttl: int = 30) -> bytes:
    txid = query[:2]
    flags = b"\x81\x80"
    header = txid + flags + struct.pack("!HHHH", 1, 1, 0, 0)
    question = query[12:qend]
    rdata = socket.inet_pton(socket.AF_INET6, ipv6_str)
    answer = struct.pack("!HHHIH", 0xC00C, 28, 1, ttl, 16) + rdata
    return header + question + answer


class HarnessDnsStub:
    """Minimal UDP DNS server resolving *.nebula.test -> 10.0.2.2 (plus optional AAAA for dual-stack repro)."""

    def __init__(
        self,
        listen_host: str,
        listen_port: int,
        log_path: Path,
        upstream_dns: str = "8.8.8.8",
        dual_stack_all: bool = False,
    ):
        self.listen_host = listen_host
        self.listen_port = listen_port
        self.log_path = log_path
        self.upstream_dns = upstream_dns
        self.dual_stack_all = dual_stack_all
        self._stop = threading.Event()
        self._sock: Optional[socket.socket] = None
        self._thread: Optional[threading.Thread] = None
        self.queries: List[dict] = []

    def start(self) -> None:
        self._sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self._sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self._sock.bind((self.listen_host, self.listen_port))
        self._sock.settimeout(0.5)
        self._thread = threading.Thread(target=self._serve, daemon=True)
        self._thread.start()

    def _serve(self) -> None:
        while not self._stop.is_set():
            try:
                data, client_addr = self._sock.recvfrom(4096)
            except socket.timeout:
                continue
            except OSError:
                break
            if len(data) < 12:
                continue
            qname, qtype, qclass, qend = _parse_dns_qname(data)
            action = "NXDOMAIN"
            resp = _build_dns_nxdomain(data, qend, rcode=3)

            if qname == HARNESS_HOSTNAME or qname.endswith(".nebula.test"):
                if qtype == 1:  # A
                    resp = _build_dns_a_response(data, qend, "10.0.2.2", ttl=30)
                    action = "A->10.0.2.2"
                elif qtype == 28 and (self.dual_stack_all or qname.startswith("dual-")):  # AAAA
                    resp = _build_dns_aaaa_response(data, qend, DUAL_STACK_IPV6, ttl=30)
                    action = f"AAAA->{DUAL_STACK_IPV6}"
                else:
                    # NOERROR empty answer for non-dual AAAA/HTTPS so IPv4 A lookup succeeds cleanly
                    txid = data[:2]
                    resp = txid + b"\x81\x80" + struct.pack("!HHHH", 1, 0, 0, 0) + data[12:qend]
                    action = f"EMPTY(qtype={qtype})"
            elif qname.endswith(".invalid"):
                action = "NXDOMAIN"
            else:
                # Best-effort upstream UDP forward with short timeout
                try:
                    up = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                    up.settimeout(1.5)
                    up.sendto(data, (self.upstream_dns, 53))
                    resp, _ = up.recvfrom(4096)
                    up.close()
                    action = f"FORWARD->{self.upstream_dns}"
                except OSError:
                    resp = _build_dns_nxdomain(data, qend, rcode=2)  # SERVFAIL
                    action = "SERVFAIL"

            rec = {
                "ts": datetime.datetime.now().isoformat(timespec="milliseconds"),
                "client": f"{client_addr[0]}:{client_addr[1]}",
                "qname": qname,
                "qtype": qtype,
                "action": action,
            }
            self.queries.append(rec)
            with self.log_path.open("a", encoding="utf-8") as fh:
                fh.write(json.dumps(rec) + "\n")
            try:
                self._sock.sendto(resp, client_addr)
            except OSError:
                pass

    def stop(self) -> None:
        self._stop.set()
        if self._sock:
            try:
                self._sock.close()
            except OSError:
                pass


class SingBoxServerProcess:
    def __init__(self, sing_box_exe: Path, config_path: Path, log_path: Path):
        self.sing_box_exe = sing_box_exe
        self.config_path = config_path
        self.log_path = log_path
        self.proc: Optional[subprocess.Popen] = None
        self._log_fh = None

    @staticmethod
    def write_server_config(
        config_path: Path,
        listen_port: int = DEFAULT_SB_PORT,
        http_port: int = DEFAULT_HTTP_PORT,
        method: str = DEFAULT_SS_METHOD,
        password: str = DEFAULT_SS_PASSWORD,
        cert_path: Optional[Path] = None,
        key_path: Optional[Path] = None,
        vless_port: int = DEFAULT_VLESS_PORT,
        trojan_port: int = DEFAULT_TROJAN_PORT,
    ) -> dict:
        inbounds = [
            {
                "type": "shadowsocks",
                "tag": "ss-in",
                "listen": "0.0.0.0",
                "listen_port": listen_port,
                "method": method,
                "password": password,
            }
        ]
        if cert_path and key_path and cert_path.exists() and key_path.exists():
            tls_block = {
                "enabled": True,
                "certificate_path": str(cert_path),
                "key_path": str(key_path),
            }
            inbounds.append(
                {
                    "type": "vless",
                    "tag": "vless-ws-in",
                    "listen": "0.0.0.0",
                    "listen_port": vless_port,
                    "users": [{"uuid": DEFAULT_VLESS_UUID}],
                    "tls": tls_block,
                    "transport": {"type": "ws", "path": "/ws"},
                }
            )
            inbounds.append(
                {
                    "type": "trojan",
                    "tag": "trojan-tls-in",
                    "listen": "0.0.0.0",
                    "listen_port": trojan_port,
                    "users": [{"password": DEFAULT_TROJAN_PASSWORD}],
                    "tls": tls_block,
                }
            )
        cfg = {
            "log": {"level": "debug", "timestamp": True},
            "inbounds": inbounds,
            "outbounds": [
                {"type": "direct", "tag": "direct"}
            ],
            "route": {
                "rules": [
                    {
                        "ip_cidr": [f"{TARGET_MARKER_IP}/32"],
                        "action": "route-options",
                        "override_address": "127.0.0.1",
                        "override_port": http_port,
                    }
                ],
                "final": "direct",
            },
        }
        config_path.write_text(json.dumps(cfg, indent=2), encoding="utf-8")
        return cfg

    def check_and_start(self) -> None:
        check = subprocess.run(
            [str(self.sing_box_exe), "check", "-c", str(self.config_path)],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        if check.returncode != 0:
            raise RuntimeError(f"sing-box server check failed:\n{check.stdout}\n{check.stderr}")
        self._log_fh = self.log_path.open("w", encoding="utf-8", errors="replace")
        self.proc = subprocess.Popen(
            [str(self.sing_box_exe), "run", "-c", str(self.config_path)],
            stdout=self._log_fh,
            stderr=subprocess.STDOUT,
        )
        time.sleep(0.6)
        if self.proc.poll() is not None:
            raise RuntimeError(f"sing-box server exited prematurely rc={self.proc.returncode}")

    def stop(self) -> None:
        if self.proc and self.proc.poll() is None:
            self.proc.terminate()
            try:
                self.proc.wait(timeout=4)
            except subprocess.TimeoutExpired:
                self.proc.kill()
        if self._log_fh:
            self._log_fh.close()
            self._log_fh = None


class HarnessEnvironment:
    def __init__(self, evidence_dir: Path, sing_box_exe: Path, nonce: str, dual_stack_dns: bool = False):
        self.evidence_dir = evidence_dir
        self.sing_box_exe = sing_box_exe
        self.nonce = nonce
        self.evidence_dir.mkdir(parents=True, exist_ok=True)
        self.http_server = TrackingHTTPServer(
            ("127.0.0.1", DEFAULT_HTTP_PORT),
            self.evidence_dir / "http_server.log",
            nonce,
        )
        self.dns_stub = HarnessDnsStub(
            "0.0.0.0",
            DEFAULT_DNS_PORT,
            self.evidence_dir / "dns_stub.log",
            dual_stack_all=dual_stack_dns,
        )
        self.delay_forwarder = DelayingTcpForwarder(
            "0.0.0.0",
            DEFAULT_DELAY_PORT,
            "127.0.0.1",
            DEFAULT_SB_PORT,
            self.evidence_dir / "delay_forwarder.log",
            post_accept_delay_ms=200,
        )
        self.cert_path = self.evidence_dir / "harness_cert.pem"
        self.key_path = self.evidence_dir / "harness_key.pem"
        generate_self_signed_tls_files(self.cert_path, self.key_path)
        self.sb_config_path = self.evidence_dir / "server_singbox.json"
        SingBoxServerProcess.write_server_config(
            self.sb_config_path,
            cert_path=self.cert_path,
            key_path=self.key_path,
        )
        self.sb_server = SingBoxServerProcess(
            sing_box_exe,
            self.sb_config_path,
            self.evidence_dir / "server_singbox.log",
        )
        self._http_thread: Optional[threading.Thread] = None

    def start(self) -> None:
        self._http_thread = threading.Thread(target=self.http_server.serve_forever, daemon=True)
        self._http_thread.start()
        self.dns_stub.start()
        self.sb_server.check_and_start()
        self.delay_forwarder.start()

    def stop(self) -> None:
        self.delay_forwarder.stop()
        self.sb_server.stop()
        self.dns_stub.stop()
        try:
            self.http_server.shutdown()
            self.http_server.server_close()
        except OSError:
            pass
