package app.nebula.vpn.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.sharp.AltRoute
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.sharp.Build
import androidx.compose.material.icons.sharp.CheckCircle
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.Dns
import androidx.compose.material.icons.sharp.Home
import androidx.compose.material.icons.sharp.Lock
import androidx.compose.material.icons.sharp.Palette
import androidx.compose.material.icons.sharp.PowerSettingsNew
import androidx.compose.material.icons.sharp.Refresh
import androidx.compose.material.icons.sharp.Search
import androidx.compose.material.icons.sharp.Settings
import androidx.compose.material.icons.sharp.Shield
import androidx.compose.material.icons.sharp.Speed
import androidx.compose.material.icons.sharp.Star
import androidx.compose.material.icons.sharp.StarBorder
import androidx.compose.material.icons.sharp.Warning
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.vpn.core.model.IconStyle

enum class NebulaIconRole {
    HOME,
    SERVERS,
    ROUTING,
    TOOLS,
    SETTINGS,
    SHIELD,
    LOCK,
    POWER,
    REFRESH,
    SEARCH,
    SPEED,
    PALETTE,
    CHECK,
    WARNING,
    ERROR,
    CLOSE,
    BACK,
    STAR_ON,
    STAR_OFF,
    MORE,
    QR,
    LANGUAGE
}

@Immutable
data class NebulaIconTokens(
    val style: IconStyle = IconStyle.ROUNDED,
    val scale: Float = 1.0f,
    val small: Dp = 16.dp,
    val medium: Dp = 20.dp,
    val large: Dp = 24.dp,
    val hero: Dp = 36.dp
) {
    fun resolve(role: NebulaIconRole, active: Boolean = true): ImageVector {
        val s = style
        return when (role) {
            NebulaIconRole.HOME -> when {
                !active || s == IconStyle.OUTLINED -> Icons.Outlined.Home
                s == IconStyle.SHARP -> Icons.Sharp.Home
                s == IconStyle.FILLED -> Icons.Filled.Home
                else -> Icons.Rounded.Home
            }
            NebulaIconRole.SERVERS -> when {
                !active || s == IconStyle.OUTLINED -> Icons.Outlined.Dns
                s == IconStyle.SHARP -> Icons.Sharp.Dns
                s == IconStyle.FILLED -> Icons.Filled.Dns
                else -> Icons.Rounded.Dns
            }
            NebulaIconRole.ROUTING -> when {
                !active || s == IconStyle.OUTLINED -> Icons.AutoMirrored.Outlined.AltRoute
                s == IconStyle.SHARP -> Icons.AutoMirrored.Sharp.AltRoute
                s == IconStyle.FILLED -> Icons.AutoMirrored.Filled.AltRoute
                else -> Icons.AutoMirrored.Rounded.AltRoute
            }
            NebulaIconRole.TOOLS -> when {
                !active || s == IconStyle.OUTLINED -> Icons.Outlined.Build
                s == IconStyle.SHARP -> Icons.Sharp.Build
                s == IconStyle.FILLED -> Icons.Filled.Build
                else -> Icons.Rounded.Build
            }
            NebulaIconRole.SETTINGS -> when {
                !active || s == IconStyle.OUTLINED -> Icons.Outlined.Settings
                s == IconStyle.SHARP -> Icons.Sharp.Settings
                s == IconStyle.FILLED -> Icons.Filled.Settings
                else -> Icons.Rounded.Settings
            }
            NebulaIconRole.SHIELD -> when (s) {
                IconStyle.OUTLINED -> Icons.Outlined.Shield
                IconStyle.SHARP -> Icons.Sharp.Shield
                IconStyle.FILLED -> Icons.Filled.Shield
                IconStyle.ROUNDED -> Icons.Rounded.Shield
            }
            NebulaIconRole.LOCK -> when (s) {
                IconStyle.OUTLINED -> Icons.Outlined.Lock
                IconStyle.SHARP -> Icons.Sharp.Lock
                IconStyle.FILLED -> Icons.Filled.Lock
                IconStyle.ROUNDED -> Icons.Rounded.Lock
            }
            NebulaIconRole.POWER -> when (s) {
                IconStyle.SHARP -> Icons.Sharp.PowerSettingsNew
                IconStyle.FILLED -> Icons.Filled.PowerSettingsNew
                else -> Icons.Rounded.PowerSettingsNew
            }
            NebulaIconRole.REFRESH -> when (s) {
                IconStyle.SHARP -> Icons.Sharp.Refresh
                IconStyle.FILLED -> Icons.Filled.Refresh
                else -> Icons.Rounded.Refresh
            }
            NebulaIconRole.SEARCH -> when (s) {
                IconStyle.SHARP -> Icons.Sharp.Search
                IconStyle.FILLED -> Icons.Filled.Search
                else -> Icons.Rounded.Search
            }
            NebulaIconRole.SPEED -> when (s) {
                IconStyle.OUTLINED -> Icons.Outlined.Speed
                IconStyle.SHARP -> Icons.Sharp.Speed
                IconStyle.FILLED -> Icons.Filled.Speed
                IconStyle.ROUNDED -> Icons.Rounded.Speed
            }
            NebulaIconRole.PALETTE -> when (s) {
                IconStyle.OUTLINED -> Icons.Outlined.Palette
                IconStyle.SHARP -> Icons.Sharp.Palette
                IconStyle.FILLED -> Icons.Filled.Palette
                IconStyle.ROUNDED -> Icons.Rounded.Palette
            }
            NebulaIconRole.CHECK -> when (s) {
                IconStyle.OUTLINED -> Icons.Outlined.CheckCircle
                IconStyle.SHARP -> Icons.Sharp.CheckCircle
                IconStyle.FILLED -> Icons.Filled.CheckCircle
                IconStyle.ROUNDED -> Icons.Rounded.CheckCircle
            }
            NebulaIconRole.WARNING -> when (s) {
                IconStyle.SHARP -> Icons.Sharp.Warning
                IconStyle.FILLED -> Icons.Filled.Warning
                else -> Icons.Rounded.Warning
            }
            NebulaIconRole.ERROR -> Icons.Filled.ErrorOutline
            NebulaIconRole.CLOSE -> when (s) {
                IconStyle.OUTLINED -> Icons.Outlined.Close
                IconStyle.SHARP -> Icons.Sharp.Close
                IconStyle.FILLED -> Icons.Filled.Close
                IconStyle.ROUNDED -> Icons.Rounded.Close
            }
            NebulaIconRole.BACK -> when (s) {
                IconStyle.OUTLINED -> Icons.AutoMirrored.Outlined.ArrowBack
                IconStyle.SHARP -> Icons.AutoMirrored.Sharp.ArrowBack
                IconStyle.FILLED -> Icons.AutoMirrored.Filled.ArrowBack
                IconStyle.ROUNDED -> Icons.AutoMirrored.Rounded.ArrowBack
            }
            NebulaIconRole.STAR_ON -> when (s) {
                IconStyle.SHARP -> Icons.Sharp.Star
                IconStyle.FILLED -> Icons.Filled.Star
                else -> Icons.Rounded.Star
            }
            NebulaIconRole.STAR_OFF -> when (s) {
                IconStyle.SHARP -> Icons.Sharp.StarBorder
                IconStyle.FILLED -> Icons.Filled.StarBorder
                else -> Icons.Rounded.StarBorder
            }
            NebulaIconRole.MORE -> Icons.Filled.MoreVert
            NebulaIconRole.QR -> Icons.Filled.QrCodeScanner
            NebulaIconRole.LANGUAGE -> Icons.Filled.Language
        }
    }
}

fun createNebulaIcons(style: IconStyle = IconStyle.ROUNDED, scale: Float = 1.0f): NebulaIconTokens {
    val s = scale.coerceIn(0.85f, 1.25f)
    return NebulaIconTokens(
        style = style,
        scale = s,
        small = (16f * s).dp,
        medium = (20f * s).dp,
        large = (24f * s).dp,
        hero = (36f * s).dp
    )
}

val LocalNebulaIcons = staticCompositionLocalOf { NebulaIconTokens() }
