package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class PaceProfileTest {
    private fun trace(period: Int, strength: Float = 14f) = StrideRecording().apply {
        for (t in 0 until 6000 step 20) {
            add(t.toLong(), when (t % period) {
                in 0..79 -> 8f
                in 80..159 -> strength
                else -> 9.81f
            })
        }
    }

    @Test fun learnAndReplayAllThreePaces() {
        val traces = listOf(trace(600), trace(400), trace(300))
        val rates = traces.map { it.cadence()!! }
        assertEquals(listOf(100, 150, 200), rates)
        val pace = PaceProfile.learn(rates[0], rates[1], rates[2])!!
        assertEquals(175, pace.threshold)
        assertEquals(550, pace.momentum)
        assertEquals(listOf("Still", "Walk", "Jog", "Run"), listOf(0, 100, 150, 200).map(pace::label))
        val config = ActiveOptions(threshold = pace.threshold, momentum = pace.momentum)
        for (i in traces.indices) assertTrue(traces[i].matches(config, rates[i], i == 2))
    }

    @Test fun selectSensitivityFromGameplayIncludingDisabledMappings() {
        val pace = PaceProfile(100, 150, 200)
        val traces = listOf(trace(600, 11.5f), trace(400), trace(300))
        val config = ActiveOptions(stepSensitivity = 3, direction = RunDirection.MANUAL, run = RunKey.NONE)
        assertTrue(pace.sensitivity(traces, config)!! > 3)
        assertNull(pace.sensitivity(traces.reversed(), config))
        assertNull(pace.sensitivity(traces.take(2), config))
    }

    @Test fun softStepsNeedMoreSensitivity() {
        val walk = trace(600, 11.5f)
        assertEquals(100, walk.cadence())
        assertFalse(walk.matches(ActiveOptions(stepSensitivity = 3), 100, false))
        assertTrue(walk.matches(ActiveOptions(stepSensitivity = 10), 100, false))
    }

    @Test fun rejectNoiseAndInconsistentStrides() {
        assertNull(trace(600, 10.1f).cadence())
        assertNull(trace(2000).cadence())
        val uneven = StrideRecording()
        for (t in 0 until 6000 step 20) {
            uneven.add(t.toLong(), if (t % 1200 in 100..180 || t % 1200 in 400..480) 15f else 8f)
        }
        assertNull(uneven.cadence())
    }

    @Test fun rejectOverlappingOrUnusablePaces() {
        assertNull(PaceProfile.learn(130, 120, 200))
        assertNull(PaceProfile.learn(100, 150, 160))
        assertNull(PaceProfile.learn(0, 0, 0))
        assertNull(PaceProfile.learn(120, 205, 225))
    }
}
