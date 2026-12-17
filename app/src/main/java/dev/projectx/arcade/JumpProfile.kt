package dev.projectx.arcade

import kotlin.math.abs

/** Personal takeoff scores can be ordered either way, depending on grip and arm motion. */
internal data class JumpProfile(val low: Float, val high: Float) {
    fun hold(score: Float): Long {
        val fraction = (score - low) / (high - low)
        return when {
            fraction <= .4f -> 100
            fraction >= .6f -> 700
            else -> 300
        }
    }

    companion object {
        fun learn(low1: Float, low2: Float, high1: Float, high2: Float): JumpProfile? {
            val low = (low1 + low2) / 2
            val high = (high1 + high2) / 2
            val spread = maxOf(abs(low1 - low2), abs(high1 - high2))
            if (abs(high - low) < maxOf(.12f, spread * 1.3f)) return null
            return JumpProfile(low, high)
        }
    }
}

/** Integrate the push over the last 200 ms. Limit isolated spikes and ignore old impacts. */
internal class Takeoff {
    private val times = LongArray(64)
    private val pushes = FloatArray(64)
    private var index = 0

    fun add(now: Long, dt: Long, magnitude: Float) {
        times[index] = now
        pushes[index] = (magnitude - 9.81f).coerceIn(0f, 16f) * dt.coerceAtMost(35) / 1000f
        index = (index + 1) % times.size
    }

    fun score(now: Long): Float {
        var total = 0f
        for (i in times.indices) if (now - times[i] < 200) total += pushes[i]
        return total
    }
}
