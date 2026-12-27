package app.nebula.vpn.ui

import android.Manifest
import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.os.StrictMode
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import app.nebula.vpn.ui.components.NebulaBottomNav
import app.nebula.vpn.ui.components.NebulaConfirmationDialog
import app.nebula.vpn.ui.components.NebulaContentDialog
import app.nebula.vpn.ui.components.NebulaNavDestination
import app.nebula.vpn.ui.components.NebulaNavigationRail
import app.nebula.vpn.ui.components.NebulaSnackbar
import app.nebula.vpn.ui.components.NebulaTopBar
import app.nebula.vpn.ui.onboarding.OnboardingImportStatus
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import app.nebula.vpn.core.model.NavigationStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import app.nebula.vpn.R
import app.nebula.vpn.core.model.BackgroundType
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.RoutingRule
import app.nebula.vpn.core.model.RuleAction
import app.nebula.vpn.core.model.RuleType
import app.nebula.vpn.core.parser.LinkParser
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.RoutingRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.SubscriptionRepository
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.ui.appearance.ThemeHub
import app.nebula.vpn.ui.appearance.AppearanceViewModel
import app.nebula.vpn.ui.doctor.DoctorScreen
import app.nebula.vpn.ui.doctor.DoctorViewModel
import app.nebula.vpn.ui.home.HomeScreen
import app.nebula.vpn.ui.home.HomeViewModel
import app.nebula.vpn.ui.onboarding.OnboardingScreen
import app.nebula.vpn.ui.routing.RoutingScreen
import app.nebula.vpn.ui.routing.RoutingViewModel
import app.nebula.vpn.ui.scanner.QrScannerDialog
import app.nebula.vpn.ui.servers.ServersScreen
import app.nebula.vpn.ui.servers.ServersViewModel
import app.nebula.vpn.ui.settings.SettingsScreen
import app.nebula.vpn.ui.settings.SettingsViewModel
import app.nebula.vpn.ui.theme.EmeraldGreen
import app.nebula.vpn.ui.theme.LocalThemeConfig
import app.nebula.vpn.ui.theme.NebulaTheme
import app.nebula.vpn.ui.tools.ToolsScreen
import app.nebula.vpn.ui.tools.ToolsViewModel
import app.nebula.vpn.vpn.BootReceiver
import app.nebula.vpn.vpn.ProxyVpnService
import app.nebula.vpn.vpn.VpnTileService
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

sealed class Screen(
    val index: Int,
    val titleRes: Int,
    val icon: ImageVector,
    val shortTitleRes: Int = titleRes
) {
    object Home : Screen(0, R.string.nav_home, Icons.Default.Shield, R.string.nav_home_short)
    object Servers : Screen(1, R.string.nav_servers, Icons.Default.Dns, R.string.nav_servers_short)
    object Settings : Screen(2, R.string.nav_settings, Icons.Default.Settings, R.string.nav_settings_short)
    object Routing : Screen(3, R.string.nav_routing, Icons.AutoMirrored.Filled.AltRoute, R.string.nav_routing_short)
    object Doctor : Screen(4, R.string.nav_doctor, Icons.Default.MedicalServices)
    object Tools : Screen(5, R.string.nav_tools, Icons.Default.Build, R.string.nav_tools_short)
    object Appearance : Screen(6, R.string.nav_appearance, Icons.Default.Palette)
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onStart() {
        super.onStart()
        app.nebula.vpn.vpn.TrafficDemand.onStart()
    }

    override fun onStop() {
        app.nebula.vpn.vpn.TrafficDemand.onStop()
        super.onStop()
    }


    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject lateinit var homeRouting: app.nebula.vpn.data.repository.RoutingRepository

    @Inject
    lateinit var themeRepository: ThemeRepository

    @Inject
    lateinit var profileRepository: ProfileRepository

    @Inject
    lateinit var subscriptionRepository: SubscriptionRepository

    @Inject
    lateinit var routingRepository: RoutingRepository

    @Inject
    lateinit var vpnRepository: VpnRepository

    @Inject
    lateinit var demoModeManager: app.nebula.vpn.core.demo.DemoModeManager

    private var onVpnPermissionGranted: (() -> Unit)? = null

    private val vpnPrepareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onVpnPermissionGranted?.invoke()
        }
        onVpnPermissionGranted = null
    }

    private val hasNotificationPermissionState = mutableStateOf(true)
    @Volatile
    private var isInitialPrefsReady = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermissionState.value = granted
    }

    private fun refreshNotificationPermissionState() {
        hasNotificationPermissionState.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private var pendingImportProfileState = mutableStateOf<ProxyProfile?>(null)
    private var pendingImportSubscriptionUrl = mutableStateOf<String?>(null)
    private val sharedSticker = mutableStateOf<Uri?>(null)
    private val requestedScreenState = mutableStateOf<Screen?>(null)
    private val initialThemeState = mutableStateOf(ThemeRepository.DEFAULT_THEME)
    private val initialOnboardingDoneState = mutableStateOf<Boolean?>(null)
    private val initialLanguageCodeState = mutableStateOf("en")
    private val forceRtlPreviewState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        if (app.nebula.vpn.BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
        }
        val splashStartMs = System.currentTimeMillis()
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshNotificationPermissionState()

        splashScreen.setKeepOnScreenCondition {
            !isInitialPrefsReady && (System.currentTimeMillis() - splashStartMs < 250L)
        }
        lifecycleScope.launch {
            try {
                initialThemeState.value = themeRepository.activeTheme.first()
                initialLanguageCodeState.value = settingsRepository.languageCode.first()
                val storedOnboarding = settingsRepository.onboardingDone.first()
                if (initialOnboardingDoneState.value == null) {
                    initialOnboardingDoneState.value = storedOnboarding
                }
            } finally {
                if (initialOnboardingDoneState.value == null) {
                    initialOnboardingDoneState.value = false
                }
                isInitialPrefsReady = true
            }
        }

        // Initialize Theme Safety Net (crash-loop detection & auto-revert guard)
        app.nebula.vpn.ui.theme.ThemeSafetyNet.onAppStartup(this, themeRepository, lifecycleScope)

        // Ensure MainActivity component is enabled off the main thread to avoid PackageManager IPC blocking cold start
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val mainComp = android.content.ComponentName(this@MainActivity, MainActivity::class.java)
                if (packageManager.getComponentEnabledSetting(mainComp) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                    packageManager.setComponentEnabledSetting(
                        mainComp,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            } catch (_: Exception) {}
        }

        // Apply FLAG_SECURE dynamically
        lifecycleScope.launch {
            settingsRepository.flagSecureEnabled.collect { secure ->
                if (secure) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        // Handle initial intent for deep links
        handleIntent(intent)

        setContent {
            val activeTheme by themeRepository.activeTheme.collectAsState(
                initial = initialThemeState.value
            )
            val preloadedOnboarding = initialOnboardingDoneState.value
            val isOnboardingDone by settingsRepository.onboardingDone.collectAsState(
                initial = preloadedOnboarding ?: true
            )
            val currentLanguageCode by settingsRepository.languageCode.collectAsState(
                initial = initialLanguageCodeState.value
            )

            // Request notification permission only after onboarding finishes (or Step 3 triggers it directly)
            LaunchedEffect(isOnboardingDone) {
                if (isOnboardingDone && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            val baseContext = LocalContext.current
            val systemLayoutDir = baseContext.resources.configuration.layoutDirection
            val (localizedContext, localizedConfig) = remember(currentLanguageCode, systemLayoutDir) {
                val targetLocale = when (currentLanguageCode) {
                    "ru" -> Locale("ru")
                    "uk" -> Locale("uk")
                    "zh-CN", "zh" -> Locale.SIMPLIFIED_CHINESE
                    "de" -> Locale.GERMAN
                    else -> Locale.ENGLISH
                }
                Locale.setDefault(targetLocale)
                val config = Configuration(baseContext.resources.configuration)
                config.setLocale(targetLocale)
                if (systemLayoutDir == android.view.View.LAYOUT_DIRECTION_RTL) {
                    config.setLayoutDirection(Locale("ar"))
                }
                val configContext = try {
                    baseContext.createConfigurationContext(config)
                } catch (_: Exception) {
                    baseContext
                }
                // Must wrap this@MainActivity so Hilt findActivity() unwraps to an Activity context
                val wrapped = object : ContextWrapper(this@MainActivity) {
                    override fun getResources(): Resources = configContext.resources
                    override fun getAssets() = configContext.assets
                }
                Pair(wrapped, config)
            }

            val forceRtlPreview by forceRtlPreviewState
            val resolvedLayoutDirection = if (
                forceRtlPreview ||
                systemLayoutDir == android.view.View.LAYOUT_DIRECTION_RTL
            ) {
                androidx.compose.ui.unit.LayoutDirection.Rtl
            } else {
                androidx.compose.ui.platform.LocalLayoutDirection.current
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                androidx.compose.ui.platform.LocalLayoutDirection provides resolvedLayoutDirection
            ) {
                val snackbarHostState = remember { SnackbarHostState() }
                val uiScope = rememberCoroutineScope()
                val view = LocalView.current

                app.nebula.vpn.ui.appearance.InterfaceTheme(activeTheme) {
                val systemBarDark = !NebulaTheme.colors.isDark
                SideEffect {
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = systemBarDark
                        isAppearanceLightNavigationBars = systemBarDark
                    }
                }

                if (!isInitialPrefsReady && preloadedOnboarding == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(NebulaTheme.colors.background)
                    )
                } else if (!isOnboardingDone) {
                    val hasNotifPerm by hasNotificationPermissionState
                    OnboardingScreen(
                        currentLanguageCode = currentLanguageCode,
                        activeDirection = activeTheme.direction,
                        hasNotificationPermission = hasNotifPerm,
                        onSelectLanguage = { code ->
                            lifecycleScope.launch { settingsRepository.setLanguageCode(code) }
                        },
                        onSelectDirection = { presetId ->
                            lifecycleScope.launch {
                                when (presetId) {
                                    "clean_mono" -> themeRepository.setActiveTheme(ThemeRepository.PRESET_CLEAN_MONO)
                                    "soft_material" -> themeRepository.setActiveTheme(ThemeRepository.PRESET_SOFT_MATERIAL)
                                    else -> themeRepository.setActiveTheme(ThemeRepository.PRESET_AURORA_GLASS)
                                }
                            }
                        },
                        onImportLink = { rawLink ->
                            if (rawLink.startsWith("http://", ignoreCase = true) ||
                                rawLink.startsWith("https://", ignoreCase = true)
                            ) {
                                when (val res = subscriptionRepository.addSubscription(rawLink)) {
                                    is Result.Success -> OnboardingImportStatus(
                                        isSuccess = true,
                                        message = getString(R.string.onboarding_sub_added_ready, res.data.title)
                                    )
                                    is Result.Error -> OnboardingImportStatus(
                                        isSuccess = false,
                                        message = getString(
                                            R.string.import_subscription_error,
                                            res.exception.message ?: ""
                                        )
                                    )
                                }
                            } else {
                                when (val parsed = LinkParser.parse(rawLink)) {
                                    is Result.Success -> {
                                        profileRepository.saveProfile(parsed.data)
                                        settingsRepository.setSelectedProfileId(parsed.data.id)
                                        OnboardingImportStatus(
                                            isSuccess = true,
                                            message = getString(R.string.import_profile_success, parsed.data.name)
                                        )
                                    }
                                    is Result.Error -> OnboardingImportStatus(
                                        isSuccess = false,
                                        message = parsed.exception.message ?: getString(R.string.import_qr_unknown)
                                    )
                                }
                            }
                        },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                hasNotificationPermissionState.value = true
                            }
                        },
                        onComplete = { routingPresetDirectRu ->
                            lifecycleScope.launch {
                                settingsRepository.setOnboardingDone(true)
                                if (routingPresetDirectRu) {
                                    routingRepository.saveRules(
                                        listOf(
                                            RoutingRule(
                                                id = UUID.randomUUID().toString(),
                                                type = RuleType.DOMAIN_SUFFIX,
                                                value = "ru",
                                                action = RuleAction.DIRECT,
                                                priority = 0
                                            ),
                                            RoutingRule(
                                                id = UUID.randomUUID().toString(),
                                                type = RuleType.DOMAIN_SUFFIX,
                                                value = "su",
                                                action = RuleAction.DIRECT,
                                                priority = 1
                                            ),
                                            RoutingRule(
                                                id = UUID.randomUUID().toString(),
                                                type = RuleType.DOMAIN_SUFFIX,
                                                value = "xn--p1ai",
                                                action = RuleAction.DIRECT,
                                                priority = 2
                                            )
                                        )
                                    )
                                }
                            }
                        }
                    )
                } else {
                    MainNavigationContent(snackbarHostState = snackbarHostState)
                }

                // Import Single Server Confirmation Dialog
                val pending = pendingImportProfileState.value
                if (pending != null) {
                    NebulaContentDialog(
                        title = stringResource(R.string.add_profile),
                        confirmText = stringResource(R.string.import_profile_action),
                        cancelText = stringResource(R.string.common_cancel),
                        onConfirm = {
                            pendingImportProfileState.value = null
                            lifecycleScope.launch {
                                profileRepository.saveProfile(pending)
                                settingsRepository.setSelectedProfileId(pending.id)
                                snackbarHostState.showSnackbar(
                                    getString(R.string.import_profile_success, pending.name)
                                )
                            }
                        },
                        onDismiss = { pendingImportProfileState.value = null }
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.import_profile_name_label, pending.name),
                                color = NebulaTheme.colors.textSecondary
                            )
                            Text(
                                text = stringResource(R.string.import_profile_protocol_label, pending.protocol.name),
                                color = NebulaTheme.colors.textSecondary
                            )
                            Text(
                                text = stringResource(
                                    R.string.import_profile_address_label,
                                    pending.server,
                                    pending.port
                                ),
                                color = NebulaTheme.colors.textSecondary
                            )
                        }
                    }
                }

                // Import Subscription Confirmation Dialog
                val pendingSub = pendingImportSubscriptionUrl.value
                if (pendingSub != null) {
                    NebulaConfirmationDialog(
                        title = stringResource(R.string.import_subscription_confirm_title),
                        message = stringResource(R.string.import_subscription_confirm_desc, pendingSub),
                        confirmText = stringResource(R.string.import_profile_action),
                        cancelText = stringResource(R.string.common_cancel),
                        onConfirm = {
                            val url = pendingSub
                            pendingImportSubscriptionUrl.value = null
                            uiScope.launch {
                                when (val res = subscriptionRepository.addSubscription(url)) {
                                    is Result.Success -> snackbarHostState.showSnackbar(
                                        getString(R.string.import_subscription_added, res.data.title)
                                    )
                                    is Result.Error -> snackbarHostState.showSnackbar(
                                        getString(
                                            R.string.import_subscription_error,
                                            res.exception.message ?: ""
                                        )
                                    )
                                }
                            }
                        },
                        onDismiss = { pendingImportSubscriptionUrl.value = null }
                    )
                }
            }
        }
    }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    companion object {
        const val EXTRA_OPEN_SCREEN = "app.nebula.vpn.extra.OPEN_SCREEN"
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type in setOf(
                "image/webp", "image/gif", "image/png", "application/x-tgsticker",
                "application/x-tgs", "application/json", "application/zip")) {
            val stream = androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            if (stream?.scheme == "content") {
                sharedSticker.value = stream
                requestedScreenState.value = Screen.Appearance
                intent.removeExtra(Intent.EXTRA_STREAM)
            }
            return
        }
        intent?.getStringExtra(EXTRA_OPEN_SCREEN)?.let { screenKey ->
            when (screenKey.lowercase()) {
                "doctor" -> requestedScreenState.value = Screen.Doctor
                "tools" -> requestedScreenState.value = Screen.Tools
                "servers" -> requestedScreenState.value = Screen.Servers
                "routing" -> requestedScreenState.value = Screen.Routing
                "settings" -> requestedScreenState.value = Screen.Settings
            }
            intent.removeExtra(EXTRA_OPEN_SCREEN)
            return
        }
        val uri: Uri? = intent?.data
        if (uri != null) {
            if (uri.scheme == "nebula" && uri.host == "doctor") {
                requestedScreenState.value = Screen.Doctor
                return
            }
            if (uri.scheme == "nebula" && uri.host == "set") {
                if (!app.nebula.vpn.BuildConfig.DEBUG) {
                    // Reject external deep-link state mutation in production release builds
                    return
                }
                uri.getQueryParameter("lang")?.let { lang ->
                    lifecycleScope.launch { settingsRepository.setLanguageCode(lang) }
                }
                uri.getQueryParameter("preset")?.let { preset ->
                    lifecycleScope.launch {
                        var adjustedTheme = ThemeRepository.BUILT_IN_PRESETS
                            .firstOrNull { it.presetId == preset }
                            ?: when (preset) {
                                "aurora_glass" -> ThemeRepository.PRESET_AURORA_GLASS
                                "clean_mono" -> ThemeRepository.PRESET_CLEAN_MONO
                                "soft_material" -> ThemeRepository.PRESET_SOFT_MATERIAL
                                else -> ThemeRepository.DEFAULT_THEME
                            }
                        uri.getQueryParameter("density")?.let { d ->
                            val density = when (d.lowercase()) {
                                "compact" -> app.nebula.vpn.core.model.CardDensity.COMPACT
                                "spacious" -> app.nebula.vpn.core.model.CardDensity.SPACIOUS
                                else -> app.nebula.vpn.core.model.CardDensity.COMFORTABLE
                            }
                            adjustedTheme = adjustedTheme.copy(density = density)
                        }
                        uri.getQueryParameter("fontscale")?.toFloatOrNull()?.let { fs ->
                            adjustedTheme = adjustedTheme.copy(fontScale = fs)
                        }
                        if (app.nebula.vpn.BuildConfig.DEBUG) {
                            when (uri.getQueryParameter("wallpaper")?.lowercase()) {
                                "sample" -> {
                                    val wpPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        val outFile = java.io.File(cacheDir, "debug_aurora_wallpaper.png")
                                        if (!outFile.exists()) {
                                            val bmp = android.graphics.Bitmap.createBitmap(360, 800, android.graphics.Bitmap.Config.ARGB_8888)
                                            val canvas = android.graphics.Canvas(bmp)
                                            val paint = android.graphics.Paint().apply {
                                                shader = android.graphics.LinearGradient(
                                                    0f, 0f, 360f, 800f,
                                                    intArrayOf(0xFF0A2E38.toInt(), 0xFF154E63.toInt(), 0xFF3A1C71.toInt(), 0xFF1A5E4B.toInt()),
                                                    null,
                                                    android.graphics.Shader.TileMode.CLAMP
                                                )
                                            }
                                            canvas.drawRect(0f, 0f, 360f, 800f, paint)
                                            java.io.FileOutputStream(outFile).use { fos ->
                                                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, fos)
                                            }
                                            bmp.recycle()
                                        }
                                        outFile.absolutePath
                                    }
                                    adjustedTheme = adjustedTheme.copy(
                                        direction = app.nebula.vpn.core.model.DesignDirection.AURORA_GLASS,
                                        surfaceStyle = app.nebula.vpn.core.model.SurfaceStyle.GLASS,
                                        glassContainerAlpha = 0.78f,
                                        backgroundType = app.nebula.vpn.core.model.BackgroundType.USER_IMAGE,
                                        backgroundImageUri = wpPath,
                                        backgroundDimAlpha = 0.22f,
                                        backgroundBlurRadius = 10
                                    )
                                }
                                "clear" -> {
                                    adjustedTheme = adjustedTheme.copy(backgroundImageUri = null)
                                }
                            }
                        }
                        themeRepository.setActiveTheme(adjustedTheme)
                    }
                }
                if (app.nebula.vpn.BuildConfig.DEBUG) {
                    uri.getQueryParameter("demo")?.let { demoFlag ->
                        if (demoFlag.equals("true", ignoreCase = true) || demoFlag == "1") {
                            val scenParam = uri.getQueryParameter("scenario")?.uppercase()
                            val stateParam = uri.getQueryParameter("state")?.uppercase()
                            val scen = app.nebula.vpn.core.demo.DemoScenario.entries.firstOrNull { it.name == scenParam }
                                ?: app.nebula.vpn.core.demo.DemoScenario.POPULATED
                            val preset = app.nebula.vpn.core.demo.DemoConnectionPreset.entries.firstOrNull { it.name == stateParam }
                                ?: when (scen) {
                                    app.nebula.vpn.core.demo.DemoScenario.EMPTY -> app.nebula.vpn.core.demo.DemoConnectionPreset.DISCONNECTED
                                    app.nebula.vpn.core.demo.DemoScenario.LOADING -> app.nebula.vpn.core.demo.DemoConnectionPreset.CONNECTING
                                    app.nebula.vpn.core.demo.DemoScenario.ERROR -> app.nebula.vpn.core.demo.DemoConnectionPreset.ERROR
                                    app.nebula.vpn.core.demo.DemoScenario.POPULATED -> app.nebula.vpn.core.demo.DemoConnectionPreset.CONNECTED
                                }
                            demoModeManager.enableDemo(scen, preset)
                        } else if (demoFlag.equals("false", ignoreCase = true) || demoFlag == "0") {
                            demoModeManager.disableDemo()
                        }
                    }
                }
                uri.getQueryParameter("rtl")?.let { rtl ->
                    forceRtlPreviewState.value = rtl.equals("true", ignoreCase = true) || rtl == "1"
                }
                uri.getQueryParameter("onboarding")?.let { onb ->
                    if (onb.equals("show", ignoreCase = true) || onb == "0") {
                        initialOnboardingDoneState.value = false
                        lifecycleScope.launch { settingsRepository.setOnboardingDone(false) }
                    } else if (onb.equals("done", ignoreCase = true) || onb == "1") {
                        initialOnboardingDoneState.value = true
                        lifecycleScope.launch { settingsRepository.setOnboardingDone(true) }
                    }
                }
                uri.getQueryParameter("screen")?.let { s ->
                    when (s.lowercase()) {
                        "home" -> requestedScreenState.value = Screen.Home
                        "servers" -> requestedScreenState.value = Screen.Servers
                        "routing" -> requestedScreenState.value = Screen.Routing
                        "doctor" -> requestedScreenState.value = Screen.Doctor
                        "tools" -> requestedScreenState.value = Screen.Tools
                        "appearance" -> requestedScreenState.value = Screen.Appearance
                        "settings" -> requestedScreenState.value = Screen.Settings
                    }
                }
                return
            }
            val link = uri.toString().trim()
            if (link.startsWith("http://", ignoreCase = true) || link.startsWith("https://", ignoreCase = true)) {
                pendingImportSubscriptionUrl.value = link
            } else {
                val parsed = LinkParser.parse(link)
                if (parsed is Result.Success) {
                    pendingImportProfileState.value = parsed.data
                }
            }
        }
    }

    fun requestVpnPermissionAndExecute(action: () -> Unit) {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            onVpnPermissionGranted = action
            vpnPrepareLauncher.launch(prepareIntent)
        } else {
            action.invoke()
        }
    }

    @Composable
    private fun MainNavigationContent(snackbarHostState: SnackbarHostState) {
        var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
        var previousTopScreen by remember { mutableStateOf<Screen>(Screen.Home) }
        var showQrScanner by remember { mutableStateOf(false) }

        val navigateToTopScreen: (Screen) -> Unit = { target ->
            previousTopScreen = target
            currentScreen = target
        }
        val navigateToSubScreen: (Screen) -> Unit = { target ->
            if (currentScreen !in listOf(Screen.Doctor, Screen.Appearance)) {
                previousTopScreen = currentScreen
            }
            currentScreen = target
        }

        val requestedScreen by requestedScreenState
        LaunchedEffect(requestedScreen) {
            val req = requestedScreen
            if (req != null) {
                if (req in listOf(Screen.Doctor, Screen.Appearance)) {
                    navigateToSubScreen(req)
                } else {
                    navigateToTopScreen(req)
                }
                requestedScreenState.value = null
            }
        }

        val homeViewModel: HomeViewModel = hiltViewModel()
        val updateState by app.nebula.vpn.ui.update.AndroidAppUpdater.state.collectAsState()
        val localCtx = LocalContext.current

        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(1500L)
            app.nebula.vpn.ui.update.AndroidAppUpdater.checkOnStartupIfNeeded()
        }

        val appLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(appLifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    app.nebula.vpn.ui.update.AndroidAppUpdater.checkOnForegroundIfStale()
                }
            }
            appLifecycleOwner.lifecycle.addObserver(observer)
            onDispose { appLifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val configuration = LocalConfiguration.current
        val isWideScreen = configuration.screenWidthDp >= 600

        val themeConfig = LocalThemeConfig.current
        val screenKeyMap = mapOf(
            "HOME" to Screen.Home,
            "SERVERS" to Screen.Servers,
            "ROUTING" to Screen.Routing,
            "TOOLS" to Screen.Tools,
            "SETTINGS" to Screen.Settings
        )

        // Primary navigation tabs respecting user order & visibility while guaranteeing Settings remains reachable
        val configuredTabs = themeConfig.navigationTabOrder.mapNotNull { key ->
            val scr = screenKeyMap[key]
            if (scr != null && themeConfig.isNavTabVisible(key)) scr else null
        }.ifEmpty {
            listOf(
                Screen.Home,
                Screen.Servers,
                Screen.Routing,
                Screen.Tools,
                Screen.Settings
            )
        }
        val bottomBarScreens = if (Screen.Settings in configuredTabs) {
            configuredTabs
        } else {
            configuredTabs + Screen.Settings
        }

        val isSubScreen = currentScreen in listOf(
            Screen.Doctor,
            Screen.Appearance
        )

        BackHandler(enabled = isSubScreen || currentScreen != Screen.Home) {
            if (isSubScreen) {
                currentScreen = previousTopScreen
            } else {
                navigateToTopScreen(Screen.Home)
            }
        }
        val imgUri = themeConfig.backgroundImageUri
        val hasCustomImage = themeConfig.backgroundType == BackgroundType.USER_IMAGE &&
                !imgUri.isNullOrEmpty() &&
                (imgUri.startsWith("http://", ignoreCase = true) ||
                 imgUri.startsWith("https://", ignoreCase = true) ||
                 imgUri.startsWith("content://", ignoreCase = true) ||
                 java.io.File(imgUri).exists())
        val navColors = NebulaTheme.colors
        val topLevelDestinations = bottomBarScreens.map { screen ->
            NebulaNavDestination(
                id = screen.index.toString(),
                label = stringResource(screen.shortTitleRes),
                icon = screen.icon
            )
        }
        val railDestinations = bottomBarScreens.map { screen ->
            NebulaNavDestination(
                id = screen.index.toString(),
                label = stringResource(screen.titleRes),
                icon = screen.icon
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(navColors.background)
        ) {
            val paused = remember { mutableStateOf(false) }
            val heroVisible = currentScreen == Screen.Home
            if (heroVisible || (hasCustomImage && currentScreen != Screen.Appearance)) {
                val state by homeViewModel.connectionState.collectAsState()
                app.nebula.vpn.ui.appearance.ThemeBackdrop(themeConfig,
                    app.nebula.vpn.ui.phone.Phase.of(state), !paused.value, hasCustomImage, currentScreen.index)
            }
            Scaffold(
                containerColor = if (hasCustomImage || heroVisible) Color.Transparent else navColors.background,
                contentWindowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding()
                    ) { data ->
                        NebulaSnackbar(snackbarData = data)
                    }
                },
                bottomBar = {
                    if (!isWideScreen && currentScreen != Screen.Appearance) {
                        NebulaBottomNav(
                            destinations = topLevelDestinations,
                            selectedId = currentScreen.index.toString(),
                            onSelect = { selectedId ->
                                bottomBarScreens.firstOrNull { it.index.toString() == selectedId }
                                    ?.let(navigateToTopScreen)
                            },
                            style = themeConfig.navigationStyle,
                            showLabels = themeConfig.navLabelsEnabled,
                            indicatorStyle = themeConfig.navIndicatorStyle
                        )
                    }
                }
            ) { paddingValues ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    if (isWideScreen && currentScreen != Screen.Appearance) {
                        NebulaNavigationRail(
                            destinations = railDestinations,
                            selectedId = currentScreen.index.toString(),
                            onSelect = { selectedId ->
                                bottomBarScreens.firstOrNull { it.index.toString() == selectedId }
                                    ?.let(navigateToTopScreen)
                            },
                            modifier = Modifier.windowInsetsPadding(
                                WindowInsets.statusBars.union(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.Start)
                                )
                            )
                        )
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        // Sleek top update banner when a newer GitHub release is available
                        app.nebula.vpn.ui.update.UpdateAvailableBanner(
                            state = updateState,
                            onOpenDialog = { app.nebula.vpn.ui.update.AndroidAppUpdater.openDialog() },
                            onDismiss = { app.nebula.vpn.ui.update.AndroidAppUpdater.dismissBanner() }
                        )

                        // Unified edge-to-edge sub-screen TopBar
                        if (isSubScreen && currentScreen != Screen.Appearance) {
                            NebulaTopBar(
                                title = stringResource(currentScreen.titleRes),
                                onBackClick = { currentScreen = previousTopScreen }
                            )
                        }

                        // Content with unified Nebula motion transitions
                        val navMotion = NebulaTheme.motion
                        AnimatedContent(
                            targetState = currentScreen,
                            modifier = Modifier.weight(1f),
                            contentKey = { it::class },
                            transitionSpec = {
                                if (navMotion.isOff) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val dur = navMotion.durationSelection
                                    val intoSub = targetState == Screen.Doctor ||
                                        targetState == Screen.Appearance
                                    val fromSub = initialState == Screen.Doctor ||
                                        initialState == Screen.Appearance
                                    when {
                                        intoSub && !fromSub -> {
                                            (fadeIn(androidx.compose.animation.core.tween(dur)) +
                                                slideInHorizontally(androidx.compose.animation.core.tween(dur)) { it / 6 })
                                                .togetherWith(
                                                    fadeOut(androidx.compose.animation.core.tween((dur * 0.75f).toInt()))
                                                )
                                        }
                                        fromSub && !intoSub -> {
                                            fadeIn(androidx.compose.animation.core.tween(dur))
                                                .togetherWith(
                                                    fadeOut(androidx.compose.animation.core.tween(dur)) +
                                                        slideOutHorizontally(androidx.compose.animation.core.tween(dur)) { it / 6 }
                                                )
                                        }
                                        else -> {
                                            val tabDur = navMotion.durationPress
                                            fadeIn(androidx.compose.animation.core.tween(tabDur)) togetherWith
                                                fadeOut(androidx.compose.animation.core.tween(tabDur))
                                        }
                                    }
                                }
                            },
                            label = "NebulaScreenContent"
                        ) { targetScreen ->
                            when (targetScreen) {
                                is Screen.Home -> HomeScreen(
                                    viewModel = homeViewModel,
                                    servers = hiltViewModel(),
                                    pauseBackdrop = paused,
                                    rules = if (homeViewModel.isDemoMode.collectAsState().value)
                                        demoModeManager.rules.collectAsState().value else
                                        homeRouting.allRules.collectAsState(initial = emptyList()).value,
                                    onAppearance = { navigateToSubScreen(Screen.Appearance) },
                                    onNavigateToServers = { navigateToTopScreen(Screen.Servers) },
                                    onNavigateToRouting = { navigateToTopScreen(Screen.Routing) },
                                    onNavigateToSettings = { navigateToTopScreen(Screen.Settings) },
                                    onNavigateToDoctor = { navigateToSubScreen(Screen.Doctor) },
                                    onRequestConnect = {
                                        if (demoModeManager.isDemoMode.value) {
                                            homeViewModel.toggleConnection()
                                        } else {
                                            requestVpnPermissionAndExecute {
                                                homeViewModel.toggleConnection()
                                            }
                                        }
                                    }
                                )
                                is Screen.Servers -> {
                                    val serversViewModel: ServersViewModel = hiltViewModel()
                                    ServersScreen(
                                        viewModel = serversViewModel,
                                        onOpenQrScanner = { showQrScanner = true }
                                    )
                                }
                                is Screen.Routing -> {
                                    val routingViewModel: RoutingViewModel = hiltViewModel()
                                    RoutingScreen(viewModel = routingViewModel)
                                }
                                is Screen.Doctor -> {
                                    val doctorViewModel: DoctorViewModel = hiltViewModel()
                                    DoctorScreen(viewModel = doctorViewModel)
                                }
                                is Screen.Tools -> {
                                    val toolsViewModel: ToolsViewModel = hiltViewModel()
                                    ToolsScreen(viewModel = toolsViewModel)
                                }
                                is Screen.Appearance -> {
                                    val appearanceViewModel: AppearanceViewModel = hiltViewModel()
                                    ThemeHub(appearanceViewModel, sharedSticker.value, { sharedSticker.value = null }) { currentScreen = previousTopScreen }
                                }
                                is Screen.Settings -> {
                                    val settingsViewModel: SettingsViewModel = hiltViewModel()
                                    SettingsScreen(
                                        viewModel = settingsViewModel,
                                        onNavigateToRouting = { navigateToTopScreen(Screen.Routing) },
                                        onNavigateToAppearance = { navigateToSubScreen(Screen.Appearance) },
                                        onNavigateToDoctor = { navigateToSubScreen(Screen.Doctor) },
                                        onNavigateToTools = { navigateToTopScreen(Screen.Tools) }
                                    )
                                }
                            }
                        }
                    }
                }

                app.nebula.vpn.ui.update.UpdateAvailableDialog(
                    state = updateState,
                    onDismiss = { app.nebula.vpn.ui.update.AndroidAppUpdater.dismissDialog() },
                    onStartUpdate = { app.nebula.vpn.ui.update.AndroidAppUpdater.startDownloadAndInstall(localCtx) },
                    onCancelDownload = { app.nebula.vpn.ui.update.AndroidAppUpdater.cancelDownload() }
                )

                if (showQrScanner) {
                    QrScannerDialog(
                        onDismissRequest = { showQrScanner = false },
                        onQrCodeScanned = { scannedContent ->
                            showQrScanner = false
                            val trimmed = scannedContent.trim()
                            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                                pendingImportSubscriptionUrl.value = trimmed
                            } else {
                                val parsed = LinkParser.parse(trimmed)
                                if (parsed is Result.Success) {
                                    lifecycleScope.launch {
                                        profileRepository.saveProfile(parsed.data)
                                        settingsRepository.setSelectedProfileId(parsed.data.id)
                                        snackbarHostState.showSnackbar(
                                            getString(R.string.import_profile_success, parsed.data.name)
                                        )
                                    }
                                } else {
                                    lifecycleScope.launch {
                                        snackbarHostState.showSnackbar(getString(R.string.import_qr_unknown))
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
