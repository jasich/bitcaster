package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class LandingTest {
    private val options = ActiveOptions(enabled = true, jumpSensitivity = 8, stepSensitivity = 8)

    private fun pulse(t: Long): Float = when (t) {
        in 0..80 -> 8f
        in 100..180 -> 20f
        in 200..400 -> 4f
        in 420..480 -> 24f
        in 500..540 -> 8f
        in 560..600 -> 13f
        else -> 9.81f
    }

    @Test fun repeatedStandingJumpsCannotPairWithLandingsOrRebounds() {
        for (hold in JumpHold.entries) {
            val d = MovementDetector(options.copy(hold = hold))
            var presses = 0
            var wasDown = false
            for (t in 0L..4700L step 20) {
                val state = d.sample(t, if (t in 400..3400) pulse((t - 400) % 1100) else 9.81f)
                val input = state.map(options)
                if (state.jumping && !wasDown) presses++
                wasDown = state.jumping
                assertFalse("$hold moved at $t", state.moving)
                assertEquals(0, input.x)
                assertEquals(0, input.buttons and 2)
            }
            assertEquals(3, presses)
        }
    }

    @Test fun aPreparatoryDipAndPushCannotStartGentleWalking() {
        val detector = MovementDetector(options)
        var jumped = false
        for (t in 0L..2600L step 20) {
            val state = detector.sample(t, when (t) {
                in 400..460 -> 8f
                in 480..560 -> 11.8f
                else -> pulse(t - 900)
            })
            assertFalse("Moved at $t", state.moving)
            if (state.jumping) jumped = true
        }
        assertTrue(jumped)
    }

    @Test fun subthresholdHopDoesNotWalkOnLanding() {
        val detector = MovementDetector(options)
        for (t in 0L..2000L step 20) {
            val magnitude = when (t) {
                in 400..500 -> 8f
                in 520..600 -> 13f
                in 620..880 -> 5f
                in 900..1000 -> 13f
                else -> 9.81f
            }
            assertEquals(Movement(), detector.sample(t, magnitude))
        }
    }

    @Test fun strongTakeoffIsNotAThirdFootstep() {
        val detector = MovementDetector(options)
        var jumped = false
        for (t in 0L..2600L step 20) {
            val magnitude = when (t) {
                in 400..480, in 900..980 -> 13f
                else -> pulse(t - 1300)
            }
            val state = detector.sample(t, magnitude)
            assertFalse("Moved at $t", state.moving)
            if (state.jumping) jumped = true
        }
        assertTrue(jumped)
    }

    @Test fun stationaryJumpStillAllowsDeliberateSteering() {
        val jump = Movement(jumping = true).map(options, previousX = 1)
        assertEquals(ActiveInput(0, 0, 1), jump)
        assertEquals(ActiveInput(-1, 0, 1), jump.merge(ActiveInput.idle, false, -1, 0))
        assertEquals(ActiveInput(1, 0, 1), jump.merge(ActiveInput(1), true, -1, 0))
    }

    @Test fun walkAndSprintKeepLeftSteeringThroughJumpAndExpireWithoutFurtherSteps() {
        for (gap in listOf(320L, 500L)) {
            val detector = MovementDetector(options)
            val start = 400 + 3 * gap
            var jumped = false
            for (t in 0L..start + 2000 step 20) {
                val state = detector.sample(t, when {
                    t < 400 -> 9.81f
                    t < start -> if ((t - 400) % gap < 80) 16f else 9.81f
                    else -> pulse(t - start + 100)
                })
                if (state.jumping) {
                    jumped = true
                    assertEquals(ActiveInput(-1, 0, if (gap == 320L) 3 else 1), state.map(options, -1))
                }
                if (t > start + 1400) assertFalse(state.moving)
            }
            assertTrue(jumped)
        }
    }

    @Test fun gentleJogResumesAfterStandingJump() {
        val detector = MovementDetector(options)
        for (t in 0L..3600L step 20) {
            val force = when {
                t < 1600 -> pulse(t - 400)
                (t - 1600) % 600 < 100 -> 8.5f
                (t - 1600) % 600 < 200 -> 11.6f
                else -> 9.81f
            }
            val state = detector.sample(t, force)
            if (t < 1600) assertFalse(state.moving)
            if (t >= 2400) assertEquals(ActiveInput(1), state.map(options))
        }
    }
}
