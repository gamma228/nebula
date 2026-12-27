package app.nebula.vpn.ui.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.nebula.vpn.BuildConfig
import app.nebula.vpn.core.update.AppUpdateManager
import app.nebula.vpn.core.update.ReleaseUpdateInfo
import app.nebula.vpn.core.update.UpdateCheckResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class AndroidUpdateUiState(
    val isChecking: Boolean = false,
    val availableUpdate: ReleaseUpdateInfo? = null,
    val bannerDismissed: Boolean = false,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApk: File? = null,
    val needsInstallPermission: Boolean = false,
    val isUpToDateChecked: Boolean = false,
    val errorMessage: String? = null
) {
    val downloadProgress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Process-scoped Android update controller shared between MainActivity (top banner + dialog)
 * and SettingsScreen ("Check for updates").
 */
object AndroidAppUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AndroidUpdateUiState())
    val state: StateFlow<AndroidUpdateUiState> = _state.asStateFlow()

    private const val AUTO_CHECK_INTERVAL_MS = 15L * 60L * 1000L
    private const val ERROR_RETRY_BACKOFF_MS = 60L * 1000L

    @Volatile
    private var lastSuccessfulCheckAtMs = 0L
    @Volatile
    private var lastFailedCheckAtMs = 0L
    @Volatile
    private var pendingUserInitiated = false
    private var downloadJob: Job? = null

    fun checkOnStartupIfNeeded() {
        checkOnForegroundIfStale()
    }

    /**
     * Re-checks GitHub releases when app comes to foreground if the previous check is stale
     * (> 15 min) or failed earlier (e.g. network/VPN was still reconnecting on cold start).
     */
    fun checkOnForegroundIfStale() {
        val now = System.currentTimeMillis()
        val current = _state.value
        if (current.isChecking || current.isDownloading) return
        if (current.availableUpdate != null) return
        if (lastSuccessfulCheckAtMs > 0L && (now - lastSuccessfulCheckAtMs) < AUTO_CHECK_INTERVAL_MS) return
        if (lastFailedCheckAtMs > 0L && (now - lastFailedCheckAtMs) < ERROR_RETRY_BACKOFF_MS) return
        checkForUpdates(userInitiated = false)
    }

    fun checkForUpdates(userInitiated: Boolean) {
        val current = _state.value
        if (current.isDownloading) return
        if (current.isChecking) {
            if (userInitiated) pendingUserInitiated = true
            return
        }

        // If an update was already discovered at launch and user taps "Check updates" in Settings,
        // open the update confirmation dialog immediately.
        if (userInitiated && current.availableUpdate != null) {
            _state.value = current.copy(showDialog = true, errorMessage = null, isUpToDateChecked = false)
            return
        }

        pendingUserInitiated = userInitiated
        _state.value = current.copy(
            isChecking = true,
            errorMessage = if (userInitiated) null else current.errorMessage,
            isUpToDateChecked = false
        )

        scope.launch {
            val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
            var result = AppUpdateManager.checkForAndroidUpdate(
                currentVersion = BuildConfig.VERSION_NAME,
                supportedAbis = abis
            )
            // Single silent retry on transient cold-start/VPN-transition network errors
            if (result is UpdateCheckResult.Error && !pendingUserInitiated) {
                delay(4000L)
                result = AppUpdateManager.checkForAndroidUpdate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    supportedAbis = abis
                )
            }
            val interactive = pendingUserInitiated
            pendingUserInitiated = false
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    lastSuccessfulCheckAtMs = System.currentTimeMillis()
                    lastFailedCheckAtMs = 0L
                    _state.value = _state.value.copy(
                        isChecking = false,
                        availableUpdate = result.info,
                        bannerDismissed = false,
                        showDialog = interactive,
                        isUpToDateChecked = false,
                        errorMessage = null
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    lastSuccessfulCheckAtMs = System.currentTimeMillis()
                    lastFailedCheckAtMs = 0L
                    _state.value = _state.value.copy(
                        isChecking = false,
                        availableUpdate = null,
                        isUpToDateChecked = interactive,
                        errorMessage = null
                    )
                }
                is UpdateCheckResult.Error -> {
                    lastFailedCheckAtMs = System.currentTimeMillis()
                    _state.value = _state.value.copy(
                        isChecking = false,
                        errorMessage = if (interactive) result.message else null
                    )
                }
            }
        }
    }

    fun consumeUpToDateNotice() {
        if (_state.value.isUpToDateChecked) {
            _state.value = _state.value.copy(isUpToDateChecked = false)
        }
    }

    fun consumeErrorMessage() {
        if (_state.value.errorMessage != null && !_state.value.showDialog) {
            _state.value = _state.value.copy(errorMessage = null)
        }
    }

    fun openDialog() {
        if (_state.value.availableUpdate != null) {
            _state.value = _state.value.copy(showDialog = true, errorMessage = null)
        }
    }

    fun dismissDialog() {
        if (!_state.value.isDownloading) {
            _state.value = _state.value.copy(showDialog = false, needsInstallPermission = false)
        }
    }

    fun dismissBanner() {
        _state.value = _state.value.copy(bannerDismissed = true)
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = _state.value.copy(
            isDownloading = false,
            downloadedBytes = 0L,
            totalBytes = 0L
        )
    }

    fun startDownloadAndInstall(context: Context) {
        val info = _state.value.availableUpdate ?: return
        if (_state.value.isDownloading) return

        val appContext = context.applicationContext
        val updatesDir = File(appContext.cacheDir, "updates")
        val targetApk = File(updatesDir, info.selectedAsset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_"))

        // If already downloaded & verified on disk, install directly
        val cached = _state.value.downloadedApk
        if (cached != null && cached.exists() && cached.absolutePath == targetApk.absolutePath) {
            triggerInstall(context, cached)
            return
        }

        _state.value = _state.value.copy(
            isDownloading = true,
            downloadedBytes = 0L,
            totalBytes = info.selectedAsset.size,
            errorMessage = null,
            needsInstallPermission = false
        )

        downloadJob?.cancel()
        downloadJob = scope.launch {
            // Clean stale APKs from previous update attempts
            runCatching {
                updatesDir.listFiles()?.forEach { old ->
                    if (old.name != targetApk.name) old.delete()
                }
            }
            val result = AppUpdateManager.downloadAndVerifyUpdate(
                info = info,
                targetFile = targetApk,
                currentVersion = BuildConfig.VERSION_NAME,
                onProgress = { dl, total ->
                    _state.value = _state.value.copy(downloadedBytes = dl, totalBytes = total)
                }
            )
            result.fold(
                onSuccess = { apkFile ->
                    _state.value = _state.value.copy(
                        isDownloading = false,
                        downloadedApk = apkFile,
                        errorMessage = null
                    )
                    launch(Dispatchers.Main) {
                        triggerInstall(context, apkFile)
                    }
                },
                onFailure = { err ->
                    _state.value = _state.value.copy(
                        isDownloading = false,
                        errorMessage = err.message ?: "Download failed"
                    )
                }
            )
        }
    }

    fun triggerInstall(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            _state.value = _state.value.copy(needsInstallPermission = true)
            runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
            }
            return
        }
        _state.value = _state.value.copy(needsInstallPermission = false)
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        } catch (e: Exception) {
            _state.value = _state.value.copy(errorMessage = e.message ?: "Could not launch installer")
        }
    }
}
