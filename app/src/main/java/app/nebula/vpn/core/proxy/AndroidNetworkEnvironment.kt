package app.nebula.vpn.core.proxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android implementation of [NetworkEnvironment] that resolves and dials proxy endpoints
 * over an underlying non-VPN physical [Network] whenever the VPN TUN is active, and exposes
 * the local mixed inbound port for end-to-end "through the node" probes.
 */
@Singleton
class AndroidNetworkEnvironment @Inject constructor(
    @ApplicationContext private val context: Context,
    private val activeTunnelRegistry: ActiveTunnelRegistry
) : NetworkEnvironment {

    private val connectivityManager: ConnectivityManager?
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override fun isVpnActive(): Boolean {
        if (activeTunnelRegistry.isVpnActive) return true
        return hasVpnTransportActive()
    }

    override fun activeProxyHttpPort(): Int? = activeTunnelRegistry.mixedProxyPort

    override fun activeConnectedProfileId(): String? = activeTunnelRegistry.activeProfileId

    override suspend fun resolveOutsideVpn(host: String, preferIpv4: Boolean): List<InetAddress> {
        val numeric = AddressValidator.parseNumericIpOrNull(host)
        if (numeric != null) {
            if (!AddressValidator.isValidResolvedIp(numeric)) {
                throw LatencyProbeException(
                    LatencyFailureReason.INVALID_ADDRESS,
                    "Rejected non-routable server IP ${AddressValidator.maskHost(host)}"
                )
            }
            return listOf(numeric)
        }

        val vpnActive = isVpnActive()
        val physicalNet = selectPhysicalNonVpnNetwork()
        val resolved = try {
            when {
                physicalNet != null -> physicalNet.getAllByName(host).toList()
                vpnActive -> throw LatencyProbeException(
                    LatencyFailureReason.UNREACHABLE,
                    "No underlying non-VPN network available for direct resolution"
                )
                else -> InetAddress.getAllByName(host).toList()
            }
        } catch (e: LatencyProbeException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw LatencyProbeException(
                LatencyFailureReason.DNS_ERROR,
                "DNS lookup failed for ${AddressValidator.maskHost(host)}: ${e.message}",
                e
            )
        }

        val valid = resolved.filter { AddressValidator.isValidResolvedIp(it) }
        if (valid.isEmpty()) {
            throw LatencyProbeException(
                LatencyFailureReason.INVALID_ADDRESS,
                "Resolved addresses for ${AddressValidator.maskHost(host)} were filtered as local or FakeIP"
            )
        }

        return if (preferIpv4) {
            valid.sortedBy { if (it is Inet4Address) 0 else 1 }
        } else {
            valid.sortedBy { if (it is Inet6Address) 0 else 1 }
        }
    }

    override suspend fun createDirectSocket(preferPhysicalNonVpn: Boolean): Socket {
        val vpnActive = isVpnActive()
        val physicalNet = if (preferPhysicalNonVpn) selectPhysicalNonVpnNetwork() else null

        if (physicalNet != null) {
            val socket = Socket()
            try {
                physicalNet.bindSocket(socket)
                return socket
            } catch (e: IOException) {
                runCatching { socket.close() }
                if (vpnActive) {
                    throw LatencyProbeException(
                        LatencyFailureReason.UNREACHABLE,
                        "Failed to bind direct probe socket to non-VPN network",
                        e
                    )
                }
            }
        }

        if (vpnActive && preferPhysicalNonVpn) {
            throw LatencyProbeException(
                LatencyFailureReason.UNREACHABLE,
                "VPN is active without any underlying non-VPN physical network"
            )
        }

        return Socket()
    }

    override fun verifySocketNotLooping(socket: Socket, expectedAddress: InetAddress) {
        super.verifySocketNotLooping(socket, expectedAddress)
        // Guard against any local TUN interface address binding even on OEM dual-stack devices
        val remoteAddr = (socket.remoteSocketAddress as? InetSocketAddress)?.address
        if (remoteAddr != null && !AddressValidator.isValidResolvedIp(remoteAddr)) {
            throw LatencyProbeException(
                LatencyFailureReason.INVALID_ADDRESS,
                "Peer address ${AddressValidator.maskHost(remoteAddr.hostAddress.orEmpty())} rejected"
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun selectPhysicalNonVpnNetwork(): Network? {
        val cm = connectivityManager ?: return null
        val active = cm.activeNetwork
        val candidates = cm.allNetworks.mapNotNull { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@mapNotNull null
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            net to scoreNetwork(net, caps, active)
        }
        return candidates.maxByOrNull { it.second }?.first
    }

    private fun scoreNetwork(net: Network, caps: NetworkCapabilities, active: Network?): Int {
        var score = 0
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) score += 100
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)) score += 50
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) score += 30
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) score += 20
        if (net == active) score += 10
        return score
    }

    @Suppress("DEPRECATION")
    private fun hasVpnTransportActive(): Boolean {
        val cm = connectivityManager ?: return false
        val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return true
        return cm.allNetworks.any { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }
}
