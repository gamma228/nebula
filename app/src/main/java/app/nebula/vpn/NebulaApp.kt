package app.nebula.vpn

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.vpn.SubscriptionSyncWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class NebulaApp : Application() {

    @Inject lateinit var settingsRepository: SettingsRepository
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        const val VPN_NOTIFICATION_CHANNEL_ID = "nebula_vpn_status"

        init {
            // Cap Go runtime concurrency to 1 core and eagerly release memory to eliminate multi-core spinning
            try {
                android.system.Os.setenv("GOMAXPROCS", "1", true)
                android.system.Os.setenv("GODEBUG", "madvdontneed=1", true)
            } catch (_: Exception) {}
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            android.system.Os.setenv("GOMAXPROCS", "1", true)
            android.system.Os.setenv("GODEBUG", "madvdontneed=1", true)
        } catch (_: Exception) {}
        createNotificationChannels()
        appScope.launch {
            try {
                val hours = settingsRepository.subscriptionAutoUpdateHours.first()
                SubscriptionSyncWorker.schedule(this@NebulaApp, hours)
            } catch (_: Exception) {}
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = getString(R.string.notif_channel_vpn_name)
            val descriptionText = getString(R.string.notif_channel_vpn_desc)
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(VPN_NOTIFICATION_CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }
    }
}
