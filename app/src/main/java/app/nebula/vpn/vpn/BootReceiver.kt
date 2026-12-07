package app.nebula.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.VpnRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var vpnRepository: VpnRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val autostart = settingsRepository.bootAutostartEnabled.first()
                if (autostart) {
                    val profileId = settingsRepository.selectedProfileId.first()
                        ?: profileRepository.allProfiles.first().firstOrNull { !it.isStub }?.id
                    if (!profileId.isNullOrBlank()) {
                        vpnRepository.startVpn(profileId)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("BootReceiver", "Autostart failed: ${e.message}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
