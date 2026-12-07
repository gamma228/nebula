package app.nebula.vpn.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import app.nebula.vpn.desktop.hotkey.GlobalHotkeyManager
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.tray.DesktopTray
import app.nebula.vpn.desktop.ui.DesktopApp
import app.nebula.vpn.desktop.ui.components.MiniModeWidget
import kotlinx.coroutines.runBlocking
import java.awt.Dimension
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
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
    val appState = DesktopAppState()

    // 1. Single Instance Guard
    var restoreWindowTrigger: (() -> Unit)? = null
    val singleInstanceGuard = SingleInstanceGuard {
        restoreWindowTrigger?.invoke()
    }

    if (!singleInstanceGuard.acquireOrSignal()) {
        println("Nebula is already running. Signaled existing instance to restore window.")
        exitProcess(0)
    }

    // 2. Register JVM shutdown hook for crash/exit safety
    Runtime.getRuntime().addShutdownHook(Thread({
        singleInstanceGuard.release()
        runBlocking {
            appState.controller.stop()
        }
    }, "Nebula-ShutdownHook"))

    // 3. Check for deep link argument
    val supportedSchemes = listOf(
        "vless://", "vmess://", "trojan://", "ss://",
        "hysteria2://", "hy2://", "tuic://", "wireguard://", "wg://", "socks5://", "socks://"
    )
    val deepLinkArg = args.firstOrNull { arg ->
        supportedSchemes.any { arg.startsWith(it, ignoreCase = true) }
    }
    if (deepLinkArg != null) {
        appState.importLinkOrSubscription(deepLinkArg) { _, _ -> }
    }

    application {
        var isVisible by remember { mutableStateOf(!isMinimizedStartup) }
        val mainWindowState = remember { WindowState(width = 1100.dp, height = 720.dp) }
        val miniWindowState = remember { WindowState(width = 340.dp, height = 186.dp) }

        restoreWindowTrigger = {
            isVisible = true
            mainWindowState.isMinimized = false
            miniWindowState.isMinimized = false
        }

        // Global Windows Hotkeys: Ctrl+Shift+V (Toggle VPN), Ctrl+Shift+N (Show/Hide Window)
        val hotkeyManager = remember {
            GlobalHotkeyManager(
                onToggleConnect = { appState.toggleConnect() },
                onToggleWindow = {
                    isVisible = !isVisible
                    if (isVisible) {
                        mainWindowState.isMinimized = false
                        miniWindowState.isMinimized = false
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
                singleInstanceGuard.release()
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
                            singleInstanceGuard.release()
                            exitApplication()
                        }
                    },
                    state = miniWindowState,
                    title = "Nebula Mini",
                    resizable = false,
                    alwaysOnTop = true
                ) {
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
                            singleInstanceGuard.release()
                            exitApplication()
                        }
                    },
                    state = mainWindowState,
                    title = "Nebula VPN 2.0.0",
                    alwaysOnTop = appState.isAlwaysOnTop
                ) {
                    window.minimumSize = Dimension(920, 620)
                    DesktopApp(appState)
                }
            }
        }
    }
}
