# Security Policy & Architecture

## Network and storage behavior in 2.0.3

The protections below apply to the client. A provider, server profile, operating system or application can affect which traffic is routed through a tunnel.

### Windows desktop

- System proxy mode changes the current user's WinINET settings. Applications that ignore those settings can still use their own network paths. TUN requires administrator rights.
- The optional Windows TUN Kill Switch uses a [dynamic Windows Filtering Platform session](https://learn.microsoft.com/en-us/windows/win32/api/fwpmtypes/ns-fwpmtypes-fwpm_session0) in the Nebula desktop process. Closing or killing **Nebula itself** removes its filters. There is no boot-time or always-on protection. Keep the desktop app running after a core failure to maintain the lock.
- Before launching the protected core, Nebula installs outbound IPv4 and IPv6 blocks. The policy covers [ALE authorization, outbound transport and outbound IP packets](https://learn.microsoft.com/en-us/windows/win32/fwp/filtering-conditions-available-at-each-filtering-layer). It permits loopback, the session's virtual adapter, and the pinned VPN endpoint. ALE checks the executable path and destination port, transport checks the destination port, and packets are restricted by address. The guard blocks local network access and can interfere with DHCP renewals, IPv6 neighbor discovery, captive portals and network changes. If connectivity fails, disconnect explicitly before changing networks.
- A hostname endpoint requires a pre-session [HTTPS DNS lookup](https://developers.cloudflare.com/1.1.1.1/encryption/dns-over-https/make-api-requests/dns-json/) via Cloudflare at 1.1.1.1. No protection is claimed during this bootstrap or before filter installation. The connected core uses one pinned server and proxied DNS over HTTPS. Custom plaintext DNS, direct routes, LAN sharing and automatic selection are suspended. A different hostname requires a manual disconnect. Enabling FakeDNS can return synthetic addresses.
- After an unexpected core exit the controller retains the block through a retry. Disconnect or **Restore internet** stops the core, flushes DNS for TUN and closes Nebula's filter session. Closing the app also releases the session. A filter error is reported to the user. This implementation still needs an elevated end-to-end Windows test. See [the validation record](docs/verification-2.0.3.md) before relying on it.
- Nebula journals the WinINET endpoint and the prior settings before activation. Automatic recovery checks the endpoint before restoring it. Recovery leaves unrelated WinHTTP, PAC, route and DNS policy entries alone. Review suspected leftover policies manually in Windows. The desktop repair action stops the connection and checks direct internet access.
- The packaged client checks the pinned SHA-256 values for sing-box and, for TUN, Wintun. Both configuration validation and startup use standard input. The local API requires a per-session secret. Local readiness does not establish that the remote server is reachable.
- Windows DPAPI protects profile credentials, transport paths, subscription URLs and the LAN password. Server names and addresses, rules and UI preferences remain readable. DPAPI does not isolate applications running as the same Windows user. Legacy profile and subscription files migrate on first read. Keep an encrypted backup before downgrading, as older clients cannot read all migrated fields.
- Desktop backup export requires a password. Restore still accepts legacy backups and leaves auto-connect and LAN sharing off. Store the password separately.
- The IP check contacts Cloudflare, ipwho.is and, if needed, ipify. It uses the local proxy during an active session and a direct connection when disconnected. It does not test DNS or IPv6 leaks. The exported doctor summary omits log lines, endpoints and details. Review logs separately before sharing.

### Shared subscription transport and Android

- A numeric server address no longer implicitly disables TLS certificate verification. Imported profiles may explicitly request insecure TLS. The protected Windows mode refuses those profiles. Outside that mode, review provider settings before connecting. Public domains under .ru, .su and .рф follow the configured DNS policy unless an explicit direct rule applies.

- The shared subscription client requires HTTPS for remote URLs. HTTP is accepted only for the literal loopback address 127.0.0.1. Cross-origin redirects drop custom headers. Response bodies are limited to 16 MiB after decompression.
- The Android network security configuration disables cleartext by default, with a 127.0.0.1 exception for local services. Native tunnel traffic depends on the selected protocol and profile. A connected indicator alone cannot certify encryption.
- Production signing uses the configured release key. Without it, the release build stays unsigned.

### Android device protections

- The speed sampler pauses while the display is off or while both the UI and notification speeds are hidden. The meter retains session totals across pauses. Screen state, power saving and foreground visibility drive the sampling cadence. VPN traffic itself still uses CPU and radio resources.

- The SecretBox component uses Android Keystore for device-local secrets. The operating system and device determine hardware backing. The client also uses Room and DataStore for local application data.
- DNS routing depends on the active profile and rules. Where supported, enable Android’s always-on VPN and block connections without VPN in system settings if you need enforcement outside the lifetime of the app.
- Optional screenshot restrictions and biometric unlock help limit casual access. Deleting application data does not delete exported files or guarantee physical erasure from flash storage.
- Android release builds use R8 minification and resource shrinking.

## Reporting a Vulnerability

If you discover a security vulnerability or potential privacy leak in Nebula, please report it privately:

1. **Email:** `security@nebula-vpn.app` (or submit a private security advisory on GitHub).
2. **PGP Key:** Available upon request or via keyserver for encrypted communication.
3. **Response Window:** We acknowledge reports within 48 hours and strive to deliver invariant-level security patches within 7 days.
4. **Public Disclosure:** Please allow reasonable time for a patch release before public disclosure.
