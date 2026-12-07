package app.nebula.vpn.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntOffset

/**
 * Unified Nebula motion architecture supporting Full, Reduced, and Off modes,
 * system "Remove animations" setting, speed multipliers, and lite UI fallbacks.
 */
@Immutable
data class NebulaMotion(
    val motionMode: String = "FULL",
    val durationPress: Int = 110,
    val durationSelection: Int = 180,
    val durationCard: Int = 240,
    val durationState: Int = 340,
    val durationAmbientPulse: Int = 2600,
    val easingStandard: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f),
    val easingExpressive: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f),
    val easingEnter: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f),
    val springDampingSnappy: Float = 0.78f,
    val springStiffnessSnappy: Float = 520f,
    val springDampingGentle: Float = 0.85f,
    val springStiffnessGentle: Float = 320f,
    val isReduced: Boolean = false,
    val isOff: Boolean = false
) {
    fun <T> snappySpring(): androidx.compose.animation.core.FiniteAnimationSpec<T> = when {
        isOff -> snap()
        isReduced -> tween(durationMillis = durationSelection.coerceAtMost(140), easing = FastOutSlowInEasing)
        else -> spring(dampingRatio = springDampingSnappy, stiffness = springStiffnessSnappy)
    }

    fun <T> gentleSpring(): FiniteAnimationSpec<T> = when {
        isOff -> snap()
        isReduced -> tween(durationMillis = durationCard.coerceAtMost(180), easing = FastOutSlowInEasing)
        else -> spring(dampingRatio = springDampingGentle, stiffness = springStiffnessGentle)
    }

    fun itemFadeSpec(): FiniteAnimationSpec<Float> =
        nebulaTween(durationMillis = durationCard, reduceMotion = isOff, easing = easingEnter)

    fun itemPlacementSpec(): FiniteAnimationSpec<IntOffset> = when {
        isOff -> snap()
        isReduced -> tween(durationMillis = durationCard.coerceAtMost(160), easing = FastOutSlowInEasing)
        else -> spring(dampingRatio = springDampingSnappy, stiffness = springStiffnessSnappy)
    }
}

fun isSystemRemoveAnimationsEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
        scale == 0f
    } catch (_: Throwable) {
        false
    }
}

fun createNebulaMotion(
    durationMultiplier: Float = 1.0f,
    reduceMotion: Boolean = false,
    motionMode: String = "FULL",
    systemRemoveAnimations: Boolean = false
): NebulaMotion {
    val effectiveMode = when {
        systemRemoveAnimations || motionMode.equals("OFF", ignoreCase = true) -> "OFF"
        reduceMotion || motionMode.equals("REDUCED", ignoreCase = true) -> "REDUCED"
        else -> "FULL"
    }

    if (effectiveMode == "OFF") {
        return NebulaMotion(
            motionMode = "OFF",
            durationPress = 0,
            durationSelection = 0,
            durationCard = 0,
            durationState = 0,
            durationAmbientPulse = 0,
            isReduced = true,
            isOff = true
        )
    }

    if (effectiveMode == "REDUCED") {
        return NebulaMotion(
            motionMode = "REDUCED",
            durationPress = 60,
            durationSelection = 110,
            durationCard = 140,
            durationState = 160,
            durationAmbientPulse = 0, // Ambient infinite pulses off in reduced mode
            isReduced = true,
            isOff = false
        )
    }

    val multiplier = durationMultiplier.coerceIn(0.5f, 1.5f)
    return NebulaMotion(
        motionMode = "FULL",
        durationPress = (110 * multiplier).toInt().coerceAtLeast(50),
        durationSelection = (180 * multiplier).toInt().coerceAtLeast(80),
        durationCard = (240 * multiplier).toInt().coerceAtLeast(100),
        durationState = (340 * multiplier).toInt().coerceAtLeast(140),
        durationAmbientPulse = (2600 * multiplier).toInt().coerceAtLeast(1200),
        isReduced = false,
        isOff = false
    )
}

val LocalNebulaMotion = staticCompositionLocalOf { NebulaMotion() }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalAmbientAnimationsActive = compositionLocalOf { true }

fun <T> nebulaTween(
    durationMillis: Int,
    reduceMotion: Boolean,
    easing: Easing = FastOutSlowInEasing
) = if (reduceMotion || durationMillis <= 0) {
    tween<T>(durationMillis = 0, easing = LinearEasing)
} else {
    tween<T>(durationMillis = durationMillis, easing = easing)
}
