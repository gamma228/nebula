package app.nebula.vpn.vpn

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.nebula.vpn.R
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
 * Home Screen AppWidget providing 1-tap VPN toggle and live connection status/server display.
 * Toggle actions dispatch to the non-exported [WidgetActionReceiver] so external apps cannot
 * forge VPN disconnect broadcasts.
 */
@AndroidEntryPoint
class NebulaVpnWidgetProvider : AppWidgetProvider() {

    @Inject lateinit var vpnRepository: VpnRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var profileRepository: ProfileRepository

    companion object {
        const val ACTION_TOGGLE_VPN = "app.nebula.vpn.widget.ACTION_TOGGLE_VPN"

        fun requestUpdate(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, NebulaVpnWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(context, NebulaVpnWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            } catch (_: Exception) {}
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val state = vpnRepository.connectionState.value
                val selectedId = settingsRepository.selectedProfileId.first()
                val selectedName = selectedId?.let { profileRepository.getProfileById(it)?.name }
                    ?: profileRepository.allProfiles.first().firstOrNull { !it.isStub }?.name

                for (widgetId in appWidgetIds) {
                    val views = buildRemoteViews(context, state, selectedName)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun buildRemoteViews(
        context: Context,
        state: ConnectionState,
        selectedServerName: String?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_nebula_vpn)
        val isConnected = state is ConnectionState.Connected
        val isConnecting = state is ConnectionState.Connecting

        val statusLabel = when (state) {
            is ConnectionState.Connected -> context.getString(R.string.state_connected)
            is ConnectionState.Connecting -> context.getString(R.string.state_connecting)
            is ConnectionState.Disconnecting -> context.getString(R.string.state_disconnecting)
            is ConnectionState.Error, is ConnectionState.Failed -> context.getString(R.string.state_error)
            else -> context.getString(R.string.state_disconnected)
        }
        val serverLabel = when (state) {
            is ConnectionState.Connected -> state.profileName
            else -> selectedServerName ?: context.getString(R.string.app_name)
        }

        views.setTextViewText(R.id.widget_status_text, statusLabel)
        views.setTextViewText(R.id.widget_server_text, serverLabel)
        views.setTextViewText(
            R.id.widget_toggle_btn,
            if (isConnected || isConnecting) context.getString(R.string.action_disconnect)
            else context.getString(R.string.action_connect)
        )
        views.setInt(
            R.id.widget_toggle_btn,
            "setBackgroundResource",
            if (isConnected) R.drawable.widget_btn_connected else R.drawable.widget_btn_idle
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            10,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)

        val toggleIntent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = ACTION_TOGGLE_VPN
        }
        val togglePending = PendingIntent.getBroadcast(
            context,
            11,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePending)
        return views
    }
}
