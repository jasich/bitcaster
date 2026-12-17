package dev.projectx.arcade

import kotlin.math.*

internal data class Angles(val right: Float, val down: Float) {
    fun relativeTo(center: Angles) = Angles(right - center.right,
        (down - center.down + 540f) % 360f - 180f)

    companion object {
        // Android reports acceleration opposing gravity. Rotate into the phone screen's axes.
        fun from(x: Float, y: Float, z: Float, rotation: Int): Angles {
            val (across, along) = when (rotation) {
                1 -> -y to x
                2 -> -x to -y
                3 -> y to -x
                else -> x to y
            }
            return Angles(-atan2(across, hypot(along, z)) * 57.29578f,
                atan2(along, z) * 57.29578f)
        }
    }
}

internal data class TiltOptions(val enabled: Boolean = false, val sensitivity: Int = 6,
    val deadZone: Int = 5, val invertY: Boolean = false, val horizontalOnly: Boolean = false,
    val enhanced: Boolean = true) {
    val pressAngle get() = deadZone + 12 - sensitivity
}

internal class TiltFilter {
    private var last = 0L
    private val gravity = FloatArray(3)

    fun sample(values: FloatArray, time: Long, rotation: Int, accelerometer: Boolean): Angles {
        val tau = if (accelerometer) 65_000_000.0 else 22_000_000.0
        val alpha = if (last == 0L) 1f else (1 - exp(-(time - last) / tau)).toFloat()
        last = time
        for (i in gravity.indices) gravity[i] += alpha * (values[i] - gravity[i])
        return Angles.from(gravity[0], gravity[1], gravity[2], rotation)
    }
}

internal class TiltPad {
    var x = 0
        private set
    var y = 0
        private set

    fun update(offset: Angles, options: TiltOptions) {
        // Separate press and release thresholds prevent chatter near a boundary.
        fun axis(angle: Float, held: Int) = when {
            !options.enabled -> 0
            angle >= options.pressAngle -> 1
            angle <= -options.pressAngle -> -1
            angle * held > options.deadZone -> held
            else -> 0
        }
        x = axis(offset.right, x)
        y = if (options.horizontalOnly) 0 else axis(if (options.invertY) -offset.down else offset.down, y)
    }
}
