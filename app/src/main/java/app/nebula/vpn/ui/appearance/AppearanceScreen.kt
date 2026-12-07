package app.nebula.vpn.ui.appearance

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.nebula.vpn.R
import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.ButtonShape
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.ui.components.NebulaBanner
import app.nebula.vpn.ui.components.NebulaBannerTone
import app.nebula.vpn.ui.components.NebulaColorPicker
import app.nebula.vpn.ui.components.NebulaConfirmationDialog
import app.nebula.vpn.ui.components.NebulaConnectControl
import app.nebula.vpn.ui.components.NebulaConnectionVisualState
import app.nebula.vpn.ui.components.NebulaDangerButton
import app.nebula.vpn.ui.components.NebulaFilterChip
import app.nebula.vpn.ui.components.NebulaOutlinedButton
import app.nebula.vpn.ui.components.NebulaPrimaryButton
import app.nebula.vpn.ui.components.NebulaSecondaryButton
import app.nebula.vpn.ui.components.NebulaSegmentedTabs
import app.nebula.vpn.ui.components.NebulaSlider
import app.nebula.vpn.ui.components.NebulaStatusPill
import app.nebula.vpn.ui.components.NebulaSurfaceCard
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.theme.parseColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    viewModel: AppearanceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val spacing = NebulaTheme.spacing
    val typography = NebulaTheme.typography

    val activeTheme by viewModel.activeTheme.collectAsState()
    val savedThemes by viewModel.savedThemes.collectAsState()
    val extractedWallpaperColors by viewModel.extractedWallpaperColors.collectAsState()
    val pendingImportPreview by viewModel.pendingImportPreview.collectAsState()
    val pendingRiskyTheme by viewModel.pendingRiskyTheme.collectAsState()
    val revertCountdown by viewModel.revertCountdown.collectAsState()

    var hubTabIndex by remember { mutableIntStateOf(0) } // 0 = Basic, 1 = Advanced
    val isAdvanced = hubTabIndex == 1
    var searchQuery by remember { mutableStateOf("") }

    var showResetDialog by remember { mutableStateOf(false) }
    var showEyedropper by remember { mutableStateOf(false) }
    var showSaveThemeDialog by remember { mutableStateOf(false) }
    var renamingTheme by remember { mutableStateOf<ThemeConfig?>(null) }
    var exportWithWallpaper by remember { mutableStateOf(false) }

    val themeAppliedMsg = stringResource(R.string.appearance_theme_imported)
    val themeInvalidMsg = stringResource(R.string.appearance_theme_invalid)

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importCustomFont(
                uri = it,
                onSuccess = { Toast.makeText(context, "Custom font imported", Toast.LENGTH_SHORT).show() },
                onError = { err -> Toast.makeText(context, err, Toast.LENGTH_LONG).show() }
            )
        }
    }

    val themeImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.prepareThemeImport(
                uri = it,
                onError = { err -> Toast.makeText(context, "$themeInvalidMsg: $err", Toast.LENGTH_LONG).show() }
            )
        }
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.setInAppBackgroundImageFromUri(it) }
    }

    fun matchesSearch(vararg keywords: String): Boolean {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) return true
        return keywords.any { it.lowercase().contains(q) }
    }

    // Dialogs
    pendingImportPreview?.let { preview ->
        ImportThemePreviewDialog(
            preview = preview,
            onConfirm = {
                viewModel.confirmPendingImport(
                    onSuccess = { Toast.makeText(context, themeAppliedMsg, Toast.LENGTH_SHORT).show() },
                    onError = { err -> Toast.makeText(context, err, Toast.LENGTH_LONG).show() }
                )
            },
            onDismiss = { viewModel.dismissPendingImport() }
        )
    }

    if (showEyedropper) {
        WallpaperEyedropperDialog(
            loadBitmap = { viewModel.loadEyedropperBitmap() },
            onPickPrimary = { hex -> viewModel.setPrimaryColor(hex) },
            onPickAccent = { hex -> viewModel.setAccentColor(hex) },
            onDismiss = { showEyedropper = false }
        )
    }

    if (showSaveThemeDialog) {
        SaveThemeNameDialog(
            initialName = activeTheme.name.ifBlank { "My Nebula Theme" },
            title = stringResource(R.string.appearance_save_theme),
            onConfirm = { name ->
                viewModel.saveCurrentThemeAs(name)
                showSaveThemeDialog = false
            },
            onDismiss = { showSaveThemeDialog = false }
        )
    }

    renamingTheme?.let { target ->
        SaveThemeNameDialog(
            initialName = target.name,
            title = stringResource(R.string.appearance_rename),
            onConfirm = { newName ->
                viewModel.renameSavedTheme(target, newName)
                renamingTheme = null
            },
            onDismiss = { renamingTheme = null }
        )
    }

    if (showResetDialog) {
        NebulaConfirmationDialog(
            title = stringResource(R.string.appearance_reset_all),
            message = stringResource(R.string.appearance_reset_confirm),
            confirmText = stringResource(R.string.common_ok),
            cancelText = stringResource(R.string.common_cancel),
            isDestructive = true,
            onConfirm = {
                viewModel.resetAllToDefault()
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        // 10s Risky Change Safety Confirmation Banner
        if (pendingRiskyTheme != null) {
            item {
                NebulaBanner(
                    title = stringResource(R.string.appearance_safety_confirm_title),
                    subtitle = stringResource(R.string.appearance_safety_confirm_desc, revertCountdown),
                    tone = NebulaBannerTone.WARNING,
                    actionText = stringResource(R.string.appearance_keep),
                    onActionClick = { viewModel.confirmRiskyTheme() }
                )
                Spacer(modifier = Modifier.height(6.dp))
                NebulaOutlinedButton(
                    text = stringResource(R.string.appearance_revert),
                    onClick = { viewModel.revertRiskyTheme() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Top Search & Basic/Advanced Segmented Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.appearance_search_hint),
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted)
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = colors.textMuted)
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = shapes.card,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedContainerColor = colors.surfaceGlass,
                        unfocusedContainerColor = colors.surfaceGlass,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                NebulaSegmentedTabs(
                    tabs = listOf(
                        stringResource(R.string.appearance_tab_basic),
                        stringResource(R.string.appearance_tab_advanced)
                    ),
                    selectedIndex = hubTabIndex,
                    onTabSelected = { hubTabIndex = it }
                )
            }
        }

        // Live Preview Card (always visible unless user filters specifically for something else)
        if (searchQuery.isBlank()) {
            item {
                NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.appearance_preview).uppercase(),
                                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textMuted
                            )
                            NebulaStatusPill(
                                state = NebulaConnectionVisualState.CONNECTED,
                                label = activeTheme.name
                            )
                        }
                        Spacer(modifier = Modifier.height(spacing.sm))
                        NebulaConnectControl(
                            state = ConnectionState.Connected("Aurora Relay"),
                            onClick = {},
                            modifier = Modifier.padding(vertical = spacing.xs)
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(
                            text = "${activeTheme.direction.name} · ${activeTheme.surfaceStyle.name} · ${stringResource(R.string.appearance_contrast_guarded)}",
                            style = typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Section 1: Built-in Presets Gallery + Saved User Themes
        if (matchesSearch("preset", "theme", "aurora", "mono", "material", "saved", "темы", "пресеты", "теми", "预设", "design")) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    HubSectionHeader(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.appearance_section_presets)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        viewModel.builtinPresets.forEach { preset ->
                            PresetTileCard(
                                preset = preset,
                                isSelected = activeTheme.presetId == preset.presetId,
                                onClick = { viewModel.applyPreset(preset.presetId) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.appearance_saved_themes),
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        NebulaSecondaryButton(
                            text = stringResource(R.string.appearance_save_theme),
                            leadingIcon = Icons.Rounded.BookmarkAdd,
                            onClick = { showSaveThemeDialog = true }
                        )
                    }

                    if (savedThemes.isEmpty()) {
                        NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.appearance_no_saved_themes),
                                style = typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            savedThemes.forEach { saved ->
                                val isSel = activeTheme.presetId == saved.presetId
                                NebulaSurfaceCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    selected = isSel,
                                    onClick = { viewModel.applySavedTheme(saved) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(parseColor(saved.primaryColorHex, colors.primary))
                                                .border(1.dp, colors.borderStrong, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(spacing.sm))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = saved.name,
                                                style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${saved.direction.name} · ${saved.mode.name}",
                                                style = typography.labelSmall,
                                                color = colors.textMuted
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.duplicateSavedTheme(saved) },
                                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.appearance_duplicate), tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { renamingTheme = saved },
                                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.appearance_rename), tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteSavedTheme(saved.presetId) },
                                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.appearance_delete), tint = colors.statusError, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Colors, Display Mode, Material You, Overrides, Contrast Guard
        if (matchesSearch("color", "hex", "dark", "light", "amoled", "material you", "contrast", "цвет", "колір", "颜色", "farbe", "palett")) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    HubSectionHeader(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.appearance_section_colors),
                        sectionId = "COLORS",
                        onResetSection = { viewModel.resetSection(it) }
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            ThemeMode.SYSTEM to stringResource(R.string.theme_mode_system),
                            ThemeMode.DARK to stringResource(R.string.theme_mode_dark),
                            ThemeMode.AMOLED to stringResource(R.string.theme_mode_amoled),
                            ThemeMode.LIGHT to stringResource(R.string.theme_mode_light)
                        ).forEach { (mode, label) ->
                            NebulaFilterChip(
                                text = label,
                                isSelected = activeTheme.mode == mode,
                                onClick = { viewModel.setThemeMode(mode) }
                            )
                        }
                    }

                    if (viewModel.supportsDynamicColor) {
                        NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            HubToggleRow(
                                title = stringResource(R.string.appearance_material_you),
                                subtitle = stringResource(R.string.appearance_material_you_desc),
                                checked = activeTheme.dynamicMaterialYou,
                                onCheckedChange = { viewModel.setDynamicMaterialYou(it) }
                            )
                        }
                    }

                    NebulaColorPicker(
                        primaryColorHex = activeTheme.primaryColorHex,
                        accentColorHex = activeTheme.accentColorHex,
                        recentColors = activeTheme.recentColors,
                        favoriteColors = activeTheme.favoriteColors,
                        extractedWallpaperColors = extractedWallpaperColors,
                        onPrimaryColorChanged = { viewModel.setPrimaryColor(it) },
                        onAccentColorChanged = { viewModel.setAccentColor(it) },
                        onToggleFavorite = { viewModel.toggleFavoriteColor(it) },
                        onOpenEyedropper = if (activeTheme.backgroundType == BackgroundType.USER_IMAGE && !activeTheme.backgroundImageUri.isNullOrBlank()) {
                            { showEyedropper = true }
                        } else null
                    )

                    if (isAdvanced) {
                        var bgOverride by remember(activeTheme.backgroundOverrideHex) { mutableStateOf(activeTheme.backgroundOverrideHex) }
                        var surfOverride by remember(activeTheme.surfaceOverrideHex) { mutableStateOf(activeTheme.surfaceOverrideHex) }
                        var txtOverride by remember(activeTheme.textPrimaryOverrideHex) { mutableStateOf(activeTheme.textPrimaryOverrideHex) }

                        NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                Text(
                                    text = stringResource(R.string.appearance_role_overrides),
                                    style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = bgOverride,
                                        onValueChange = { if (it.length <= 7) bgOverride = it.uppercase() },
                                        label = { Text(stringResource(R.string.appearance_override_bg), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = surfOverride,
                                        onValueChange = { if (it.length <= 7) surfOverride = it.uppercase() },
                                        label = { Text(stringResource(R.string.appearance_override_surface), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = txtOverride,
                                    onValueChange = { if (it.length <= 7) txtOverride = it.uppercase() },
                                    label = { Text(stringResource(R.string.appearance_override_text), maxLines = 1) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NebulaPrimaryButton(
                                        text = stringResource(R.string.appearance_apply_hex),
                                        onClick = { viewModel.setColorRoleOverrides(bgOverride, surfOverride, txtOverride) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    NebulaOutlinedButton(
                                        text = stringResource(R.string.appearance_clear_overrides),
                                        onClick = {
                                            bgOverride = ""
                                            surfOverride = ""
                                            txtOverride = ""
                                            viewModel.clearColorRoleOverrides()
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Wallpapers, Fit Mode, Opacity, Dim, Blur, Parallax, Palette Extraction
        if (matchesSearch("wallpaper", "image", "blur", "dim", "parallax", "обои", "шпалери", "壁纸", "hintergrund")) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    HubSectionHeader(
                        icon = Icons.Rounded.Image,
                        title = stringResource(R.string.appearance_section_wallpaper),
                        sectionId = "WALLPAPER",
                        onResetSection = { viewModel.resetSection(it) }
                    )
                    NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                NebulaPrimaryButton(
                                    text = stringResource(R.string.appearance_choose_wallpaper),
                                    onClick = { wallpaperPickerLauncher.launch(arrayOf("image/*")) },
                                    modifier = Modifier.weight(1f)
                                )
                                if (activeTheme.backgroundType == BackgroundType.USER_IMAGE) {
                                    NebulaOutlinedButton(
                                        text = stringResource(R.string.appearance_clear_wallpaper),
                                        onClick = { viewModel.clearInAppBackground() },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (activeTheme.backgroundType == BackgroundType.USER_IMAGE) {
                                NebulaSlider(
                                    label = stringResource(R.string.appearance_wallpaper_dim, (activeTheme.backgroundDimAlpha * 100).roundToInt()),
                                    valueText = "${(activeTheme.backgroundDimAlpha * 100).roundToInt()}%",
                                    value = activeTheme.backgroundDimAlpha,
                                    valueRange = 0.15f..0.95f,
                                    onValueChange = { viewModel.setBackgroundDim(it) }
                                )

                                if (extractedWallpaperColors.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        NebulaSecondaryButton(
                                            text = stringResource(R.string.appearance_wallpaper_extract_btn),
                                            onClick = { viewModel.applyExtractedPaletteFromWallpaper() },
                                            modifier = Modifier.weight(1f)
                                        )
                                        NebulaOutlinedButton(
                                            text = stringResource(R.string.appearance_eyedropper),
                                            onClick = { showEyedropper = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                if (isAdvanced) {
                                    Text(text = stringResource(R.string.appearance_wallpaper_fit), style = typography.bodySmall, color = colors.textMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("CROP", "FIT", "FILL", "CENTER").forEach { fit ->
                                            NebulaFilterChip(
                                                text = fit.lowercase().replaceFirstChar { it.uppercase() },
                                                isSelected = activeTheme.backgroundFitMode.equals(fit, true),
                                                onClick = { viewModel.setWallpaperFitMode(fit) }
                                            )
                                        }
                                    }
                                    NebulaSlider(
                                        label = stringResource(R.string.appearance_wallpaper_opacity, (activeTheme.backgroundOpacity * 100).roundToInt()),
                                        valueText = "${(activeTheme.backgroundOpacity * 100).roundToInt()}%",
                                        value = activeTheme.backgroundOpacity,
                                        valueRange = 0.15f..1.0f,
                                        onValueChange = { viewModel.setBackgroundOpacity(it) }
                                    )
                                    if (viewModel.supportsBlur) {
                                        NebulaSlider(
                                            label = stringResource(R.string.appearance_wallpaper_blur, activeTheme.backgroundBlurRadius),
                                            valueText = "${activeTheme.backgroundBlurRadius}dp",
                                            value = activeTheme.backgroundBlurRadius.toFloat(),
                                            valueRange = 0f..25f,
                                            onValueChange = { viewModel.setBackgroundBlur(it.roundToInt()) }
                                        )
                                    }
                                    HubToggleRow(
                                        title = stringResource(R.string.appearance_wallpaper_parallax),
                                        checked = activeTheme.backgroundParallax && !activeTheme.liteUiMode,
                                        enabled = !activeTheme.liteUiMode,
                                        onCheckedChange = { viewModel.setBackgroundParallax(it) }
                                    )
                                    HubToggleRow(
                                        title = stringResource(R.string.appearance_wallpaper_animated),
                                        checked = activeTheme.backgroundAnimated && !activeTheme.liteUiMode,
                                        enabled = !activeTheme.liteUiMode,
                                        onCheckedChange = { viewModel.setBackgroundAnimated(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 4 & 5: Surfaces & Shapes (+ per-component radii in Advanced)
        if (matchesSearch("surface", "shape", "glass", "tonal", "pill", "corner", "border", "elevat", "панел", "углы", "формы", "材质", "圆角", "form", "radius")) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    HubSectionHeader(
                        icon = Icons.Rounded.Layers,
                        title = stringResource(R.string.appearance_section_shapes),
                        sectionId = if (isAdvanced) "SURFACES" else "SHAPES",
                        onResetSection = { viewModel.resetSection(it) }
                    )
                    NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Text(text = stringResource(R.string.appearance_surface_style), style = typography.titleSmall, color = colors.textPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SurfaceStyle.entries.forEach { st ->
                                    val lbl = when (st) {
                                        SurfaceStyle.GLASS -> "Glass"
                                        SurfaceStyle.TONAL -> "Tonal"
                                        SurfaceStyle.SOLID -> "Solid"
                                        SurfaceStyle.OUTLINED -> "Outlined"
                                        SurfaceStyle.NEON_MINIMAL -> "Neon"
                                    }
                                    NebulaFilterChip(
                                        text = lbl,
                                        isSelected = activeTheme.surfaceStyle == st,
                                        onClick = { viewModel.setSurfaceStyle(st) }
                                    )
                                }
                            }

                            Text(text = stringResource(R.string.appearance_corner_style), style = typography.titleSmall, color = colors.textPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    ButtonShape.PILL to stringResource(R.string.appearance_shape_pill),
                                    ButtonShape.ROUNDED to stringResource(R.string.appearance_shape_rounded),
                                    ButtonShape.SQUIRCLE to stringResource(R.string.appearance_shape_squircle),
                                    ButtonShape.SHARP to stringResource(R.string.appearance_shape_sharp)
                                ).forEach { (sh, lbl) ->
                                    NebulaFilterChip(
                                        text = lbl,
                                        isSelected = activeTheme.buttonShape == sh,
                                        onClick = { viewModel.setButtonShape(sh) }
                                    )
                                }
                            }

                            NebulaSlider(
                                label = stringResource(R.string.appearance_corner_radius, activeTheme.cornerRadiusDp),
                                valueText = "${activeTheme.cornerRadiusDp}dp",
                                value = activeTheme.cornerRadiusDp.toFloat(),
                                valueRange = 0f..32f,
                                onValueChange = { viewModel.setCornerRadius(it.roundToInt()) }
                            )

                            if (isAdvanced) {
                                val cardR = activeTheme.cardCornerRadiusDp ?: activeTheme.cornerRadiusDp
                                val btnR = activeTheme.buttonCornerRadiusDp ?: activeTheme.cornerRadiusDp
                                val chipR = activeTheme.chipCornerRadiusDp ?: (activeTheme.cornerRadiusDp / 2 + 2)

                                NebulaSlider(
                                    label = stringResource(R.string.appearance_corner_card, cardR),
                                    valueText = "${cardR}dp",
                                    value = cardR.toFloat(),
                                    valueRange = 0f..32f,
                                    onValueChange = { viewModel.setCardCornerOverride(it.roundToInt()) }
                                )
                                NebulaSlider(
                                    label = stringResource(R.string.appearance_corner_button, btnR),
                                    valueText = "${btnR}dp",
                                    value = btnR.toFloat(),
                                    valueRange = 0f..32f,
                                    onValueChange = { viewModel.setButtonCornerOverride(it.roundToInt()) }
                                )
                                NebulaSlider(
                                    label = stringResource(R.string.appearance_corner_chip, chipR),
                                    valueText = "${chipR}dp",
                                    value = chipR.toFloat(),
                                    valueRange = 0f..32f,
                                    onValueChange = { viewModel.setChipCornerOverride(it.roundToInt()) }
                                )
                                NebulaSlider(
                                    label = stringResource(R.string.appearance_glass_alpha, (activeTheme.glassContainerAlpha * 100).roundToInt()),
                                    valueText = "${(activeTheme.glassContainerAlpha * 100).roundToInt()}%",
                                    value = activeTheme.glassContainerAlpha,
                                    valueRange = 0.60f..1.0f,
                                    onValueChange = { viewModel.setGlassAlpha(it) }
                                )
                                NebulaSlider(
                                    label = stringResource(R.string.appearance_border_width, activeTheme.cardBorderWidthDp),
                                    valueText = "${String.format("%.1f", activeTheme.cardBorderWidthDp)}dp",
                                    value = activeTheme.cardBorderWidthDp,
                                    valueRange = 0f..3f,
                                    onValueChange = { viewModel.setCardBorderWidth(it) }
                                )
                                NebulaSlider(
                                    label = stringResource(R.string.appearance_card_elevation, activeTheme.cardElevationDp),
                                    valueText = "${activeTheme.cardElevationDp}dp",
                                    value = activeTheme.cardElevationDp.toFloat(),
                                    valueRange = 0f..16f,
                                    onValueChange = { viewModel.setCardElevation(it.roundToInt()) }
                                )
                                HubToggleRow(
                                    title = stringResource(R.string.appearance_neon_borders),
                                    checked = activeTheme.neonBordersEnabled,
                                    onCheckedChange = { viewModel.toggleNeonBorders() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 6: Connect Control (shown in Basic with style selector, full controls in Advanced)
        if (matchesSearch("connect", "orb", "hero", "glow", "ring", "haptic", "подключ", "кнопк", "连接", "verbind")) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    HubSectionHeader(
                        icon = Icons.Rounded.RadioButtonChecked,
                        title = stringResource(R.string.appearance_section_controls),
                        sectionId = "CONNECT",
                        onResetSection = { viewModel.resetSection(it) }
                    )
                    ConnectControlAdvancedCard(
                        activeTheme = activeTheme,
                        viewModel = viewModel,
                        isAdvanced = isAdvanced || searchQuery.isNotBlank()
                    )
                }
            }
        }

        // Advanced Sections 7..12 (Home Layout, Navigation, Server List, Typography, Motion, Icons & Launcher)
        if (isAdvanced || searchQuery.isNotBlank()) {
            val showLayout = matchesSearch("home", "layout", "module", "dashboard", "minimal", "макет", "блок", "首页", "startseite")
            val showNav = matchesSearch("nav", "tab", "bottom", "pill", "indicator", "навигац", "вклад", "导航", "navigation")
            val showServerList = matchesSearch("server", "ping", "protocol", "flag", "density", "сервер", "пинг", "服务器", "server")
            if (showLayout || showNav || showServerList) {
                item {
                    HomeAndNavigationAdvancedSection(
                        activeTheme = activeTheme,
                        viewModel = viewModel,
                        showLayout = showLayout,
                        showNav = showNav,
                        showServerList = showServerList
                    )
                }
            }

            val showTypo = matchesSearch("font", "typo", "inter", "mono", "scale", "weight", "letter", "line", "шрифт", "масштаб", "字体", "schrift")
            val showMotion = matchesSearch("motion", "anim", "lite", "haptic", "анимац", "вибрац", "动画", "bewegung")
            val showIcons = matchesSearch("icon", "launcher", "alias", "stealth", "notes", "иконк", "значок", "图标", "symbol")
            if (showTypo || showMotion || showIcons) {
                item {
                    TypographyMotionIconsSection(
                        activeTheme = activeTheme,
                        viewModel = viewModel,
                        onPickCustomFont = { fontPickerLauncher.launch(arrayOf("*/*")) },
                        showTypography = showTypo,
                        showMotion = showMotion,
                        showIcons = showIcons
                    )
                }
            }
        }

        // Section 13: Theme Packs (Export, Import Preview, Reset All)
        if (matchesSearch("export", "import", "pack", "nebulatheme", "reset", "экспорт", "импорт", "сброс", "导出", "导入", "zurück")) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    HubSectionHeader(
                        icon = Icons.Rounded.RoundedCorner,
                        title = stringResource(R.string.appearance_section_pack)
                    )
                    NebulaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            if (activeTheme.backgroundType == BackgroundType.USER_IMAGE) {
                                HubToggleRow(
                                    title = stringResource(R.string.appearance_export_with_wp),
                                    checked = exportWithWallpaper,
                                    onCheckedChange = { exportWithWallpaper = it }
                                )
                            }
                            NebulaPrimaryButton(
                                text = stringResource(R.string.appearance_export_theme),
                                leadingIcon = Icons.Rounded.Share,
                                onClick = {
                                    scope.launch {
                                        val res = viewModel.exportTheme(includeWallpaper = exportWithWallpaper)
                                        res.onSuccess { file ->
                                            val uri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file
                                            )
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/json"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Share .nebulatheme"))
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Export error", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            NebulaSecondaryButton(
                                text = stringResource(R.string.appearance_import_theme),
                                leadingIcon = Icons.Rounded.FileUpload,
                                onClick = { themeImportLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            NebulaDangerButton(
                                text = stringResource(R.string.appearance_reset_all),
                                onClick = { showResetDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(spacing.xxl)) }
    }
}

@Composable
private fun PresetTileCard(
    preset: ThemeConfig,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = NebulaTheme.colors
    val shapes = NebulaTheme.shapes
    val typography = NebulaTheme.typography

    val pPrimary = parseColor(preset.primaryColorHex, colors.primary)
    val pAccent = parseColor(preset.accentColorHex, colors.accent)
    val pBg = parseColor(preset.backgroundColorHex, colors.background)
    val pSurf = parseColor(preset.surfaceColorHex, colors.surface)

    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(shapes.card)
            .background(if (isSelected) colors.primaryContainer else colors.surface)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.primary else colors.borderSubtle,
                shape = shapes.card
            )
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                listOf(pBg, pSurf, pPrimary, pAccent).forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    )
                }
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Text(
            text = preset.name,
            style = typography.labelMedium.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold),
            color = if (isSelected) colors.onPrimaryContainer else colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
