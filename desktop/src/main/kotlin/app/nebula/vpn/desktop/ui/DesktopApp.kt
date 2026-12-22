package app.nebula.vpn.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.state.NavScreen
import app.nebula.vpn.desktop.theme.DesktopTheme
import app.nebula.vpn.desktop.ui.components.DesktopUpdateBanner
import app.nebula.vpn.desktop.ui.components.DesktopUpdateDialog
import app.nebula.vpn.desktop.ui.screens.HomeScreen
import app.nebula.vpn.desktop.ui.screens.RoutingScreen
import app.nebula.vpn.desktop.ui.screens.ServersScreen
import app.nebula.vpn.desktop.ui.screens.SettingsScreen
import app.nebula.vpn.desktop.ui.screens.ToolsScreen

@Composable
fun DesktopApp(
    state: DesktopAppState,
    onRequestExitForUpdate: () -> Unit = {}
) {
    val wallpaper = state.wallpaperBitmap
    DesktopTheme(
        mode = state.currentThemeMode,
        preset = state.currentThemePreset,
        customAccentHex = state.customAccentHex,
        surfaceStyle = state.surfaceStyle,
        hasWallpaper = wallpaper != null
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (wallpaper != null) {
                    Image(
                        bitmap = wallpaper,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = state.backgroundDimAlpha))
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (wallpaper != null) Color.Transparent else MaterialTheme.colorScheme.background)
                ) {
                    Sidebar(state)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(
                                if (wallpaper != null) MaterialTheme.colorScheme.background.copy(alpha = 0.30f)
                                else Color.Transparent
                            )
                    ) {
                        DesktopUpdateBanner(state)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            AnimatedContent(
                                targetState = state.currentScreen,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(140)) togetherWith fadeOut(animationSpec = tween(100))
                                }
                            ) { screen ->
                                when (screen) {
                                    NavScreen.HOME -> HomeScreen(state)
                                    NavScreen.SERVERS -> ServersScreen(state)
                                    NavScreen.ROUTING -> RoutingScreen(state)
                                    NavScreen.TOOLS -> ToolsScreen(state)
                                    NavScreen.SETTINGS -> SettingsScreen(state)
                                }
                            }
                        }
                    }
                }

                DesktopUpdateDialog(
                    state = state,
                    onRequestExit = onRequestExitForUpdate
                )
            }
        }
    }
}
