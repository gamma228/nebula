package app.nebula.vpn.ui.appearance

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nebula.vpn.R
import app.nebula.vpn.ui.components.NebulaOutlinedButton
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.ThemeImportPreview
import app.nebula.vpn.ui.theme.WallpaperColorExtractor
import app.nebula.vpn.ui.theme.parseColor

@Composable
fun WallpaperEyedropperDialog(
    loadBitmap: suspend () -> Bitmap?,
    onPickPrimary: (String) -> Unit,
    onPickAccent: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var normX by remember { mutableFloatStateOf(0.5f) }
    var normY by remember { mutableFloatStateOf(0.5f) }
    var pickedHex by remember { mutableStateOf("#24E5A9") }

    LaunchedEffect(Unit) {
        isLoading = true
        val loaded = loadBitmap()
        bitmap = loaded
        if (loaded != null) {
            pickedHex = WallpaperColorExtractor.pickColorHexAtNormalized(loaded, normX, normY)
        }
        isLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            bitmap?.recycle()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        shape = shapes.dialog,
        title = {
            Text(
                text = stringResource(R.string.appearance_eyedropper),
                style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                } else {
                    val bmp = bitmap
                    if (bmp != null) {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.6f, 1.5f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .clip(shapes.md)
                                .border(1.dp, colors.borderStrong, shapes.md)
                                .pointerInput(bmp) {
                                    detectTapGestures { offset ->
                                        val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                                        val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                                        normX = nx
                                        normY = ny
                                        pickedHex = WallpaperColorExtractor.pickColorHexAtNormalized(bmp, nx, ny)
                                    }
                                }
                                .pointerInput(bmp) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                                        val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                                        normX = nx
                                        normY = ny
                                        pickedHex = WallpaperColorExtractor.pickColorHexAtNormalized(bmp, nx, ny)
                                    }
                                }
                        ) {
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = normX * size.width
                                val cy = normY * size.height
                                drawCircle(Color.Black, radius = 13.dp.toPx(), center = Offset(cx, cy), style = Stroke(3.dp.toPx()))
                                drawCircle(Color.White, radius = 11.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(parseColor(pickedHex, colors.primary))
                                    .border(1.5.dp, colors.borderStrong, CircleShape)
                            )
                            Text(
                                text = pickedHex,
                                style = typography.telemetryMono,
                                color = colors.textPrimary
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.appearance_clear_wallpaper),
                            style = typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                if (bitmap != null) {
                    NebulaSecondaryButton(
                        text = stringResource(R.string.appearance_color_target_accent),
                        onClick = {
                            onPickAccent(pickedHex)
                            onDismiss()
                        }
                    )
                    NebulaPrimaryButton(
                        text = stringResource(R.string.appearance_color_target_primary),
                        onClick = {
                            onPickPrimary(pickedHex)
                            onDismiss()
                        }
                    )
                } else {
                    NebulaOutlinedButton(
                        text = stringResource(R.string.common_cancel),
                        onClick = onDismiss
                    )
                }
            }
        },
        dismissButton = if (bitmap != null) {
            {
                NebulaOutlinedButton(
                    text = stringResource(R.string.common_cancel),
                    onClick = onDismiss
                )
            }
        } else null
    )
}

@Composable
fun ImportThemePreviewDialog(
    preview: ThemeImportPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        shape = shapes.dialog,
        title = {
            Text(
                text = stringResource(R.string.appearance_import_preview_title),
                style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = preview.config.name,
                    style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(
                        R.string.appearance_import_preview_author,
                        preview.author,
                        preview.formatVersion
                    ),
                    style = typography.bodySmall,
                    color = colors.textMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        preview.config.backgroundColorHex,
                        preview.config.surfaceColorHex,
                        preview.config.primaryColorHex,
                        preview.config.accentColorHex
                    ).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(shapes.sm)
                                .background(parseColor(hex, colors.primary))
                                .border(1.dp, colors.borderStrong, shapes.sm)
                        )
                    }
                }

                Text(
                    text = "${preview.config.direction.name} · ${preview.config.mode.name} · ${preview.config.surfaceStyle.name}",
                    style = typography.labelMedium,
                    color = colors.textSecondary
                )

                if (preview.hasEmbeddedWallpaper) {
                    Text(
                        text = "• ${stringResource(R.string.appearance_import_preview_wp)}",
                        style = typography.bodySmall,
                        color = colors.primary
                    )
                }
                if (preview.wasClamped) {
                    Text(
                        text = "• ${stringResource(R.string.appearance_import_preview_clamped)}",
                        style = typography.bodySmall,
                        color = colors.statusWarning
                    )
                }
            }
        },
        confirmButton = {
            NebulaPrimaryButton(
                text = stringResource(R.string.appearance_apply_theme),
                onClick = onConfirm
            )
        },
        dismissButton = {
            NebulaOutlinedButton(
                text = stringResource(R.string.common_cancel),
                onClick = onDismiss
            )
        }
    )
}

@Composable
fun SaveThemeNameDialog(
    initialName: String,
    title: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography
    var text by remember(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        shape = shapes.dialog,
        title = {
            Text(
                text = title,
                style = typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 40) text = it },
                label = { Text(stringResource(R.string.appearance_theme_name_label)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.borderStrong,
                    focusedLabelColor = colors.primary,
                    unfocusedLabelColor = colors.textMuted,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            NebulaPrimaryButton(
                text = stringResource(R.string.common_save),
                enabled = text.isNotBlank(),
                onClick = { onConfirm(text.trim()) }
            )
        },
        dismissButton = {
            NebulaOutlinedButton(
                text = stringResource(R.string.common_cancel),
                onClick = onDismiss
            )
        }
    )
}
