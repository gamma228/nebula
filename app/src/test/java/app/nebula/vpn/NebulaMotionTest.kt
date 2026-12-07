package app.nebula.vpn

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import app.nebula.vpn.ui.theme.createNebulaMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NebulaMotionTest {

    @Test
    fun fullModeComputesScaledDurationsAndSpringSpecs() {
        val normal = createNebulaMotion(durationMultiplier = 1.0f, reduceMotion = false, motionMode = "FULL")
        assertFalse(normal.isReduced)
        assertFalse(normal.isOff)
        assertEquals(110, normal.durationPress)
        assertEquals(180, normal.durationSelection)
        assertEquals(2600, normal.durationAmbientPulse)
        assertTrue(normal.snappySpring<Float>() is SpringSpec<Float>)
        assertTrue(normal.gentleSpring<Float>() is SpringSpec<Float>)
        assertTrue(normal.itemFadeSpec() is TweenSpec<Float>)

        val slower = createNebulaMotion(durationMultiplier = 1.5f, reduceMotion = false, motionMode = "FULL")
        assertEquals(165, slower.durationPress)
        assertEquals(270, slower.durationSelection)
        assertEquals(3900, slower.durationAmbientPulse)
    }

    @Test
    fun reducedModeDisablesAmbientPulseAndShortensTransitions() {
        val reduced = createNebulaMotion(durationMultiplier = 1.5f, reduceMotion = false, motionMode = "REDUCED")
        assertTrue(reduced.isReduced)
        assertFalse(reduced.isOff)
        assertEquals(0, reduced.durationAmbientPulse)
        assertTrue(reduced.snappySpring<Float>() is TweenSpec<Float>)
        assertTrue(reduced.gentleSpring<Float>() is TweenSpec<Float>)
    }

    @Test
    fun offAndSystemRemoveAnimationsZeroAllDurationsAndUseSnapSpecs() {
        val off = createNebulaMotion(durationMultiplier = 1.0f, reduceMotion = false, motionMode = "OFF")
        assertTrue(off.isReduced)
        assertTrue(off.isOff)
        assertEquals(0, off.durationPress)
        assertEquals(0, off.durationState)
        assertEquals(0, off.durationAmbientPulse)
        assertTrue(off.snappySpring<Float>() is SnapSpec<Float>)
        assertTrue(off.gentleSpring<Float>() is SnapSpec<Float>)

        val sysOff = createNebulaMotion(
            durationMultiplier = 1.2f,
            reduceMotion = false,
            motionMode = "FULL",
            systemRemoveAnimations = true
        )
        assertTrue(sysOff.isOff)
        assertEquals(0, sysOff.durationAmbientPulse)
    }
}
