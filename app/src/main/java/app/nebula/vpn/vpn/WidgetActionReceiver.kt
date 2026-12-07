package app.nebula.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Internal non-exported receiver invoked exclusively by [NebulaVpnWidgetProvider]'s
 * immutable PendingIntent so third-party apps cannot spoof VPN disconnect broadcasts.
 */
@AndroidEntryPoint
class WidgetActionReceiver : BroadcastReceiver() {

    @Inject lateinit var vpnRepository: VpnRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var profileRepository: ProfileRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NebulaVpnWidgetProvider.ACTION_TOGGLE_VPN) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val state = vpnRepository.connectionState.value
                if (state is ConnectionState.Connected || state is ConnectionState.Connecting) {
                    vpnRepository.stopVpn()
                } else if (VpnService.prepare(context) != null) {
                    val launch = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    context.startActivity(launch)
                } else {
                    val targetId = settingsRepository.selectedProfileId.first()
                        ?: profileRepository.allProfiles.first().firstOrNull { !it.isStub }?.id
                    if (!targetId.isNullOrBlank()) {
                        vpnRepository.startVpn(targetId)
                    } else {
                        val launch = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        context.startActivity(launch)
                    }
                }
                NebulaVpnWidgetProvider.requestUpdate(context)
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
