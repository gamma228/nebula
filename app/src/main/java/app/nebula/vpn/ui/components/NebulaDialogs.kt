package app.nebula.vpn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nebula.vpn.ui.theme.NebulaIconRole
import app.nebula.vpn.ui.theme.NebulaTheme

enum class NebulaBannerTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@Composable
fun NebulaBottomSheetHeader(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = false
) {
    val colors = NebulaTheme.colors
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val icons = NebulaTheme.icons

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.md, vertical = spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showDragHandle) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.borderStrong)
            )
            Spacer(modifier = Modifier.height(spacing.sm))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            NebulaIconButton(
                icon = icons.resolve(NebulaIconRole.CLOSE),
                contentDescription = "Close",
                onClick = onClose,
                tint = colors.textSecondary,
                containerColor = colors.surfaceElevated
            )
        }
    }
}

@Composable
fun NebulaContentDialog(
    title: String,
    confirmText: String?,
    cancelText: String,
    onConfirm: (() -> Unit)?,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    isDestructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        },
        confirmButton = {
            if (confirmText != null && onConfirm != null) {
                Button(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    shape = shapes.button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDestructive) colors.statusError else colors.primary,
                        contentColor = if (isDestructive) colors.onStatusError else colors.onPrimary
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = confirmText,
                        style = typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = cancelText,
                    style = typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        },
        containerColor = colors.surface,
        shape = shapes.dialog
    )
}

@Composable
fun NebulaConfirmationDialog(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = false
) {
    NebulaContentDialog(
        title = title,
        confirmText = confirmText,
        cancelText = cancelText,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        isDestructive = isDestructive
    ) {
        Text(
            text = message,
            style = NebulaTheme.typography.bodyMedium,
            color = NebulaTheme.colors.textSecondary
        )
    }
}

@Composable
fun NebulaModalSheet(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = shapes.bottomSheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.lg, vertical = spacing.xs)
        ) {
            NebulaBottomSheetHeader(
                title = title,
                subtitle = subtitle,
                onClose = onDismiss
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            content()
            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }
}

@Composable
fun NebulaBanner(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tone: NebulaBannerTone = NebulaBannerTone.INFO,
    icon: ImageVector? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography
    val icons = NebulaTheme.icons

    val (tint, bg) = when (tone) {
        NebulaBannerTone.INFO -> colors.primary to colors.primaryContainer
        NebulaBannerTone.SUCCESS -> colors.statusOk to colors.statusOkContainer
        NebulaBannerTone.WARNING -> colors.statusWarning to colors.statusWarningContainer
        NebulaBannerTone.ERROR -> colors.statusError to colors.statusErrorContainer
    }
    val effectiveIcon = icon ?: when (tone) {
        NebulaBannerTone.INFO -> icons.resolve(NebulaIconRole.SHIELD)
        NebulaBannerTone.SUCCESS -> icons.resolve(NebulaIconRole.CHECK)
        NebulaBannerTone.WARNING, NebulaBannerTone.ERROR -> icons.resolve(NebulaIconRole.WARNING)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.card)
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.45f), shapes.card)
            .padding(horizontal = spacing.md, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = effectiveIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(spacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionText != null && onActionClick != null) {
            Spacer(modifier = Modifier.width(spacing.xs))
            TextButton(
                onClick = onActionClick,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = actionText,
                    style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = tint
                )
            }
        }
    }
}

@Composable
fun NebulaSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    Snackbar(
        modifier = modifier
            .padding(12.dp)
            .border(1.dp, colors.borderStrong, shapes.card),
        shape = shapes.card,
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary,
        action = snackbarData.visuals.actionLabel?.let { actionLabel ->
            {
                TextButton(
                    onClick = { snackbarData.performAction() },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.primary
                    )
                }
            }
        }
    ) {
        Text(
            text = snackbarData.visuals.message,
            style = typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}
