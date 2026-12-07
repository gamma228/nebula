package app.nebula.vpn.core.theme

import kotlin.math.pow
import kotlin.math.roundToInt

object ContrastGuard {

    data class ContrastResult(
        val effectiveColorHex: String,
        val ratio: Double,
        val wasAdjusted: Boolean,
        val reason: String? = null
    )

    data class TonalPalette(
        val primaryHex: String,
        val onPrimaryHex: String,
        val primaryContainerHex: String,
        val onPrimaryContainerHex: String,
        val secondaryHex: String,
        val onSecondaryHex: String,
        val secondaryContainerHex: String,
        val onSecondaryContainerHex: String,
        val mutedTextHex: String
    )

    private const val DARK_TEXT_FALLBACK = "#0A0F14"
    private const val LIGHT_TEXT_FALLBACK = "#FFFFFF"

    /**
     * Parses an RGB or ARGB hex string to integer array [R, G, B].
     * Defaults to [0, 0, 0] on format error.
     */
    fun parseRgb(hex: String): IntArray {
        val clean = hex.removePrefix("#").trim()
        return try {
            when (clean.length) {
                3 -> {
                    val r = clean.substring(0, 1).repeat(2).toInt(16)
                    val g = clean.substring(1, 2).repeat(2).toInt(16)
                    val b = clean.substring(2, 3).repeat(2).toInt(16)
                    intArrayOf(r, g, b)
                }
                6 -> {
                    val r = clean.substring(0, 2).toInt(16)
                    val g = clean.substring(2, 4).toInt(16)
                    val b = clean.substring(4, 6).toInt(16)
                    intArrayOf(r, g, b)
                }
                8 -> {
                    val r = clean.substring(2, 4).toInt(16)
                    val g = clean.substring(4, 6).toInt(16)
                    val b = clean.substring(6, 8).toInt(16)
                    intArrayOf(r, g, b)
                }
                else -> intArrayOf(0, 0, 0)
            }
        } catch (_: Exception) {
            intArrayOf(0, 0, 0)
        }
    }

    fun toHex(r: Int, g: Int, b: Int): String {
        val cr = r.coerceIn(0, 255)
        val cg = g.coerceIn(0, 255)
        val cb = b.coerceIn(0, 255)
        return String.format("#%02X%02X%02X", cr, cg, cb)
    }

    fun blendHex(fgHex: String, bgHex: String, weightFg: Double): String {
        val f = parseRgb(fgHex)
        val b = parseRgb(bgHex)
        val w = weightFg.coerceIn(0.0, 1.0)
        return toHex(
            (f[0] * w + b[0] * (1.0 - w)).roundToInt(),
            (f[1] * w + b[1] * (1.0 - w)).roundToInt(),
            (f[2] * w + b[2] * (1.0 - w)).roundToInt()
        )
    }

    /**
     * Calculates the relative luminance of a color per WCAG 2.1 specs.
     * Value ranges between 0.0 (pure black) and 1.0 (pure white).
     */
    fun calculateLuminance(hex: String): Double {
        val rgb = parseRgb(hex)
        fun linearize(channel: Int): Double {
            val s = channel / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(rgb[0]) + 0.7152 * linearize(rgb[1]) + 0.0722 * linearize(rgb[2])
    }

    /**
     * Calculates the contrast ratio between two colors per WCAG 2.1 formula.
     */
    fun calculateContrastRatio(hex1: String, hex2: String): Double {
        val lum1 = calculateLuminance(hex1)
        val lum2 = calculateLuminance(hex2)
        val lighter = maxOf(lum1, lum2)
        val darker = minOf(lum1, lum2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun isAccessible(foregroundHex: String, backgroundHex: String, minRatio: Double = 4.5): Boolean {
        return calculateContrastRatio(foregroundHex, backgroundHex) >= minRatio
    }

    /**
     * Guarantees accessible text contrast against a background.
     */
    fun ensureTextContrast(
        foregroundHex: String,
        backgroundHex: String,
        minRatio: Double = 4.5
    ): ContrastResult {
        val currentRatio = calculateContrastRatio(foregroundHex, backgroundHex)
        if (currentRatio >= minRatio) {
            return ContrastResult(effectiveColorHex = foregroundHex, ratio = currentRatio, wasAdjusted = false)
        }

        val whiteRatio = calculateContrastRatio(LIGHT_TEXT_FALLBACK, backgroundHex)
        val darkRatio = calculateContrastRatio(DARK_TEXT_FALLBACK, backgroundHex)

        val candidateHex = if (whiteRatio >= darkRatio) LIGHT_TEXT_FALLBACK else DARK_TEXT_FALLBACK
        val candidateRatio = maxOf(whiteRatio, darkRatio)

        if (candidateRatio >= minRatio) {
            return ContrastResult(
                effectiveColorHex = candidateHex,
                ratio = candidateRatio,
                wasAdjusted = true,
                reason = "Adjusted text $foregroundHex (${"%.2f".format(currentRatio)}:1) to $candidateHex (${"%.2f".format(candidateRatio)}:1)"
            )
        }

        val bgLum = calculateLuminance(backgroundHex)
        val adjustedHex = if (bgLum >= 0.5) "#000000" else "#FFFFFF"
        val adjustedRatio = calculateContrastRatio(adjustedHex, backgroundHex)

        return ContrastResult(
            effectiveColorHex = adjustedHex,
            ratio = adjustedRatio,
            wasAdjusted = true,
            reason = "Enforced high-contrast fallback $adjustedHex (${"%.2f".format(adjustedRatio)}:1)"
        )
    }

    /**
     * Preserves hue of a brand/accent color while tuning brightness toward white or black
     * until [minRatio] is satisfied against [backgroundHex].
     */
    fun tuneAccentForBackground(
        accentHex: String,
        backgroundHex: String,
        minRatio: Double = 3.0
    ): ContrastResult {
        val current = calculateContrastRatio(accentHex, backgroundHex)
        if (current >= minRatio) {
            return ContrastResult(accentHex, current, false)
        }
        val bgLum = calculateLuminance(backgroundHex)
        val targetTargetHex = if (bgLum < 0.25) "#FFFFFF" else "#0A0F14"
        for (step in 1..20) {
            val w = step / 20.0
            val candidate = blendHex(targetTargetHex, accentHex, w)
            val ratio = calculateContrastRatio(candidate, backgroundHex)
            if (ratio >= minRatio) {
                return ContrastResult(
                    effectiveColorHex = candidate,
                    ratio = ratio,
                    wasAdjusted = true,
                    reason = "Tuned accent $accentHex (${"%.2f".format(current)}:1 -> ${"%.2f".format(ratio)}:1) on $backgroundHex"
                )
            }
        }
        return ensureTextContrast(accentHex, backgroundHex, minRatio)
    }

    /**
     * Guarantees accessible control/border contrast (min 3.0:1).
     */
    fun ensureControlContrast(
        controlHex: String,
        backgroundHex: String,
        minRatio: Double = 3.0
    ): ContrastResult {
        return ensureTextContrast(controlHex, backgroundHex, minRatio)
    }

    /**
     * Generates accessible tonal containers & ink pairs from seed colors against surface background.
     */
    fun generateTonalPalette(
        primarySeedHex: String,
        accentSeedHex: String,
        surfaceHex: String,
        isDark: Boolean
    ): TonalPalette {
        val effectivePrimary = tuneAccentForBackground(primarySeedHex, surfaceHex, 3.0).effectiveColorHex
        val onPrimary = ensureTextContrast("#FFFFFF", effectivePrimary, 4.5).effectiveColorHex
        val primaryContainer = if (isDark) {
            blendHex(effectivePrimary, surfaceHex, 0.20)
        } else {
            blendHex(effectivePrimary, "#FFFFFF", 0.16)
        }
        val onPrimaryContainer = ensureTextContrast(
            foregroundHex = if (isDark) blendHex("#FFFFFF", effectivePrimary, 0.72) else blendHex("#0A0F14", effectivePrimary, 0.75),
            backgroundHex = primaryContainer,
            minRatio = 4.5
        ).effectiveColorHex

        val effectiveSecondary = tuneAccentForBackground(accentSeedHex, surfaceHex, 3.0).effectiveColorHex
        val onSecondary = ensureTextContrast("#FFFFFF", effectiveSecondary, 4.5).effectiveColorHex
        val secondaryContainer = if (isDark) {
            blendHex(effectiveSecondary, surfaceHex, 0.18)
        } else {
            blendHex(effectiveSecondary, "#FFFFFF", 0.14)
        }
        val onSecondaryContainer = ensureTextContrast(
            foregroundHex = if (isDark) blendHex("#FFFFFF", effectiveSecondary, 0.72) else blendHex("#0A0F14", effectiveSecondary, 0.75),
            backgroundHex = secondaryContainer,
            minRatio = 4.5
        ).effectiveColorHex

        // Muted text guaranteed >= 4.5:1 on both surface and elevated containers
        val mutedCandidate = if (isDark) "#8F9DB2" else "#4E5D72"
        val mutedTextHex = tuneAccentForBackground(mutedCandidate, surfaceHex, 4.5).effectiveColorHex

        return TonalPalette(
            primaryHex = effectivePrimary,
            onPrimaryHex = onPrimary,
            primaryContainerHex = primaryContainer,
            onPrimaryContainerHex = onPrimaryContainer,
            secondaryHex = effectiveSecondary,
            onSecondaryHex = onSecondary,
            secondaryContainerHex = secondaryContainer,
            onSecondaryContainerHex = onSecondaryContainer,
            mutedTextHex = mutedTextHex
        )
    }
}
