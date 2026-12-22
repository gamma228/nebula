package app.nebula.vpn.desktop.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.update.AppUpdateManager
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState

@Composable
fun DesktopUpdateBanner(state: DesktopAppState) {
    val info = state.availableUpdate
    val lang = state.currentLanguage
    val visible = info != null && !state.updateBannerDismissed

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        if (info != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { state.openUpdateDialog() }
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdateAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${DesktopStrings.get("update_banner_title", lang)} v${info.version}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.isDownloadingUpdate) {
                            "${DesktopStrings.get("update_downloading", lang)} ${(state.updateDownloadProgress * 100).toInt()}%"
                        } else {
                            DesktopStrings.get("update_banner_subtitle", lang)
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = { state.openUpdateDialog() }) {
                    Text(
                        text = DesktopStrings.get("update_action_update", lang),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = { state.dismissUpdateBanner() }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = DesktopStrings.get("close_notice", lang),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopUpdateDialog(
    state: DesktopAppState,
    onRequestExit: () -> Unit
) {
    val info = state.availableUpdate ?: return
    if (!state.showUpdateDialog) return
    val lang = state.currentLanguage
    val sizeStr = AppUpdateManager.formatSizeMb(info.selectedAsset.size)
    val assetSummary = if (sizeStr.isNotEmpty()) "${info.selectedAsset.name} · $sizeStr" else info.selectedAsset.name

    AlertDialog(
        onDismissRequest = {
            if (!state.isDownloadingUpdate) state.dismissUpdateDialog()
        },
        title = {
            Text(
                text = "${DesktopStrings.get("update_dialog_title", lang)} v${info.version}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "v${DesktopAppState.APP_VERSION} → v${info.version}",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = assetSummary,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!info.expectedSha256.isNullOrBlank()) {
                    Text(
                        text = DesktopStrings.get("update_sha_verified", lang),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (info.changelog.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = info.changelog.take(2000),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (state.isDownloadingUpdate) {
                    Spacer(Modifier.height(4.dp))
                    if (state.updateTotalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { state.updateDownloadProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${AppUpdateManager.formatSizeMb(state.updateDownloadedBytes)} / ${AppUpdateManager.formatSizeMb(state.updateTotalBytes)} (${(state.updateDownloadProgress * 100).toInt()}%)",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                val err = state.updateErrorMessage
                if (!err.isNullOrBlank()) {
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !state.isDownloadingUpdate,
                onClick = { state.startDownloadAndApplyUpdate(onRequestExit) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    if (state.isDownloadingUpdate) {
                        "${DesktopStrings.get("update_downloading", lang)} ${(state.updateDownloadProgress * 100).toInt()}%"
                    } else {
                        DesktopStrings.get("update_action_update", lang)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (state.isDownloadingUpdate) state.cancelUpdateDownload()
                    else state.dismissUpdateDialog()
                }
            ) {
                Text(
                    if (state.isDownloadingUpdate) {
                        DesktopStrings.get("btn_cancel", lang)
                    } else {
                        DesktopStrings.get("update_action_later", lang)
                    }
                )
            }
        }
    )
}
