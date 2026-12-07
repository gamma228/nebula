package app.nebula.vpn.data.repository

import app.nebula.vpn.core.clash.ClashApiClient
import app.nebula.vpn.core.clash.ConnectionsSnapshot
import app.nebula.vpn.core.clash.ProxyNodeStatus
import app.nebula.vpn.core.proxy.ActiveTunnelRegistry
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Exposes live sing-box Clash API connections and selector status to Android UI layers,
 * authenticated with the per-session random Bearer secret from [ActiveTunnelRegistry].
 */
@Singleton
class ConnectionsRepository @Inject constructor(
    private val activeTunnelRegistry: ActiveTunnelRegistry
) {
    suspend fun fetchConnections(): ConnectionsSnapshot? {
        if (!activeTunnelRegistry.isVpnActive) return null
        val port = activeTunnelRegistry.clashApiPort ?: return null
        return ClashApiClient.fetchConnections(port = port, secret = activeTunnelRegistry.clashApiSecret)
    }

    suspend fun closeConnection(id: String): Boolean {
        if (!activeTunnelRegistry.isVpnActive) return false
        val port = activeTunnelRegistry.clashApiPort ?: return false
        return ClashApiClient.closeConnection(id = id, port = port, secret = activeTunnelRegistry.clashApiSecret)
    }

    suspend fun closeAllConnections(): Boolean {
        if (!activeTunnelRegistry.isVpnActive) return false
        val port = activeTunnelRegistry.clashApiPort ?: return false
        return ClashApiClient.closeAllConnections(port = port, secret = activeTunnelRegistry.clashApiSecret)
    }

    suspend fun fetchProxies(): Map<String, ProxyNodeStatus> {
        if (!activeTunnelRegistry.isVpnActive) return emptyMap()
        val port = activeTunnelRegistry.clashApiPort ?: return emptyMap()
        return ClashApiClient.fetchProxies(port = port, secret = activeTunnelRegistry.clashApiSecret)
    }

    suspend fun selectProxy(groupTag: String, proxyTag: String): Boolean {
        if (!activeTunnelRegistry.isVpnActive) return false
        val port = activeTunnelRegistry.clashApiPort ?: return false
        return ClashApiClient.selectProxy(
            groupTag = groupTag,
            proxyTag = proxyTag,
            port = port,
            secret = activeTunnelRegistry.clashApiSecret
        )
    }
}
