package app.nebula.vpn.ui.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebula.vpn.BuildConfig
import app.nebula.vpn.R
import app.nebula.vpn.core.update.AppUpdateManager
import app.nebula.vpn.ui.components.NebulaContentDialog
import app.nebula.vpn.ui.theme.NebulaTheme

@Composable
fun UpdateAvailableBanner(
    state: AndroidUpdateUiState,
    onOpenDialog: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = state.availableUpdate
    val visible = info != null && !state.bannerDismissed
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        if (info != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.card)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.primary.copy(alpha = 0.55f), shapes.card)
                        .clickable(onClick = onOpenDialog)
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.update_banner_title, info.version),
                            style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.isDownloading) {
                                stringResource(R.string.update_downloading_pct, (state.downloadProgress * 100).toInt())
                            } else {
                                stringResource(R.string.update_banner_subtitle)
                            },
                            style = typography.labelSmall,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_cancel),
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    state: AndroidUpdateUiState,
    onDismiss: () -> Unit,
    onStartUpdate: () -> Unit,
    onCancelDownload: () -> Unit
) {
    val info = state.availableUpdate ?: return
    if (!state.showDialog) return

    val context = LocalContext.current
    val colors = NebulaTheme.colors
    val typography = NebulaTheme.typography
    val spacing = NebulaTheme.spacing

    // Resolve all strings in the outer localized context before opening Dialog window
    val titleText = stringResource(R.string.update_dialog_title, info.version)
    val confirmText = when {
        state.isDownloading -> stringResource(R.string.update_downloading_pct, (state.downloadProgress * 100).toInt())
        state.downloadedApk != null -> stringResource(R.string.update_install_now)
        else -> stringResource(R.string.update_action_update)
    }
    val cancelText = if (state.isDownloading) {
        stringResource(R.string.common_cancel)
    } else {
        stringResource(R.string.update_action_later)
    }
    val versionLine = stringResource(R.string.update_version_transition, BuildConfig.VERSION_NAME, info.version)
    val sizeStr = AppUpdateManager.formatSizeMb(info.selectedAsset.size)
    val assetLine = if (sizeStr.isNotEmpty()) "${info.selectedAsset.name} · $sizeStr" else info.selectedAsset.name
    val permHint = stringResource(R.string.update_install_permission_hint)
    val shaVerifiedHint = if (!info.expectedSha256.isNullOrBlank()) {
        stringResource(R.string.update_sha_verified)
    } else null

    NebulaContentDialog(
        title = titleText,
        confirmText = confirmText,
        cancelText = cancelText,
        confirmEnabled = !state.isDownloading,
        onConfirm = {
            val cached = state.downloadedApk
            if (cached != null && cached.exists()) {
                AndroidAppUpdater.triggerInstall(context, cached)
            } else {
                onStartUpdate()
            }
        },
        onDismiss = {
            if (state.isDownloading) onCancelDownload() else onDismiss()
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Text(
                text = versionLine,
                style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.primary
            )
            Text(
                text = assetLine,
                style = typography.labelSmall,
                color = colors.textSecondary
            )
            if (shaVerifiedHint != null) {
                Text(
                    text = shaVerifiedHint,
                    style = typography.labelSmall,
                    color = colors.statusOk
                )
            }

            if (info.changelog.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = info.changelog.take(1600),
                        style = typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }

            if (state.isDownloading) {
                Spacer(modifier = Modifier.height(6.dp))
                if (state.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { state.downloadProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                        trackColor = colors.surfaceElevated
                    )
                    Text(
                        text = "${AppUpdateManager.formatSizeMb(state.downloadedBytes)} / ${AppUpdateManager.formatSizeMb(state.totalBytes)} (${(state.downloadProgress * 100).toInt()}%)",
                        style = typography.labelSmall,
                        color = colors.textSecondary
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                        trackColor = colors.surfaceElevated
                    )
                }
            }

            if (state.needsInstallPermission) {
                Text(
                    text = permHint,
                    style = typography.bodySmall,
                    color = colors.statusWarning
                )
            }

            val err = state.errorMessage
            if (!err.isNullOrBlank()) {
                Text(
                    text = err,
                    style = typography.bodySmall,
                    color = colors.statusError
                )
            }
        }
    }
}
