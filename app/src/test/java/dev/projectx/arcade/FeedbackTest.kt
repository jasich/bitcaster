package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class FeedbackTest {
    @Test fun rumbleRequiresBothSwitchesAndHonorsIntensity() {
        val options = FeedbackOptions(rumble = true, intensity = 100)
        assertEquals(0, FeedbackOptions().strength(1f, 1f))
        assertEquals(0, options.copy(native = false).strength(1f, 1f))
        assertEquals(0, options.strength(0f, 0f))
        assertEquals(255, options.strength(1f, 1f))
        assertEquals(128, options.copy(intensity = 50).strength(0f, 1f))
        assertEquals(166, options.strength(1f, 0f))
        assertEquals(0, options.strength(Float.NaN, 1f))
    }

    private val detector = FlashDetector()
    private fun frame(color: Int, ms: Long) = detector.sample(IntArray(24) { color }, ms)

    @Test fun briefRedFlashTriggersOnceWithCooldown() {
        assertFalse(frame(0x303030, 0))
        assertFalse(frame(0xff0000, 40))
        assertTrue(frame(0x303030, 80))
        assertFalse(frame(0xffffff, 120))
        assertFalse(frame(0x303030, 160))
        assertFalse(frame(0xffffff, 900))
        assertTrue(frame(0x303030, 950))
    }

    @Test fun ignoresSmallChangesAndSustainedSceneCuts() {
        assertFalse(frame(0x303030, 0))
        assertFalse(frame(0x404040, 50))
        assertFalse(frame(0x303030, 100))
        assertFalse(frame(0xffffff, 150))
        assertFalse(frame(0xffffff, 350))
        assertFalse(frame(0x303030, 400))
    }
}
