package app.nebula.vpn.vpn

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import app.nebula.vpn.R
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@RequiresApi(Build.VERSION_CODES.N)
@AndroidEntryPoint
class VpnTileService : TileService() {

    @Inject lateinit var vpnRepository: VpnRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var profileRepository: ProfileRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listeningJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listeningJob?.cancel()
        listeningJob = scope.launch {
            vpnRepository.connectionState.collect { state ->
                val tile = qsTile ?: return@collect
                when (state) {
                    is ConnectionState.Connected -> {
                        tile.state = Tile.STATE_ACTIVE
                        tile.label = getString(R.string.app_name)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            tile.subtitle = state.profileName
                        } else {
                            tile.label = state.profileName
                        }
                    }
                    is ConnectionState.Connecting -> {
                        tile.state = Tile.STATE_UNAVAILABLE
                        tile.label = getString(R.string.app_name)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            tile.subtitle = getString(R.string.state_connecting)
                        } else {
                            tile.label = getString(R.string.state_connecting)
                        }
                    }
                    else -> {
                        tile.state = Tile.STATE_INACTIVE
                        tile.label = getString(R.string.app_name)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            tile.subtitle = getString(R.string.state_disconnected)
                        }
                    }
                }
                tile.updateTile()
            }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        listeningJob?.cancel()
        listeningJob = null
    }

    override fun onClick() {
        super.onClick()
        val currentState = vpnRepository.connectionState.value
        if (currentState is ConnectionState.Connected || currentState is ConnectionState.Connecting) {
            vpnRepository.stopVpn()
            return
        }

        // If VPN permission hasn't been granted yet, open MainActivity so the system consent dialog can appear
        if (VpnService.prepare(this) != null) {
            openMainActivity()
            return
        }

        scope.launch(Dispatchers.IO) {
            val targetId = settingsRepository.selectedProfileId.first()
                ?: profileRepository.allProfiles.first().firstOrNull { !it.isStub }?.id
            if (!targetId.isNullOrBlank()) {
                vpnRepository.startVpn(targetId)
            } else {
                openMainActivity()
            }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
