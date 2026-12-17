package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class ActivePlayTest {
    private val options = ActiveOptions(enabled = true)
    private val still = Movement()

    /** Replay a 50 Hz accelerometer trace with a stationary lead-in. */
    private fun trace(config: ActiveOptions = options, duration: Int = 2200, value: (Int) -> Float): List<Movement> {
        val detector = MovementDetector(config)
        return (0..duration step 20).map { detector.sample(it.toLong(), if (it < 400) 9.81f else value(it - 400)) }
    }

    @Test fun jumpIsOneShortPressEvenWithALanding() {
        val states = trace(options.copy(hold = JumpHold.SHORT)) {
            when (it) {
                in 0..80, in 320..380 -> 22f
                in 100..300 -> 1f
                else -> 9.81f
            }
        }
        assertEquals(5, states.count { it.jumping })
        assertFalse(states.any { it.running })
        assertEquals(still, states.last())
    }

    @Test fun isolatedBumpsAndNoiseAreIgnored() {
        assertTrue(trace { if (it == 400 || it == 700) 30f else 9f + (it % 60) / 30f }.all { it == still })
        assertTrue(trace { if (it < 200) 1f else 9.81f }.all { it == still })
        assertTrue(trace { if (it < 600) 22f else 9.81f }.all { it == still })
    }

    @Test fun runStartsOnThirdRhythmicStepAndReleasesWithoutNewSamples() {
        val detector = MovementDetector(options)
        for (time in 0..1400 step 20) {
            val peak = time >= 400 && (time - 400) % 320 < 80
            val state = detector.sample(time.toLong(), if (peak) 16f else 9.81f)
            if (time < 1040) assertFalse(state.running)
            if (time >= 1080) assertTrue(state.running)
            assertFalse(state.jumping)
        }
        assertEquals(still, detector.state(2200))
    }

    @Test fun irregularStepsAndSensorGapsDoNotAccumulate() {
        assertTrue(trace { if (it in 0..60 || it in 200..260 || it in 760..820) 16f else 9.81f }.all { it == still })
        val d = MovementDetector(options)
        for (t in 0..800 step 20) d.sample(t.toLong(), if (t in 400..460 || t in 720..780) 16f else 9.81f)
        d.sample(1200, 9.81f)
        assertEquals(still, d.sample(1240, 20f))
    }

    @Test fun sensitivitiesAndDisabledModes() {
        fun jog(config: ActiveOptions) = trace(config) { if (it % 320 < 100) 12.3f else 9.81f }.any { it.running }
        assertFalse(jog(options))
        assertTrue(jog(options.copy(stepSensitivity = 10)))
        assertFalse(jog(options.copy(stepSensitivity = 10, run = RunKey.NONE, direction = RunDirection.MANUAL)))
        fun jump(config: ActiveOptions) = trace(config) { if (it < 100) 15f else 3f }.any { it.jumping }
        assertFalse(jump(options))
        assertTrue(jump(options.copy(jumpSensitivity = 10)))
        assertFalse(jump(options.copy(jumpSensitivity = 10, jump = JumpKey.OFF)))
        assertFalse(jump(options.copy(jumpSensitivity = 10, enabled = false)))
    }

    @Test fun runningResumesAfterLandingWithoutAnotherThreeStepDelay() {
        val states = trace(duration = 3000) {
            when {
                it in 960..1040 -> 23f
                it in 1060..1260 -> 1f
                it in 1640..1720 || it in 1960..2040 -> 16f
                it < 960 && it % 320 < 80 -> 16f
                else -> 9.81f
            }
        }
        assertTrue(states.slice(60..125).all { it.running })
        assertEquals(still, states.last())
    }

    @Test fun jumpWhileRunningAndTouchOverride() {
        val states = trace(duration = 2500) {
            when {
                it in 960..1040 -> 23f
                it in 1060..1260 -> 1f
                it < 960 && it % 320 < 80 -> 16f
                else -> 9.81f
            }
        }
        val both = states.first { it.running && it.jumping }
        assertEquals(ActiveInput(1, 0, 3), both.map(options))
        assertEquals(ActiveInput(-1, -1, 1), both.map(options.copy(jump = JumpKey.UP, direction = RunDirection.LEFT, run = RunKey.A)))
        val run = Movement(running = true).map(options)
        val touch = ActiveInput(-1, 1, 1)
        assertEquals(ActiveInput(-1, 1, 3), run.merge(touch, true, 0, 0))
        assertEquals(touch, ActiveInput.idle.merge(touch, true, 1, 0))
        assertEquals(ActiveInput(-1, 0, 2), run.merge(ActiveInput.idle, false, -1, 0))
        assertEquals(still, states.last())
    }

    @Test fun shortAndHighStartTogetherAndMotionScalesOneContinuousPress() {
        fun press(hold: JumpHold, air: Int): List<Int> {
            val states = trace(options.copy(hold = hold)) {
                when {
                    it < 100 -> 22f
                    it < 100 + air -> 1f
                    else -> 9.81f
                }
            }
            val frames = states.indices.filter { states[it].jumping }
            assertTrue("No jump for $hold, $air ms", frames.isNotEmpty())
            assertEquals(frames.last() - frames.first() + 1, frames.size)
            return frames
        }
        val short = press(JumpHold.SHORT, 240)
        val high = press(JumpHold.HIGH, 100)
        assertEquals(short.first(), high.first())
        assertEquals(5, short.size)
        assertEquals(35, high.size)
        assertEquals(short, press(JumpHold.MOTION, 100))
        assertEquals(15, press(JumpHold.MOTION, 140).size)
        assertEquals(high, press(JumpHold.MOTION, 240))
    }

    @Test fun briefRunningLiftsGiveSeparatePressesWithoutDroppingB() {
        val detector = MovementDetector(options.copy(jumpSensitivity = 10, stepSensitivity = 8))
        val presses = mutableListOf<Long>()
        var held = false
        for (t in 0L..2100L step 20) {
            val force = when {
                t < 400 -> 9.81f
                t < 1360 -> if ((t - 400) % 320 < 60) 16f else 9.81f
                else -> when ((t - 1360) % 380) {
                    0L -> 14.5f
                    20L -> 10.1f
                    40L -> 5f
                    60L -> 3.2f
                    80L -> 3.6f
                    100L -> 5.5f
                    120L -> 22f
                    else -> 9.81f
                }
            }
            val state = detector.sample(t, force)
            if (t >= 1100) assertTrue(state.running)
            if (state.jumping && !held) presses += t
            held = state.jumping
        }
        assertEquals(listOf(1420L, 1800L), presses)
    }

    @Test fun singleLowSampleDoesNotTurnAFootfallIntoAJump() {
        val states = trace(options.copy(jumpSensitivity = 10)) {
            when (it % 320) {
                0, 20 -> 24f
                60 -> 3f
                else -> 9.81f
            }
        }
        assertTrue(states.any { it.running })
        assertFalse(states.any { it.jumping })
    }

    @Test fun legacyConflictGivesFreshJumpWhileHoldingRunAndReleasesWithoutSamples() {
        val fixed = options.copy(run = RunKey.A, hold = JumpHold.HIGH).distinctButtons()
        assertEquals(RunKey.B, fixed.run)
        assertEquals(RunKey.A, options.copy(jump = JumpKey.B).distinctButtons().run)
        val detector = MovementDetector(fixed)
        var pressed = 0L
        for (time in 0L..1800L step 20) {
            val input = detector.sample(time, when {
                time < 400 -> 9.81f
                time in 1360..1440 -> 23f
                time > 1440 -> 1f
                (time - 400) % 320 < 80 -> 16f
                else -> 9.81f
            }).map(fixed)
            if (time == 1300L) assertEquals(ActiveInput(1, 0, 2), input)
            if (input.buttons == 3) { pressed = time; break }
        }
        assertTrue(pressed > 0)
        assertEquals(ActiveInput(1, 0, 3), detector.state(pressed + 699).map(fixed))
        assertEquals(ActiveInput(1, 0, 2), detector.state(pressed + 700).map(fixed))
        assertEquals(still, detector.state(pressed + 800))
    }
}
