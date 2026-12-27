package app.nebula.vpn.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import app.nebula.vpn.core.model.ThemeMode
import app.nebula.vpn.desktop.hotkey.GlobalHotkeyManager
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.theme.buildColorScheme
import app.nebula.vpn.desktop.tray.DesktopTray
import app.nebula.vpn.desktop.ui.DesktopApp
import app.nebula.vpn.desktop.ui.WindowsWindowStyling
import app.nebula.vpn.desktop.ui.components.MiniModeWidget
import kotlinx.coroutines.runBlocking
import java.awt.Dimension
import java.io.File
import javax.swing.SwingUtilities
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    // Prevent Windows 11 + NVIDIA G-Sync/VRR/MPO full-screen flicker, monitor blackouts, and
    // detached AWT bottom-canvas artifacts caused by Skiko DX12/OpenGL swapchains and Java2D D3D9.
    // Power users can still override via NEBULA_RENDER_API env var or -Dskiko.renderApi=...
    val envRenderApi = System.getenv("NEBULA_RENDER_API")?.trim()?.uppercase()
    if (!envRenderApi.isNullOrBlank()) {
        System.setProperty("skiko.renderApi", envRenderApi)
    } else if (System.getProperty("skiko.renderApi").isNullOrBlank()) {
        System.setProperty("skiko.renderApi", "SOFTWARE_FAST")
    }
    if (System.getProperty("skiko.vsync.enabled").isNullOrBlank()) {
        System.setProperty("skiko.vsync.enabled", "false")
    }
    System.setProperty("sun.java2d.d3d", "false")
    System.setProperty("sun.java2d.noddraw", "true")
    System.setProperty("sun.java2d.opengl", "false")

    // Dynamically locate skiko native library in packaged application layout
    try {
        val jarDir = File(SingleInstanceGuard::class.java.protectionDomain.codeSource.location.toURI()).parentFile
        val candidates = listOfNotNull(
            jarDir,
            jarDir?.parentFile,
            File(System.getProperty("user.dir", ".")),
            File(System.getProperty("user.dir", "."), "app")
        )
        val skikoDir = candidates.firstOrNull { File(it, "skiko-windows-x64.dll").exists() }
        if (skikoDir != null) {
            System.setProperty("skiko.library.path", skikoDir.absolutePath)
        }
    } catch (_: Exception) {}

    val isMinimizedStartup = args.contains("--minimized")

    // 1. Single Instance Guard
    var restoreWindowTrigger: (() -> Unit)? = null
    val singleInstanceGuard = SingleInstanceGuard {
        restoreWindowTrigger?.invoke()
    }

    if (!singleInstanceGuard.acquireOrSignal()) {
        if (args.contentEquals(arrayOf("--repair-network"))) exitProcess(1)
        println("Nebula is already running. Signaled existing instance to restore window.")
        exitProcess(0)
    }

    // Recovery must only run in the instance holding the file lock.
    if (args.contentEquals(arrayOf("--repair-network"))) {
        val ok = try {
            val proxy = app.nebula.vpn.core.windows.WindowsSystemProxy()
            val restored = proxy.disableProxy()
            app.nebula.vpn.core.windows.WindowsNetworkGuard.flushDnsCache() && restored
        } finally {
            singleInstanceGuard.release()
        }
        exitProcess(if (ok) 0 else 1)
    }
    val appState = DesktopAppState()
    Runtime.getRuntime().addShutdownHook(Thread({
        try {
            appState.dispose()
            runBlocking { appState.controller.stop() }
        } finally {
            singleInstanceGuard.release()
        }
    }, "Nebula-ShutdownHook"))

    // 3. Check for deep link argument
    val supportedSchemes = listOf(
        "vless://", "vmess://", "trojan://", "ss://",
        "hysteria2://", "hy2://", "tuic://", "wireguard://", "wg://", "socks5://", "socks://",
        "happ://", "v2rayng://", "clash://", "sub://"
    )
    val deepLinkArg = args.firstOrNull { arg ->
        supportedSchemes.any { arg.startsWith(it, ignoreCase = true) }
    }
    if (deepLinkArg != null) {
        appState.importLinkOrSubscription(deepLinkArg) { _, _ -> }
    }

    application {
        var isVisible by remember { mutableStateOf(!isMinimizedStartup) }
        val mainWindowState = remember { WindowState(width = 1140.dp, height = 740.dp) }
        val miniWindowState = remember { WindowState(width = 348.dp, height = 192.dp) }

        val systemDark = isSystemInDarkTheme()
        val effectiveThemeMode = if (appState.currentThemeMode == ThemeMode.SYSTEM) {
            if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
        } else {
            appState.currentThemeMode
        }
        val activeColors = remember(effectiveThemeMode, appState.currentThemePreset, appState.customAccentHex) {
            buildColorScheme(effectiveThemeMode, appState.currentThemePreset, appState.customAccentHex)
        }
        val windowIcon = remember(activeColors.primary, activeColors.secondary) {
            BitmapPainter(WindowsWindowStyling.renderNebulaWindowIcon(activeColors.primary, activeColors.secondary))
        }

        restoreWindowTrigger = {
            SwingUtilities.invokeLater {
                isVisible = true
                mainWindowState.isMinimized = false
                miniWindowState.isMinimized = false
                appState.checkForUpdatesIfStale()
            }
        }

        LaunchedEffect(isVisible) {
            if (isVisible) {
                appState.checkForUpdatesIfStale()
            }
        }

        // Global Windows Hotkeys: Ctrl+Shift+V (Toggle VPN), Ctrl+Shift+N (Show/Hide Window)
        val hotkeyManager = remember {
            GlobalHotkeyManager(
                onToggleConnect = { appState.toggleConnect() },
                onToggleWindow = {
                    SwingUtilities.invokeLater {
                        isVisible = !isVisible
                        if (isVisible) {
                            mainWindowState.isMinimized = false
                            miniWindowState.isMinimized = false
                        }
                    }
                }
            )
        }

        LaunchedEffect(appState.globalHotkeysEnabled) {
            if (appState.globalHotkeysEnabled) {
                hotkeyManager.start()
            } else {
                hotkeyManager.stop()
            }
        }

        DisposableEffect(Unit) {
            onDispose { hotkeyManager.stop() }
        }

        // System Tray Integration
        DesktopTray(
            state = appState,
            isVisible = isVisible,
            onToggleWindow = {
                isVisible = !isVisible
                if (isVisible) {
                    mainWindowState.isMinimized = false
                    miniWindowState.isMinimized = false
                }
            },
            onToggleMiniMode = {
                appState.isMiniMode = !appState.isMiniMode
                isVisible = true
            },
            onExit = {
                hotkeyManager.stop()
                runBlocking {
                    appState.controller.stop()
                }
                exitApplication()
            }
        )

        // Main Window OR Compact Mini-Mode HUD Window
        if (isVisible) {
            if (appState.isMiniMode) {
                Window(
                    onCloseRequest = {
                        if (appState.closeToTray) {
                            isVisible = false
                        } else {
                            hotkeyManager.stop()
                            runBlocking { appState.controller.stop() }
                            exitApplication()
                        }
                    },
                    state = miniWindowState,
                    title = "Nebula Mini",
                    icon = windowIcon,
                    resizable = false,
                    alwaysOnTop = true
                ) {
                    LaunchedEffect(effectiveThemeMode, activeColors) {
                        WindowsWindowStyling.applyWindowTheme(
                            window = window,
                            isDark = effectiveThemeMode != ThemeMode.LIGHT,
                            captionColor = activeColors.background,
                            textColor = activeColors.onBackground,
                            borderColor = activeColors.primary
                        )
                    }
                    MiniModeWidget(
                        state = appState,
                        onExpand = { appState.isMiniMode = false }
                    )
                }
            } else {
                Window(
                    onCloseRequest = {
                        if (appState.closeToTray) {
                            isVisible = false
                        } else {
                            hotkeyManager.stop()
                            runBlocking { appState.controller.stop() }
                            exitApplication()
                        }
                    },
                    state = mainWindowState,
                    title = "Nebula VPN ${DesktopAppState.APP_VERSION}",
                    icon = windowIcon,
                    alwaysOnTop = appState.isAlwaysOnTop
                ) {
                    window.minimumSize = Dimension(940, 640)
                    LaunchedEffect(effectiveThemeMode, activeColors) {
                        WindowsWindowStyling.applyWindowTheme(
                            window = window,
                            isDark = effectiveThemeMode != ThemeMode.LIGHT,
                            captionColor = activeColors.surface,
                            textColor = activeColors.onSurface,
                            borderColor = activeColors.outline
                        )
                    }
                    DesktopApp(
                        state = appState,
                        onRequestExitForUpdate = {
                            hotkeyManager.stop()
                            runBlocking { appState.controller.stop() }
                            exitApplication()
                        }
                    )
                }
            }
        }
    }
}
