package dev.projectx.arcade

import org.junit.Assert.*
import org.junit.Test

class TiltTest {
    private val enabled = TiltOptions(enabled = true)
    private val pad = TiltPad()

    @Test fun directionsFollowScreenRotation() {
        val expected = Angles.from(-3f, 4f, 8f, 0)
        assertTrue(expected.right > 11 && expected.down > 11)
        assertEquals(expected, Angles.from(4f, 3f, 8f, 1))
        assertEquals(expected, Angles.from(3f, -4f, 8f, 2))
        assertEquals(expected, Angles.from(-4f, -3f, 8f, 3))
    }

    @Test fun centerCompensatesForGripAndWrapsPitch() {
        assertEquals(Angles(0f, -15f), Angles(3f, 30f).relativeTo(Angles(3f, 45f)))
        assertEquals(Angles(1f, 2f), Angles(1f, -179f).relativeTo(Angles(0f, 179f)))
    }

    @Test fun separatePressAndReleaseAnglesAllowStableDiagonals() {
        fun check(x: Int, y: Int, dx: Int, dy: Int) {
            pad.update(Angles(x.toFloat(), y.toFloat()), enabled)
            assertEquals(dx to dy, pad.x to pad.y)
        }
        check(10, -10, 0, 0)
        check(11, -12, 1, -1)
        check(6, -9, 1, -1)
        check(5, -6, 0, -1)
        check(-20, 15, -1, 1)
        check(0, 0, 0, 0)
    }

    @Test fun settingsChangeOutput() {
        val delta = Angles(8f, 18f)
        pad.update(delta, enabled.copy(sensitivity = 10, invertY = true))
        assertEquals(1 to -1, pad.x to pad.y)
        pad.update(delta, enabled.copy(horizontalOnly = true))
        assertEquals(1 to 0, pad.x to pad.y)
        pad.update(delta, enabled.copy(deadZone = 10, horizontalOnly = true))
        assertEquals(0 to 0, pad.x to pad.y)
        pad.update(Angles(40f, 20f), TiltOptions())
        assertEquals(0 to 0, pad.x to pad.y)
    }

    @Test fun accelerationSpikeIsDampedButSustainedTiltRegisters() {
        val filter = TiltFilter()
        filter.sample(floatArrayOf(0f, 0f, 10f), 1L, 0, true)
        val tilt = floatArrayOf(-4f, 0f, 9f)
        assertTrue(filter.sample(tilt, 20_000_001L, 0, true).right < enabled.pressAngle)
        assertTrue(filter.sample(tilt, 120_000_001L, 0, true).right > enabled.pressAngle)
    }
}
