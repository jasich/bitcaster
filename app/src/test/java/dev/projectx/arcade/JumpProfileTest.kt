package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class JumpProfileTest {
    private val options = ActiveOptions(enabled = true, jumpSensitivity = 10, stepSensitivity = 8)

    private fun hold(push: Float, air: Int, profile: JumpProfile? = null, mode: JumpHold = JumpHold.MOTION): Int {
        val detector = MovementDetector(options.copy(hold = mode)).also { it.profile = profile }
        return (0..1600 step 20).count { t ->
            val force = when {
                t < 400 -> 9.81f
                t < 500 -> push
                t < 500 + air -> 4f
                else -> 9.81f
            }
            detector.sample(t.toLong(), force).jumping
        } * 20
    }

    @Test fun forcefulTakeoffSurvivesShortDipAndWeakLiftDoesNotMaxOut() {
        assertEquals(700, hold(25f, 60))
        assertEquals(100, hold(15f, 220))
    }

    @Test fun personalCalibrationCanLearnEitherOrderingWithoutChangingFixedModes() {
        val normal = JumpProfile.learn(.48f, .54f, 1.48f, 1.55f)!!
        val reversed = JumpProfile.learn(1.48f, 1.55f, .48f, .54f)!!
        assertEquals(100, hold(15f, 220, normal))
        assertEquals(700, hold(25f, 60, normal))
        assertEquals(100, hold(25f, 220, reversed))
        assertEquals(700, hold(15f, 60, reversed))
        assertEquals(300, hold(20f, 60, reversed))
        assertEquals(100, hold(15f, 60, reversed, JumpHold.SHORT))
        assertEquals(700, hold(25f, 220, reversed, JumpHold.HIGH))
    }

    @Test fun overlappingSamplesAreRejected() {
        assertNull(JumpProfile.learn(.5f, 1.2f, 1f, 1.1f))
        assertNull(JumpProfile.learn(.5f, .52f, .54f, .53f))
    }

    @Test fun gentleStepsMoveAfterTwoWithoutSprintOrDrift() {
        val d = MovementDetector(options)
        for (t in 0L..4400L step 20) {
            val force = when {
                t < 400 -> 9.81f
                t >= 3400 -> 9.81f
                (t - 400) % 600 < 100 -> 8.5f
                (t - 400) % 600 < 200 -> 11.6f
                else -> 9.81f
            }
            val state = d.sample(t, force)
            if (t < 1100 || t > 4000) assertFalse(state.moving)
            if (t in 1200..3400) assertEquals(ActiveInput(1), state.map(options))
            assertFalse(state.running || state.jumping)
        }
    }
}
