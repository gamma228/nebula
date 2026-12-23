package app.nebula.vpn.desktop.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import java.awt.BasicStroke
import java.awt.GradientPaint
import java.awt.Polygon
import java.awt.RenderingHints
import java.awt.Window
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities

private interface DwmapiNative : Library {
    fun DwmSetWindowAttribute(
        hwnd: WinDef.HWND,
        dwAttribute: Int,
        pvAttribute: Pointer,
        cbAttribute: Int
    ): Int

    companion object {
        val INSTANCE: DwmapiNative? by lazy {
            runCatching { Native.load("dwmapi", DwmapiNative::class.java) }.getOrNull()
        }
    }
}

/**
 * Applies native Windows 10/11 DWM immersive dark mode, caption color, text color, and border
 * styling directly to the native Win32 HWND so Nebula blends seamlessly with Dark/AMOLED/Light
 * themes while keeping native Windows 11 Snap Layouts, shadows, and resize physics.
 */
object WindowsWindowStyling {
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_OLD = 19
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_BORDER_COLOR = 34
    private const val DWMWA_CAPTION_COLOR = 35
    private const val DWMWA_TEXT_COLOR = 36

    private fun composeColorToWin32ColorRef(color: Color): Int {
        val argb = color.toArgb()
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        // Win32 COLORREF is 0x00BBGGRR
        return (b shl 16) or (g shl 8) or r
    }

    private data class AppliedStyleKey(
        val hwnd: Long,
        val isDark: Boolean,
        val captionRef: Int,
        val textRef: Int,
        val borderRef: Int
    )

    @Volatile
    private var lastApplied: AppliedStyleKey? = null

    fun applyWindowTheme(
        window: Window,
        isDark: Boolean,
        captionColor: Color,
        textColor: Color,
        borderColor: Color
    ) {
        if (!System.getProperty("os.name", "").contains("Windows", ignoreCase = true)) return
        val dwm = DwmapiNative.INSTANCE ?: return
        val captionColorRef = composeColorToWin32ColorRef(captionColor)
        val textColorRef = composeColorToWin32ColorRef(textColor)
        val borderColorRef = composeColorToWin32ColorRef(borderColor)

        val applyAction = {
            runCatching {
                if (!window.isDisplayable) return@runCatching
                val ptr = Native.getComponentPointer(window) ?: return@runCatching
                val key = AppliedStyleKey(
                    hwnd = Pointer.nativeValue(ptr),
                    isDark = isDark,
                    captionRef = captionColorRef,
                    textRef = textColorRef,
                    borderRef = borderColorRef
                )
                if (lastApplied == key) return@runCatching
                lastApplied = key

                val hwnd = WinDef.HWND(ptr)
                val darkRef = IntByReference(if (isDark) 1 else 0)
                // Windows 10 20H1+ & Windows 11 use attribute 20; only fall back to legacy 19 if 20 fails.
                val hrDark = dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, darkRef.pointer, 4)
                if (hrDark != 0) {
                    dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_OLD, darkRef.pointer, 4)
                }

                val captionRef = IntByReference(captionColorRef)
                dwm.DwmSetWindowAttribute(hwnd, DWMWA_CAPTION_COLOR, captionRef.pointer, 4)

                val textRef = IntByReference(textColorRef)
                dwm.DwmSetWindowAttribute(hwnd, DWMWA_TEXT_COLOR, textRef.pointer, 4)

                val borderRef = IntByReference(borderColorRef)
                dwm.DwmSetWindowAttribute(hwnd, DWMWA_BORDER_COLOR, borderRef.pointer, 4)
            }
        }

        if (SwingUtilities.isEventDispatchThread()) {
            applyAction()
        } else {
            SwingUtilities.invokeLater { applyAction() }
        }
    }

    /**
     * Renders a crisp 128x128 Nebula Shield icon for the Windows taskbar & window chrome
     * (replaces the default Java coffee-cup window icon).
     */
    fun renderNebulaWindowIcon(primaryColor: Color = Color(0xFF00D084), secondaryColor: Color = Color(0xFF06B6D4)): ImageBitmap {
        val size = 128
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        val pArgb = primaryColor.toArgb()
        val sArgb = secondaryColor.toArgb()
        val c1 = java.awt.Color((pArgb ushr 16) and 0xFF, (pArgb ushr 8) and 0xFF, pArgb and 0xFF)
        val c2 = java.awt.Color((sArgb ushr 16) and 0xFF, (sArgb ushr 8) and 0xFF, sArgb and 0xFF)

        // Rounded dark obsidian background tile
        g.color = java.awt.Color(12, 18, 32)
        g.fillRoundRect(6, 6, size - 12, size - 12, 30, 30)

        // Outer glowing shield
        val shield = Polygon(
            intArrayOf(64, 102, 98, 64, 30, 26),
            intArrayOf(18, 34, 72, 110, 72, 34),
            6
        )
        g.paint = GradientPaint(24f, 18f, c1, 104f, 110f, c2)
        g.fillPolygon(shield)

        g.color = java.awt.Color(255, 255, 255, 70)
        g.stroke = BasicStroke(3f)
        g.drawPolygon(shield)

        // Inner cosmic core ring + star center
        g.color = java.awt.Color(10, 15, 28)
        g.fillOval(42, 42, 44, 44)
        g.paint = GradientPaint(46f, 46f, c1, 82f, 82f, c2)
        g.stroke = BasicStroke(4f)
        g.drawOval(46, 46, 36, 36)
        g.color = java.awt.Color.WHITE
        g.fillOval(56, 56, 16, 16)

        g.dispose()
        return img.toComposeImageBitmap()
    }
}
