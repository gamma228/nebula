package app.nebula.vpn.desktop.tray

import androidx.compose.runtime.Composable
import app.nebula.vpn.core.windows.ProtectionState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.rememberTrayState
import app.nebula.vpn.core.builder.AutoSelectMode
import app.nebula.vpn.core.model.ConnectionState
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Polygon
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.image.BufferedImage

/**
 * Windows AWT PopupMenu uses legacy Win32 GDI font rendering which cannot display
 * color emoji / regional indicator flags, rendering them as ugly tofu boxes ("□□□□").
 * This sanitizer decodes ISO-3166 flag pairs (e.g. 🇳🇱 -> [NL], 🇩🇪 -> [DE]) and strips
 * non-GDI emoji/symbol code points while preserving Latin, Cyrillic, CJK, and punctuation.
 */
object TrayTextSanitizer {
    private const val REGIONAL_INDICATOR_START = 0x1F1E6
    private const val REGIONAL_INDICATOR_END = 0x1F1FF

    fun sanitizeForWin32Menu(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        var i = 0
        val len = raw.length
        while (i < len) {
            val cp = raw.codePointAt(i)
            val charCount = Character.charCount(cp)

            // Convert ISO-3166 regional indicator flag pairs (e.g. 🇳🇱 -> [NL])
            if (cp in REGIONAL_INDICATOR_START..REGIONAL_INDICATOR_END && i + charCount < len) {
                val nextCp = raw.codePointAt(i + charCount)
                if (nextCp in REGIONAL_INDICATOR_START..REGIONAL_INDICATOR_END) {
                    val c1 = ('A'.code + (cp - REGIONAL_INDICATOR_START)).toChar()
                    val c2 = ('A'.code + (nextCp - REGIONAL_INDICATOR_START)).toChar()
                    if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                    sb.append('[').append(c1).append(c2).append("] ")
                    i += charCount + Character.charCount(nextCp)
                    continue
                }
            }

            val isUnsupportedWin32GdiGlyph =
                cp >= 0x10000 || // Supplementary planes (all color emojis, flags, symbols)
                    cp == 0x200D || // Zero-width joiner
                    cp == 0x20E3 || // Combining enclosing keycap
                    cp in 0xFE00..0xFE0F || // Variation selectors
                    cp in 0x2600..0x27BF || // Miscellaneous symbols & dingbats (⚡, ✅, ✨, etc.)
                    cp in 0x2B00..0x2BFF || // Misc symbols and arrows
                    cp in 0x2300..0x23FF || // Misc technical (⏩, ⏱, etc.)
                    cp == 0x200B || cp == 0xFEFF // Zero-width spaces / BOM

            if (!isUnsupportedWin32GdiGlyph) {
                sb.appendCodePoint(cp)
            } else if (sb.isNotEmpty() && sb.last() != ' ') {
                sb.append(' ')
            }
            i += charCount
        }
        return sb.toString()
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }
}

private fun renderShieldTrayIcon(connState: ConnectionState): BufferedImage {
    val size = 32
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

    val (fillColor, accentColor) = when (connState) {
        is ConnectionState.Connected -> Color(0, 208, 132) to Color(6, 182, 212)
        is ConnectionState.Connecting, is ConnectionState.Disconnecting -> Color(245, 158, 11) to Color(251, 191, 36)
        is ConnectionState.Failed -> Color(239, 68, 68) to Color(248, 113, 113)
        else -> Color(100, 116, 139) to Color(148, 163, 184)
    }

    // Crisp shield polygon
    val shield = Polygon(
        intArrayOf(16, 28, 27, 16, 5, 4),
        intArrayOf(2, 7, 17, 30, 17, 7),
        6
    )
    g.color = fillColor
    g.fillPolygon(shield)

    g.color = accentColor
    g.stroke = BasicStroke(2.2f)
    g.drawPolygon(shield)

    // Center status core dot
    g.color = Color(9, 13, 22)
    g.fillOval(11, 11, 10, 10)
    g.color = Color.WHITE
    g.fillOval(13, 13, 6, 6)

    g.dispose()
    return img
}

@Composable
fun ApplicationScope.DesktopTray(
    state: DesktopAppState,
    isVisible: Boolean,
    onToggleWindow: () -> Unit,
    onToggleMiniMode: () -> Unit,
    onExit: () -> Unit
) {
    val trayState = rememberTrayState()
    val connState by state.connectionState.collectAsState()
    val protection by state.controller.protectionState.collectAsState()
    val locked = protection != ProtectionState.OFF && connState is ConnectionState.Failed
    val selectedProfile by state.selectedProfile.collectAsState()
    val profiles by state.profiles.collectAsState()
    val lang = state.currentLanguage

    val trayPainter = remember(connState) {
        BitmapPainter(renderShieldTrayIcon(connState).toComposeImageBitmap())
    }

    val statusText = if (protection == ProtectionState.ERROR) DesktopStrings.get("status_failed", lang)
        else if (locked) DesktopStrings.get("guard_blocked", lang) else when (connState) {
        is ConnectionState.Connected -> DesktopStrings.get("status_connected", lang)
        is ConnectionState.Connecting -> DesktopStrings.get("status_connecting", lang)
        is ConnectionState.Disconnecting -> DesktopStrings.get("status_disconnecting", lang)
        is ConnectionState.Failed -> DesktopStrings.get("status_failed", lang)
        else -> DesktopStrings.get("status_disconnected", lang)
    }

    val tooltipText = buildString {
        append("Nebula VPN: ")
        append(statusText)
        selectedProfile?.let { prof ->
            val cleanName = TrayTextSanitizer.sanitizeForWin32Menu(prof.name)
            if (cleanName.isNotEmpty()) {
                append(" - ")
                append(cleanName)
            }
        }
    }

    Tray(
        icon = trayPainter,
        state = trayState,
        tooltip = tooltipText,
        onAction = onToggleWindow,
        menu = {
            Item(
                text = if (connState.isConnected) {
                    DesktopStrings.get("btn_disconnect", lang)
                } else {
                    DesktopStrings.get("btn_connect", lang)
                },
                onClick = { state.toggleConnect() }
            )
            if (locked) Item(
                text = DesktopStrings.get("guard_restore", lang),
                onClick = { state.disconnect() }
            )
            Separator()

            // Quick server switch items (up to 8, sanitized so Win32 never shows "□□□□")
            if (profiles.isNotEmpty()) {
                profiles.take(8).forEach { profile ->
                    val isCurrent = profile.id == selectedProfile?.id
                    val cleanName = TrayTextSanitizer.sanitizeForWin32Menu(profile.name)
                        .ifBlank { "${profile.protocol.name} (${profile.server})" }
                    val pingPart = profile.lastPingMs?.takeIf { it > 0L }?.let { "  (${it} ms)" } ?: ""
                    val prefix = if (isCurrent) "* " else "   "
                    Item(
                        text = "$prefix$cleanName$pingPart",
                        onClick = { state.selectProfile(profile) }
                    )
                }
                Separator()
            }

            // Localized Mode switcher
            val modeLabel = if (state.connectionMode == "TUN") {
                DesktopStrings.get("mode_tun_short", lang)
            } else {
                DesktopStrings.get("mode_proxy_short", lang)
            }
            Item(
                text = "${DesktopStrings.get("tray_mode", lang)}: $modeLabel",
                onClick = {
                    state.selectConnectionMode(if (state.connectionMode == "TUN") "SYSTEM_PROXY" else "TUN")
                }
            )

            // Localized Auto-Select Strategy cycler
            val pinned = state.killSwitchEnabled && state.connectionMode == "TUN"
            val strategyLabel = when (if (pinned) AutoSelectMode.SINGLE else state.autoSelectMode) {
                AutoSelectMode.SINGLE -> DesktopStrings.get("strategy_single", lang)
                AutoSelectMode.URL_TEST -> DesktopStrings.get("strategy_auto", lang)
                AutoSelectMode.FALLBACK -> DesktopStrings.get("strategy_failover", lang)
            }
            Item(
                enabled = !pinned,
                text = "${DesktopStrings.get("tray_strategy", lang)}: $strategyLabel",
                onClick = {
                    state.autoSelectMode = when (state.autoSelectMode) {
                        AutoSelectMode.SINGLE -> AutoSelectMode.URL_TEST
                        AutoSelectMode.URL_TEST -> AutoSelectMode.FALLBACK
                        AutoSelectMode.FALLBACK -> AutoSelectMode.SINGLE
                    }
                    state.persistSettings(reloadTunnel = true)
                }
            )

            Item(
                text = "${DesktopStrings.get("tray_copy_proxy", lang)} (127.0.0.1:${state.mixedInboundPort})",
                onClick = {
                    runCatching {
                        Toolkit.getDefaultToolkit().systemClipboard.setContents(
                            StringSelection("http://127.0.0.1:${state.mixedInboundPort}"),
                            null
                        )
                    }
                }
            )

            if (state.subscriptions.value.isNotEmpty()) {
                Item(
                    text = DesktopStrings.get("refresh_subs", lang),
                    onClick = { state.refreshAllSubscriptions() }
                )
            }

            Separator()

            Item(
                text = if (state.isMiniMode) {
                    DesktopStrings.get("tray_full_mode", lang)
                } else {
                    DesktopStrings.get("tray_mini_mode", lang)
                },
                onClick = onToggleMiniMode
            )

            Item(
                text = if (isVisible) DesktopStrings.get("tray_hide", lang) else DesktopStrings.get("tray_show", lang),
                onClick = onToggleWindow
            )

            Item(
                text = DesktopStrings.get("repair_network_btn", lang),
                onClick = { state.runEmergencyNetworkRepair() }
            )

            Separator()

            Item(
                text = DesktopStrings.get("tray_quit", lang),
                onClick = onExit
            )
        }
    )
}
