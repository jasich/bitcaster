package dev.projectx.arcade

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PaceProfile(val walk: Int, val jog: Int, val run: Int) {
    val threshold get() = ((jog + run) / 10.0).roundToInt() * 5
    val momentum get() = ((60000.0 / jog + 140) / 50).roundToInt().coerceIn(8, 20) * 50

    fun label(cadence: Int) = when {
        cadence <= 0 -> "Still"
        cadence * 2 < walk + jog -> "Walk"
        cadence < threshold -> "Jog"
        else -> "Run"
    }

    fun sensitivity(recordings: List<StrideRecording>, config: ActiveOptions): Int? {
        val rates = listOf(walk, jog, run)
        if (recordings.size != rates.size) return null
        val preview = config.platformer().copy(threshold = threshold, momentum = momentum)
        return (1..10).sortedBy { abs(it - config.stepSensitivity) }.firstOrNull { sensitivity ->
            recordings.indices.all { i ->
                recordings[i].matches(preview.copy(stepSensitivity = sensitivity), rates[i], i == 2)
            }
        }
    }

    companion object {
        fun learn(walk: Int, jog: Int, run: Int): PaceProfile? {
            if (walk !in 60..185 || jog !in 80..205 || run !in 100..225 ||
                jog - walk < 10 || run - jog < 15) return null
            return PaceProfile(walk, jog, run).takeIf { it.threshold in 90..210 }
        }
    }
}

/** Measure strides independently of the user's current run threshold and button mapping. */
internal class StrideRecording {
    private val times = mutableListOf<Long>()
    private val values = mutableListOf<Float>()
    private val peaks = mutableListOf<Long>()
    private var filtered = 9.81f
    private var armed = false

    fun add(time: Long, magnitude: Float) {
        if (!magnitude.isFinite() || times.isNotEmpty() && time <= times.last()) return
        val dt = if (times.isEmpty()) 20 else time - times.last()
        times.add(time)
        values.add(magnitude)
        filtered += (magnitude - filtered) * dt / (dt + 18f)
        if (filtered < 9.6f) armed = true
        if (armed && filtered >= 10.6f && (peaks.isEmpty() || time - peaks.last() >= 265)) {
            peaks.add(time)
            armed = false
        }
    }

    fun cadence(): Int? {
        if (peaks.size < 5 || peaks.last() - peaks.first() < 3000) return null
        val gaps = peaks.zipWithNext { a, b -> b - a }.sorted()
        val middle = gaps[gaps.size / 2]
        val steady = gaps.filter { abs(it - middle) <= middle * .22 }
        if (steady.size * 4 < gaps.size * 3) return null
        return (60000 / steady.average()).roundToInt().takeIf { it in 60..225 }
    }

    // Use the gameplay detector to check each sensitivity against the recorded rhythm.
    fun matches(options: ActiveOptions, target: Int, sprint: Boolean): Boolean {
        val detector = MovementDetector(options.copy(enabled = true))
        var good = 0
        var count = 0
        for (i in times.indices) {
            val state = detector.sample(times[i], values[i])
            if (times[i] - times.first() < 2000) continue
            count++
            if (state.running == sprint && abs(state.cadence - target) <= target * .22) good++
        }
        return count > 0 && good * 5 >= count * 3
    }
}
