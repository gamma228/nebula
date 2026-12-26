package app.nebula.vpn.ui.appearance

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.ButtonShape
import app.nebula.vpn.core.model.CardDensity
import app.nebula.vpn.core.model.ConnectControlStyle
import app.nebula.vpn.core.model.FontChoice
import app.nebula.vpn.core.model.HomeLayoutPreset
import app.nebula.vpn.core.model.IconStyle
import app.nebula.vpn.core.model.ListDetailsConfig
import app.nebula.vpn.core.model.MonospaceFontChoice
import app.nebula.vpn.core.model.NavigationStyle
import app.nebula.vpn.core.model.SurfaceStyle
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.ui.theme.DeviceCapabilityDetector
import app.nebula.vpn.ui.theme.FontLoader
import app.nebula.vpn.ui.theme.ThemeImportPreview
import app.nebula.vpn.ui.theme.ThemePackageEngine
import app.nebula.vpn.ui.theme.ThemeSafetyNet
import app.nebula.vpn.ui.theme.WallpaperColorExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class AppearanceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val themeRepository: ThemeRepository
) : ViewModel() {

    val activeTheme: StateFlow<ThemeConfig> = themeRepository.activeTheme.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ThemeRepository.DEFAULT_THEME
    )

    val builtinPresets: List<ThemeConfig> = ThemeRepository.BUILT_IN_PRESETS

    val savedThemes: StateFlow<List<ThemeConfig>> = themeRepository.customThemes.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val supportsDynamicColor: Boolean = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val supportsBlur: Boolean = DeviceCapabilityDetector.supportsRenderEffect()
    val isLowRamDevice: Boolean = DeviceCapabilityDetector.isLowRamDevice(context)

    // Wallpaper extracted colors cached off-main-thread
    private val _extractedWallpaperColors = MutableStateFlow<List<String>>(emptyList())
    val extractedWallpaperColors: StateFlow<List<String>> = _extractedWallpaperColors.asStateFlow()

    // Preview-Before-Apply state for .nebulatheme imports
    private val _pendingImportPreview = MutableStateFlow<ThemeImportPreview?>(null)
    val pendingImportPreview: StateFlow<ThemeImportPreview?> = _pendingImportPreview.asStateFlow()

    // Safety net: 10-second confirmation for extreme changes
    private val _pendingRiskyTheme = MutableStateFlow<ThemeConfig?>(null)
    val pendingRiskyTheme: StateFlow<ThemeConfig?> = _pendingRiskyTheme.asStateFlow()

    private val _revertCountdown = MutableStateFlow(10)
    val revertCountdown: StateFlow<Int> = _revertCountdown.asStateFlow()

    private var countdownJob: Job? = null

    init {
        viewModelScope.launch {
            var lastPath: String? = null
            activeTheme.collectLatest { cfg ->
                val path = cfg.backgroundImageUri
                if (cfg.backgroundType == BackgroundType.USER_IMAGE && !path.isNullOrBlank()) {
                    if (path != lastPath || _extractedWallpaperColors.value.isEmpty()) {
                        lastPath = path
                        _extractedWallpaperColors.value = WallpaperColorExtractor.extractPaletteFromFile(path)
                    }
                } else if (lastPath != null || _extractedWallpaperColors.value.isNotEmpty()) {
                    lastPath = null
                    _extractedWallpaperColors.value = emptyList()
                }
            }
        }
    }

    private fun applyImmediate(transform: (ThemeConfig) -> ThemeConfig) {
        val next = transform(activeTheme.value).clamped()
        viewModelScope.launch {
            themeRepository.setActiveTheme(next)
        }
    }

    private fun applyThemeSafely(newConfig: ThemeConfig) {
        val current = activeTheme.value
        val clamped = newConfig.clamped()

        if (ThemeSafetyNet.isRiskyChange(current, clamped)) {
            _pendingRiskyTheme.value = current
            _revertCountdown.value = 10
            countdownJob?.cancel()
            countdownJob = viewModelScope.launch {
                themeRepository.setActiveTheme(clamped)
                for (sec in 10 downTo 1) {
                    _revertCountdown.value = sec
                    delay(1000L)
                }
                revertRiskyTheme()
            }
        } else {
            viewModelScope.launch {
                themeRepository.setActiveTheme(clamped)
            }
        }
    }

    fun confirmRiskyTheme() {
        countdownJob?.cancel()
        countdownJob = null
        _pendingRiskyTheme.value = null
    }

    fun revertRiskyTheme() {
        countdownJob?.cancel()
        countdownJob = null
        val previous = _pendingRiskyTheme.value
        _pendingRiskyTheme.value = null
        if (previous != null) {
            viewModelScope.launch {
                themeRepository.setActiveTheme(previous)
            }
        }
    }

    fun applyPreset(presetId: String) {
        val current = activeTheme.value
        val preset = ThemeRepository.getPresetById(presetId)
        val mergedMode = if (presetId in listOf("oled_crimson", "cyber_violet", "matrix_terminal", "midnight_gold")) {
            preset.mode
        } else {
            current.mode
        }
        applyThemeSafely(
            preset.copy(
                mode = mergedMode,
                launcherIconAlias = current.launcherIconAlias,
                recentColors = current.recentColors,
                favoriteColors = current.favoriteColors
            )
        )
    }

    // Saved Themes CRUD (Save, Duplicate, Rename, Delete, Apply)
    fun saveCurrentThemeAs(name: String) {
        val cleanName = name.trim().take(40).ifBlank { "Custom Theme" }
        viewModelScope.launch {
            val newId = "saved_${UUID.randomUUID().toString().take(8)}"
            val saved = activeTheme.value.copy(presetId = newId, name = cleanName).clamped()
            themeRepository.saveCustomTheme(cleanName, saved)
            themeRepository.setActiveTheme(saved)
        }
    }

    fun saveDesign(draft: ThemeConfig, imported: Boolean, existing: String?, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            val prefix = if (imported) "import_" else "saved_"
            val result = runCatching {
                val path = draft.backgroundImageUri
                val permanent = withContext(Dispatchers.IO) {
                    if (path != null && java.io.File(path).parentFile == context.cacheDir &&
                        java.io.File(path).name.startsWith("design_")) {
                        val target = java.io.File(context.filesDir, java.io.File(path).name)
                        java.io.File(path).copyTo(target, overwrite = true).absolutePath
                    } else path
                }
                val next = draft.copy(presetId = existing ?: (prefix + UUID.randomUUID()), name = draft.name.trim().take(40),
                    backgroundImageUri = permanent).clamped()
                themeRepository.saveCustomTheme(next.name, next)
                applyThemeSafely(next)
            }
            done(result.isSuccess)
        }
    }

    fun applySavedTheme(theme: ThemeConfig) {
        applyThemeSafely(theme)
    }

    fun applyCatalogTheme(preset: ThemeConfig) {
        val current = activeTheme.value
        val next = preset.copy(
            backgroundType = if (preset.backgroundImageUri.isNullOrBlank()) BackgroundType.SOLID else preset.backgroundType,
            backgroundAnimated = true,
            motionMode = "FULL",
            reduceMotion = false,
            liteUiMode = false,
            launcherIconAlias = current.launcherIconAlias,
            homeModuleVisibility = current.homeModuleVisibility,
            homeModuleOrder = current.homeModuleOrder,
            recentColors = current.recentColors,
            favoriteColors = current.favoriteColors
        ).clamped()
        applyThemeSafely(next)
    }

    fun saveAndApplyCloudTheme(cloudTheme: ThemeConfig) {
        viewModelScope.launch {
            val current = activeTheme.value
            val merged = cloudTheme.copy(
                backgroundType = BackgroundType.SOLID,
                backgroundImageUri = null,
                backgroundAnimated = true,
                motionMode = "FULL",
                reduceMotion = false,
                liteUiMode = false,
                launcherIconAlias = current.launcherIconAlias,
                homeModuleVisibility = current.homeModuleVisibility,
                homeModuleOrder = current.homeModuleOrder,
                recentColors = current.recentColors,
                favoriteColors = current.favoriteColors
            ).clamped()
            themeRepository.saveCustomTheme(merged.name, merged)
            applyThemeSafely(merged)
        }
    }

    fun duplicateSavedTheme(theme: ThemeConfig) {
        viewModelScope.launch {
            val copyId = "saved_${UUID.randomUUID().toString().take(8)}"
            val copyName = "${theme.name} Copy".take(42)
            themeRepository.saveCustomTheme(copyName, theme.copy(presetId = copyId, name = copyName))
        }
    }

    fun renameSavedTheme(theme: ThemeConfig, newName: String) {
        val clean = newName.trim().take(40)
        if (clean.isBlank()) return
        viewModelScope.launch {
            val renamed = theme.copy(name = clean)
            themeRepository.saveCustomTheme(clean, renamed)
            if (activeTheme.value.presetId == theme.presetId) {
                themeRepository.setActiveTheme(activeTheme.value.copy(name = clean))
            }
        }
    }

    fun deleteSavedTheme(presetId: String) {
        viewModelScope.launch {
            themeRepository.deleteCustomTheme(presetId)
        }
    }

    // Colors & Modes
    fun setThemeMode(mode: ThemeMode) = applyImmediate { it.copy(mode = mode) }

    fun setPrimaryColor(hex: String) = applyImmediate {
        it.copy(
            presetId = "custom",
            primaryColorHex = hex,
            recentColors = (listOf(hex.uppercase()) + it.recentColors).distinct().take(12)
        )
    }

    fun setAccentColor(hex: String) = applyImmediate {
        it.copy(
            presetId = "custom",
            accentColorHex = hex,
            secondaryColorHex = "",
            recentColors = (listOf(hex.uppercase()) + it.recentColors).distinct().take(12)
        )
    }

    fun toggleFavoriteColor(hex: String) = applyImmediate { cfg ->
        val norm = hex.uppercase()
        val nextFavs = if (cfg.favoriteColors.any { it.equals(norm, ignoreCase = true) }) {
            cfg.favoriteColors.filterNot { it.equals(norm, ignoreCase = true) }
        } else {
            (listOf(norm) + cfg.favoriteColors).distinct().take(16)
        }
        cfg.copy(favoriteColors = nextFavs)
    }

    fun setDynamicMaterialYou(enabled: Boolean) = applyImmediate {
        it.copy(dynamicMaterialYou = enabled)
    }

    fun setColorRoleOverrides(bgHex: String, surfaceHex: String, textPrimaryHex: String) = applyImmediate {
        it.copy(
            presetId = "custom",
            backgroundOverrideHex = bgHex.trim(),
            surfaceOverrideHex = surfaceHex.trim(),
            textPrimaryOverrideHex = textPrimaryHex.trim()
        )
    }

    fun clearColorRoleOverrides() = applyImmediate {
        it.copy(
            backgroundOverrideHex = "",
            surfaceOverrideHex = "",
            textPrimaryOverrideHex = ""
        )
    }

    // Connect Control
    fun setConnectControlStyle(style: ConnectControlStyle) = applyImmediate { it.copy(connectControlStyle = style) }
    fun setConnectControlScale(scale: Float) = applyImmediate { it.copy(connectControlScale = scale) }
    fun setConnectControlGlow(glowIntensity: Float) = applyImmediate { it.copy(connectControlGlowIntensity = glowIntensity) }
    fun setConnectShowLabel(show: Boolean) = applyImmediate { it.copy(connectShowLabel = show) }
    fun setConnectRingStyle(ring: String) = applyImmediate { it.copy(connectRingStyle = ring) }
    fun setConnectGlowStyle(glow: String) = applyImmediate { it.copy(connectGlowStyle = glow) }
    fun setConnectAnimationStyle(anim: String) = applyImmediate { it.copy(connectAnimationStyle = anim) }
    fun setConnectAnimationSpeed(speed: Float) = applyImmediate { it.copy(connectAnimationSpeed = speed) }

    // Surfaces & Shapes
    fun setSurfaceStyle(style: SurfaceStyle) = applyImmediate { it.copy(surfaceStyle = style) }
    fun setButtonShape(shape: ButtonShape) = applyImmediate { it.copy(buttonShape = shape) }
    fun setCornerRadius(radiusDp: Int) = applyImmediate {
        it.copy(
            cornerRadiusDp = radiusDp,
            cardCornerRadiusDp = null,
            buttonCornerRadiusDp = null,
            chipCornerRadiusDp = null
        )
    }
    fun setCardCornerOverride(radiusDp: Int?) = applyImmediate { it.copy(cardCornerRadiusDp = radiusDp) }
    fun setButtonCornerOverride(radiusDp: Int?) = applyImmediate { it.copy(buttonCornerRadiusDp = radiusDp) }
    fun setChipCornerOverride(radiusDp: Int?) = applyImmediate { it.copy(chipCornerRadiusDp = radiusDp) }
    fun setCardBorderWidth(widthDp: Float) = applyImmediate { it.copy(cardBorderWidthDp = widthDp) }
    fun setCardElevation(elevationDp: Int) = applyImmediate { it.copy(cardElevationDp = elevationDp) }
    fun setGlassAlpha(alpha: Float) = applyImmediate { it.copy(glassContainerAlpha = alpha) }
    fun toggleNeonBorders() = applyImmediate { it.copy(neonBordersEnabled = !it.neonBordersEnabled) }

    // Density & Layout
    fun setDensity(density: CardDensity) = applyImmediate { it.copy(density = density) }
    fun setHomeLayoutPreset(preset: HomeLayoutPreset) = applyImmediate {
        val presetVisibility = when (preset) {
            HomeLayoutPreset.MINIMAL -> mapOf(
                "TELEMETRY_HEADER" to false,
                "CONNECT_CONTROL" to true,
                "QUICK_ACTIONS" to false,
                "BANDWIDTH_CHART" to false,
                "SERVER_CARD" to true,
                "SUBSCRIPTION_CARD" to false,
                "IP_INFO" to false
            )
            HomeLayoutPreset.CLASSIC -> mapOf(
                "TELEMETRY_HEADER" to true,
                "CONNECT_CONTROL" to true,
                "QUICK_ACTIONS" to false,
                "BANDWIDTH_CHART" to true,
                "SERVER_CARD" to true,
                "SUBSCRIPTION_CARD" to true,
                "IP_INFO" to false
            )
            HomeLayoutPreset.DASHBOARD -> mapOf(
                "TELEMETRY_HEADER" to true,
                "CONNECT_CONTROL" to true,
                "QUICK_ACTIONS" to true,
                "BANDWIDTH_CHART" to true,
                "SERVER_CARD" to true,
                "SUBSCRIPTION_CARD" to true,
                "IP_INFO" to true
            )
        }
        it.copy(homeLayoutPreset = preset, homeModuleVisibility = presetVisibility)
    }

    fun moveHomeModule(moduleKey: String, delta: Int) = applyImmediate { cfg ->
        val order = cfg.homeModuleOrder.toMutableList()
        val idx = order.indexOf(moduleKey)
        val target = idx + delta
        if (idx >= 0 && target in order.indices) {
            order.removeAt(idx)
            order.add(target, moduleKey)
        }
        cfg.copy(homeModuleOrder = order)
    }

    fun toggleHomeModuleVisibility(moduleKey: String) = applyImmediate { cfg ->
        if (moduleKey == "CONNECT_CONTROL") return@applyImmediate cfg
        val next = cfg.homeModuleVisibility.toMutableMap()
        val cur = cfg.isHomeModuleVisible(moduleKey)
        next[moduleKey] = !cur
        cfg.copy(homeModuleVisibility = next)
    }

    fun setHomeModuleSize(moduleKey: String, size: String) = applyImmediate { cfg ->
        val next = cfg.homeModuleSizes.toMutableMap()
        next[moduleKey] = size
        cfg.copy(homeModuleSizes = next)
    }

    // Bottom Navigation & Tabs
    fun setNavigationStyle(style: NavigationStyle) = applyImmediate { it.copy(navigationStyle = style) }
    fun setNavLabelsEnabled(enabled: Boolean) = applyImmediate { it.copy(navLabelsEnabled = enabled) }
    fun setNavIndicatorStyle(style: String) = applyImmediate { it.copy(navIndicatorStyle = style) }

    fun moveNavTab(tabKey: String, delta: Int) = applyImmediate { cfg ->
        val order = cfg.navigationTabOrder.toMutableList()
        val idx = order.indexOf(tabKey)
        val target = idx + delta
        if (idx >= 0 && target in order.indices) {
            order.removeAt(idx)
            order.add(target, tabKey)
        }
        cfg.copy(navigationTabOrder = order)
    }

    fun toggleNavTabVisibility(tabKey: String) = applyImmediate { cfg ->
        if (tabKey == "HOME" || tabKey == "SETTINGS") return@applyImmediate cfg
        val next = cfg.navigationTabVisibility.toMutableMap()
        next[tabKey] = !cfg.isNavTabVisible(tabKey)
        cfg.copy(navigationTabVisibility = next)
    }

    // Server List Customization
    fun updateServerListDetails(transform: (ListDetailsConfig) -> ListDetailsConfig) = applyImmediate { cfg ->
        cfg.copy(serverListDetails = transform(cfg.serverListDetails))
    }

    // Typography & Sizes
    fun setUiScale(scale: Float) = applyThemeSafely(activeTheme.value.copy(uiScale = scale))
    fun setFontScale(scale: Float) = applyThemeSafely(activeTheme.value.copy(fontScale = scale))
    fun setFontWeightOffset(offset: Int) = applyImmediate { it.copy(fontWeightOffset = offset) }
    fun setLetterSpacing(multiplier: Float) = applyImmediate { it.copy(letterSpacingMultiplier = multiplier) }
    fun setLineSpacing(multiplier: Float) = applyImmediate { it.copy(lineSpacingMultiplier = multiplier) }
    fun setFontChoice(choice: FontChoice) = applyImmediate { it.copy(fontChoice = choice) }
    fun setMonospaceChoice(choice: MonospaceFontChoice) = applyImmediate { it.copy(monospaceChoice = choice) }

    fun importCustomFont(uri: Uri, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val result = FontLoader.importFontFromUri(context, uri)
            result.onSuccess { file ->
                val current = activeTheme.value
                val updated = current.copy(
                    fontChoice = FontChoice.CUSTOM,
                    customFontUri = file.absolutePath,
                    customFontName = file.name
                )
                applyThemeSafely(updated)
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "Failed to import font")
            }
        }
    }

    // Icons & Motion
    fun setIconStyle(style: IconStyle) = applyImmediate { it.copy(iconStyle = style) }
    fun setIconScale(scale: Float) = applyImmediate { it.copy(iconScale = scale) }
    fun setLiteUiMode(enabled: Boolean) = applyImmediate { it.copy(liteUiMode = enabled) }

    fun setScreenItem(key: String, enabled: Boolean) = applyImmediate {
        it.copy(homeModuleVisibility = it.homeModuleVisibility + (key to enabled))
    }

    fun setHapticFeedback(enabled: Boolean) = applyImmediate { it.copy(hapticFeedbackEnabled = enabled) }
    fun setMotionMode(mode: String) = applyImmediate {
        it.copy(motionMode = mode, reduceMotion = mode != "FULL")
    }
    fun setMotionSpeed(multiplier: Float) = applyImmediate { it.copy(motionDurationMultiplier = multiplier) }

    // Per-Section Reset & Global Reset
    fun resetSection(sectionId: String) = applyImmediate { cfg ->
        val def = ThemeRepository.DEFAULT_THEME
        when (sectionId) {
            "COLORS" -> cfg.copy(
                mode = def.mode,
                primaryColorHex = def.primaryColorHex,
                accentColorHex = def.accentColorHex,
                secondaryColorHex = def.secondaryColorHex,
                dynamicMaterialYou = false,
                backgroundOverrideHex = "",
                surfaceOverrideHex = "",
                textPrimaryOverrideHex = ""
            )
            "WALLPAPER" -> cfg.copy(
                backgroundType = def.backgroundType,
                backgroundImageUri = null,
                backgroundFitMode = def.backgroundFitMode,
                backgroundBlurRadius = 0,
                backgroundDimAlpha = def.backgroundDimAlpha,
                backgroundOpacity = 1.0f,
                backgroundParallax = false,
                backgroundAnimated = false
            )
            "SURFACES" -> cfg.copy(
                surfaceStyle = def.surfaceStyle,
                glassContainerAlpha = def.glassContainerAlpha,
                cardBorderWidthDp = def.cardBorderWidthDp,
                cardElevationDp = 0,
                neonBordersEnabled = false
            )
            "SHAPES" -> cfg.copy(
                buttonShape = def.buttonShape,
                cornerRadiusDp = def.cornerRadiusDp,
                cardCornerRadiusDp = null,
                buttonCornerRadiusDp = null,
                chipCornerRadiusDp = null
            )
            "CONNECT" -> cfg.copy(
                connectControlStyle = def.connectControlStyle,
                connectControlScale = 1.0f,
                connectControlGlowIntensity = 1.0f,
                connectRingStyle = def.connectRingStyle,
                connectGlowStyle = def.connectGlowStyle,
                connectShowLabel = false,
                connectAnimationStyle = def.connectAnimationStyle,
                connectAnimationSpeed = 1.0f
            )
            "HOME_LAYOUT" -> cfg.copy(
                homeLayoutPreset = HomeLayoutPreset.CLASSIC,
                homeModuleOrder = def.homeModuleOrder,
                homeModuleVisibility = emptyMap(),
                homeModuleSizes = emptyMap()
            )
            "NAVIGATION" -> cfg.copy(
                navigationStyle = NavigationStyle.CLASSIC,
                navLabelsEnabled = true,
                navIndicatorStyle = "PILL",
                navigationTabOrder = def.navigationTabOrder,
                navigationTabVisibility = emptyMap()
            )
            "SERVER_LIST" -> cfg.copy(
                density = CardDensity.COMFORTABLE,
                serverListDetails = ListDetailsConfig(),
                serverListSort = "DEFAULT"
            )
            "TYPOGRAPHY" -> cfg.copy(
                fontChoice = FontChoice.VARIABLE,
                monospaceChoice = MonospaceFontChoice.VARIABLE_MONO,
                uiScale = 1.0f,
                fontScale = 1.0f,
                fontWeightOffset = 0,
                letterSpacingMultiplier = 1.0f,
                lineSpacingMultiplier = 1.0f,
                customFontUri = null,
                customFontName = null
            )
            "MOTION" -> cfg.copy(
                motionMode = "FULL",
                reduceMotion = false,
                motionDurationMultiplier = 1.0f,
                liteUiMode = false,
                hapticFeedbackEnabled = true
            )
            "ICONS" -> cfg.copy(
                iconStyle = def.iconStyle,
                iconScale = 1.0f
            )
            else -> cfg
        }
    }

    fun resetAllToDefault() {
        viewModelScope.launch {
            countdownJob?.cancel()
            _pendingRiskyTheme.value = null
            val currentAlias = activeTheme.value.launcherIconAlias
            themeRepository.setActiveTheme(ThemeRepository.DEFAULT_THEME.copy(launcherIconAlias = currentAlias))
        }
    }

    // Theme Import (Preview-Before-Apply) & Export
    suspend fun exportTheme(includeWallpaper: Boolean): Result<File> {
        return ThemePackageEngine.exportThemePackage(context, activeTheme.value, includeWallpaper)
    }

    fun prepareThemeImport(uri: Uri, onError: (String) -> Unit) {
        viewModelScope.launch {
            val res = ThemePackageEngine.inspectThemeFromUri(context, uri)
            res.onSuccess { preview ->
                _pendingImportPreview.value = preview
            }.onFailure { err ->
                onError(err.message ?: "Invalid theme package")
            }
        }
    }

    fun confirmPendingImport(onSuccess: () -> Unit, onError: (String) -> Unit) {
        val preview = _pendingImportPreview.value ?: return
        _pendingImportPreview.value = null
        viewModelScope.launch {
            val materialized = ThemePackageEngine.materializePreview(context, preview)
            materialized.onSuccess { cfg ->
                applyThemeSafely(cfg.copy(launcherIconAlias = activeTheme.value.launcherIconAlias))
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "Failed to apply theme package")
            }
        }
    }

    fun dismissPendingImport() {
        _pendingImportPreview.value = null
    }

    // Mutually-exclusive launcher icon aliases (never disables MainActivity)
    fun switchLauncherIcon(aliasSuffix: String) {
        applyImmediate { it.copy(launcherIconAlias = aliasSuffix) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val aliases = listOf(
                    "MainActivityAliasDefault",
                    "MainActivityAliasCrimson",
                    "MainActivityAliasViolet",
                    "MainActivityAliasMonochrome",
                    "MainActivityAliasStealth",
                    "MainActivityAliasNotes"
                )
                val targetAlias = if (aliasSuffix.equals("Default", ignoreCase = true)) {
                    "MainActivityAliasDefault"
                } else {
                    "MainActivityAlias$aliasSuffix"
                }

                // Enable target first so OS never observes 0 enabled LAUNCHER entrypoints
                val enableComponent = ComponentName(context.packageName, "${context.packageName}.$targetAlias")
                pm.setComponentEnabledSetting(
                    enableComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                for (alias in aliases) {
                    if (alias != targetAlias) {
                        val component = ComponentName(context.packageName, "${context.packageName}.$alias")
                        pm.setComponentEnabledSetting(
                            component,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("AppearanceViewModel", "switchLauncherIcon failed: ${e.message}", e)
            }
        }
    }

    // Wallpaper management (downscaled off main thread + extracted palette)
    fun setInAppBackgroundImageFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val destFile = File(context.filesDir, "custom_wallpaper.jpg")
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, boundsOptions)
                }

                val targetW = 1080
                val targetH = 2400
                var sampleSize = 1
                if (boundsOptions.outHeight > targetH || boundsOptions.outWidth > targetW) {
                    val halfH = boundsOptions.outHeight / 2
                    val halfW = boundsOptions.outWidth / 2
                    while ((halfH / sampleSize) >= targetH || (halfW / sampleSize) >= targetW) {
                        sampleSize *= 2
                    }
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOptions)
                }

                if (bitmap != null) {
                    destFile.outputStream().use { output ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
                    }
                    bitmap.recycle()
                    val swatches = WallpaperColorExtractor.extractPaletteFromFile(destFile.absolutePath)
                    _extractedWallpaperColors.value = swatches
                    withContext(Dispatchers.Main) {
                        val cur = activeTheme.value
                        val next = if (cur.wallpaperPaletteExtract && swatches.isNotEmpty()) {
                            cur.copy(
                                presetId = "custom",
                                backgroundType = BackgroundType.USER_IMAGE,
                                backgroundImageUri = destFile.absolutePath,
                                primaryColorHex = swatches.first(),
                                accentColorHex = swatches.getOrElse(1) { swatches.first() }
                            )
                        } else {
                            cur.copy(
                                backgroundType = BackgroundType.USER_IMAGE,
                                backgroundImageUri = destFile.absolutePath
                            )
                        }
                        themeRepository.setActiveTheme(next.clamped())
                    }
                }
            } catch (e: Throwable) {
                android.util.Log.e("AppearanceViewModel", "Failed to save wallpaper from URI: ${e.message}", e)
            }
        }
    }

    suspend fun loadEyedropperBitmap(): Bitmap? =
        WallpaperColorExtractor.loadEyedropperPreview(activeTheme.value.backgroundImageUri)

    fun applyExtractedPaletteFromWallpaper() {
        val swatches = _extractedWallpaperColors.value
        if (swatches.isEmpty()) return
        applyImmediate {
            it.copy(
                presetId = "custom",
                primaryColorHex = swatches.first(),
                accentColorHex = swatches.getOrElse(1) { swatches.first() },
                recentColors = (swatches.take(2) + it.recentColors).distinct().take(12)
            )
        }
    }

    fun setWallpaperFitMode(mode: String) = applyImmediate { it.copy(backgroundFitMode = mode) }
    fun setBackgroundDim(dimAlpha: Float) = applyImmediate { it.copy(backgroundDimAlpha = dimAlpha) }
    fun setBackgroundBlur(blurDp: Int) = applyImmediate { it.copy(backgroundBlurRadius = blurDp) }
    fun setBackgroundOpacity(opacity: Float) = applyImmediate { it.copy(backgroundOpacity = opacity) }
    fun setBackgroundParallax(enabled: Boolean) = applyImmediate { it.copy(backgroundParallax = enabled) }
    fun setBackgroundAnimated(enabled: Boolean) = applyImmediate { it.copy(backgroundAnimated = enabled) }
    fun setWallpaperPaletteExtract(enabled: Boolean) = applyImmediate { it.copy(wallpaperPaletteExtract = enabled) }

    fun clearInAppBackground() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                File(context.filesDir, "custom_wallpaper.jpg").delete()
            } catch (_: Throwable) {}
        }
        _extractedWallpaperColors.value = emptyList()
        applyImmediate {
            it.copy(
                backgroundType = BackgroundType.SOLID,
                backgroundImageUri = null
            )
        }
    }
}
