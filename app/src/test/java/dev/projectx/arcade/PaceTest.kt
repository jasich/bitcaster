package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class PaceTest {
    private val auto = ActiveOptions(enabled = true)

    // Replay step pulses at 50 Hz and allow the detector to settle before the first one.
    private class Steps(options: ActiveOptions) {
        val detector = MovementDetector(options)
        var time = 0L
        private var peak = 400L

        fun step(gap: Long = 0): Movement {
            peak += gap
            while (time <= peak + 80) {
                detector.sample(time, if (time in peak until peak + 80) 16f else 9.81f)
                time += 20
            }
            return detector.state(time)
        }

        fun start(gap: Long): Movement {
            step()
            step(gap)
            return step(gap)
        }
    }

    @Test fun walkAccelerateAndSlowDown() {
        val trace = Steps(auto)
        val walk = trace.start(600)
        assertEquals(100, walk.cadence)
        assertEquals(ActiveInput(1, 0, 0), walk.map(auto))
        assertFalse(trace.step(320).running)
        val sprint = trace.step(320)
        assertTrue(sprint.running)
        assertEquals(ActiveInput(1, 0, 2), sprint.map(auto))
        val slower = trace.step(560)
        assertEquals(ActiveInput(1, 0, 0), slower.map(auto))
        assertTrue(slower.moving)
    }

    @Test fun thresholdAndHysteresis() {
        val trace = Steps(auto.copy(threshold = 150))
        assertTrue(trace.start(400).running)
        repeat(4) { assertTrue(trace.step(420).running) }
        assertFalse(trace.step(500).running)
        repeat(4) { assertFalse(trace.step(420).running) }
        assertFalse(trace.step(360).running)
        assertTrue(trace.step(360).running)
        assertFalse(Steps(auto.copy(threshold = 170)).start(400).running)
    }

    @Test fun slowJogWithSecondaryPeaksDoesNotSprint() {
        val detector = MovementDetector(auto.copy(stepSensitivity = 8))
        for (t in 0L..3000L step 20) {
            val peak = t >= 400 && (t - 400) % 380 in listOf(0L, 20L, 200L, 220L)
            val state = detector.sample(t, if (peak) 15f else 9.81f)
            assertFalse(state.running)
            if (t >= 1200) assertTrue(state.moving)
        }
    }

    @Test fun timedReleaseAndTiltWalking() {
        val trace = Steps(auto.copy(momentum = 850))
        trace.start(320)
        assertTrue(trace.detector.state(1889).running)
        val stopped = trace.detector.state(1890)
        assertEquals(Movement(), stopped)
        assertEquals(ActiveInput(-1), stopped.map(auto).merge(ActiveInput.idle, false, -1, 0))
        val slow = Steps(auto)
        slow.start(800)
        assertTrue(slow.detector.state(2800).moving)
        assertFalse(slow.detector.state(2900).moving)
    }

    @Test fun manualAndAlwaysRunRespectTouchAndTilt() {
        val manual = auto.copy(runMode = RunMode.MANUAL)
        val pace = Steps(manual).start(300)
        assertFalse(pace.running)
        val walk = pace.map(manual)
        assertEquals(0, walk.buttons)
        val b = ActiveInput(buttons = 2)
        assertEquals(ActiveInput(-1, 0, 2), walk.merge(b, false, -1, 0))
        assertEquals(ActiveInput(1), walk.merge(ActiveInput.idle, false, 0, 0))
        val always = auto.copy(runMode = RunMode.ALWAYS)
        val idle = Movement().map(always)
        assertEquals(ActiveInput.idle, idle.merge(ActiveInput.idle, false, 0, 0))
        assertEquals(ActiveInput(-1, 0, 2), idle.merge(ActiveInput.idle, false, -1, 0))
        assertEquals(ActiveInput(1, 0, 2), idle.merge(ActiveInput(1), true, -1, 0))
        assertTrue(Steps(always).start(700).running)
    }

    @Test fun lateTakeoffKeepsBButHeavyWalkingStillSlowsDown() {
        val options = auto.copy(momentum = 700, jumpSensitivity = 10)
        val trace = Steps(options)
        assertTrue(trace.start(320).running)
        // Take off 560 ms after the previous step, slower than the sprint threshold.
        for (t in trace.time..2000L step 20) {
            val state = trace.detector.sample(t, when {
                t < 1600 -> 9.81f
                t < 1700 -> 24f
                else -> 1f
            })
            assertTrue(state.running)
            if (t >= 1820) assertEquals(3, state.map(options).buttons)
        }
        val decelerate = Steps(options)
        decelerate.start(320)
        decelerate.step(560)
        assertFalse(decelerate.detector.state(1900).running)
        assertTrue(decelerate.detector.state(1900).moving)
    }

    @Test fun presetRestoresMappingsAndPreservesTuning() {
        val disabled = auto.copy(jump = JumpKey.OFF, run = RunKey.NONE, direction = RunDirection.MANUAL,
            stepSensitivity = 8, jumpSensitivity = 7, threshold = 160, momentum = 600)
        assertEquals(auto.copy(stepSensitivity = 8, jumpSensitivity = 7, threshold = 160, momentum = 600),
            disabled.platformer())
        assertEquals(ActiveInput.idle, Steps(disabled).start(300).map(disabled))
    }

    @Test fun quickPairStartsWalkingBeforeThirdStepEngagesRun() {
        val trace = Steps(auto.copy(stepSensitivity = 8, jumpSensitivity = 8))
        assertFalse(trace.step().moving)
        trace.step(320)
        for (t in trace.time..980L step 20) {
            val movement = trace.detector.sample(t, 9.81f)
            if (t >= 980) assertTrue(movement.moving)
            assertFalse(movement.running)
        }
        trace.time = 1000
        assertTrue(trace.step(320).running)
    }

    @Test fun briefDipsDuringRunDoNotJumpButDeliberateLiftDoes() {
        val trace = Steps(auto.copy(stepSensitivity = 8, jumpSensitivity = 8))
        assertTrue(trace.start(320).running)
        for (t in trace.time..2500L step 20) {
            val phase = (t - 1040) % 320
            val state = trace.detector.sample(t, when {
                t >= 2400 -> 4.5f
                phase < 60 -> 16f
                phase in 100..140 -> 4.5f
                else -> 9.81f
            })
            assertTrue(state.running)
            if (t < 2400) assertFalse(state.jumping)
            if (t >= 2480) assertTrue(state.jumping)
        }
    }

    @Test fun softerAndLateWalkingStepsKeepDirectionHeld() {
        val trace = Steps(auto.copy(stepSensitivity = 8))
        trace.start(500)
        for (t in trace.time..2420L step 20) {
            val state = trace.detector.sample(t, if (t in 2040..2120) 11.7f else 9.81f)
            assertTrue("Dropped direction at $t", state.moving)
            assertFalse(state.running)
        }
        assertFalse(trace.detector.state(3000).moving)
    }
}
