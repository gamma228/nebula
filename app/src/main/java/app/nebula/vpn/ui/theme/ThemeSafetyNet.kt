package app.nebula.vpn.ui.theme

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.data.repository.ThemeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ThemeSafetyNet {
    private const val TAG = "ThemeSafetyNet"
    private const val PREFS_NAME = "nebula_theme_safety_net"
    private const val KEY_STARTUP_CRASHES = "startup_crash_count"
    private const val MAX_STARTUP_CRASHES = 2

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Called at the start of Application / MainActivity creation.
     * Checks if repeated crashes occurred with custom theme, and resets to default if so.
     */
    fun onAppStartup(
        context: Context,
        themeRepository: ThemeRepository,
        scope: CoroutineScope
    ) {
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            val prefs = getPrefs(appContext)
            val crashCount = prefs.getInt(KEY_STARTUP_CRASHES, 0) + 1
            prefs.edit().putInt(KEY_STARTUP_CRASHES, crashCount).apply()

            Log.d(TAG, "Startup sequence check: crashCount=$crashCount")

            if (crashCount >= MAX_STARTUP_CRASHES) {
                Log.w(TAG, "Theme crash-loop detected ($crashCount crashes). Resetting theme to default Aurora Glass!")
                themeRepository.setActiveTheme(ThemeRepository.DEFAULT_THEME)
                val customFont = java.io.File(appContext.filesDir, "fonts/custom_font.ttf")
                if (customFont.exists()) customFont.delete()
            }

            // After 5 seconds of healthy running, reset crash counter to 0
            delay(5000L)
            prefs.edit().putInt(KEY_STARTUP_CRASHES, 0).apply()
            Log.d(TAG, "App ran stably for 5 seconds. Crash counter cleared.")
        }
    }

    /**
     * Determines whether an upcoming theme modification represents an extreme/risky change
     * that should trigger the 10-second confirmation dialog.
     */
    fun isRiskyChange(previous: ThemeConfig, next: ThemeConfig): Boolean {
        // UI scale extreme
        if (next.uiScale >= 1.25f || next.uiScale <= 0.88f) {
            if (kotlin.math.abs(previous.uiScale - next.uiScale) > 0.05f) return true
        }

        // Font scale extreme
        if (next.fontScale >= 1.35f || next.fontScale <= 0.88f) {
            if (kotlin.math.abs(previous.fontScale - next.fontScale) > 0.05f) return true
        }

        // Newly imported custom font
        if (next.fontChoice == FontChoice.CUSTOM && previous.fontChoice != FontChoice.CUSTOM) {
            return true
        }

        return false
    }

    /**
     * Emergency reset triggered by user outside broken UI (e.g. long-pressing version in Settings).
     */
    fun emergencyReset(
        context: Context,
        themeRepository: ThemeRepository,
        scope: CoroutineScope
    ) {
        scope.launch(Dispatchers.IO) {
            themeRepository.setActiveTheme(ThemeRepository.DEFAULT_THEME)
            getPrefs(context).edit().clear().apply()
            val customFont = java.io.File(context.filesDir, "fonts/custom_font.ttf")
            if (customFont.exists()) customFont.delete()
            val wallpaperFile = java.io.File(context.filesDir, "custom_wallpaper.jpg")
            if (wallpaperFile.exists()) wallpaperFile.delete()
        }
    }
}
