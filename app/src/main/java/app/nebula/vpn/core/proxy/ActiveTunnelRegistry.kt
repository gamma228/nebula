package app.nebula.vpn.core.proxy

import app.nebula.vpn.core.builder.AutoSelectMode
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight lock-free registry of the active VPN tunnel state for non-cyclic lookup by
 * [AndroidNetworkEnvironment], [ConnectionsRepository], and UI/diagnostic components.
 */
@Singleton
class ActiveTunnelRegistry @Inject constructor() {

    @Volatile
    var isVpnActive: Boolean = false
        private set

    @Volatile
    var activeProfileId: String? = null
        private set

    @Volatile
    var mixedProxyPort: Int? = null
        private set

    @Volatile
    var clashApiPort: Int? = null
        private set

    @Volatile
    var clashApiSecret: String? = null
        private set

    @Volatile
    var activeAutoSelectMode: AutoSelectMode = AutoSelectMode.SINGLE
        private set

    fun setActive(
        profileId: String?,
        mixedPort: Int?,
        clashPort: Int? = null,
        clashSecret: String? = null,
        autoSelectMode: AutoSelectMode = AutoSelectMode.SINGLE
    ) {
        activeProfileId = profileId
        mixedProxyPort = mixedPort
        clashApiPort = clashPort
        clashApiSecret = clashSecret
        activeAutoSelectMode = autoSelectMode
        isVpnActive = true
    }

    fun clear() {
        isVpnActive = false
        activeProfileId = null
        mixedProxyPort = null
        clashApiPort = null
        clashApiSecret = null
        activeAutoSelectMode = AutoSelectMode.SINGLE
    }
}
