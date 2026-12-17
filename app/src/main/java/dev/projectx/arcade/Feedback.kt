package dev.projectx.arcade

import android.content.Context
import android.os.*
import kotlin.math.roundToInt

internal data class FeedbackOptions(
    val rumble: Boolean = false,
    val intensity: Int = 65,
    val native: Boolean = true,
    val impacts: Boolean = false,
    val buttons: Boolean = true
) {
    fun strength(weak: Float, strong: Float): Int {
        if (!rumble || !native || !weak.isFinite() || !strong.isFinite()) return 0
        return (maxOf(weak * .65f, strong).coerceIn(0f, 1f) * intensity * 2.55f).roundToInt()
    }
}

@Suppress("DEPRECATION")
internal class Feedback(context: Context) {
    private val vibrator = if (Build.VERSION.SDK_INT >= 31)
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    else context.getSystemService(Vibrator::class.java)
    val available = vibrator.hasVibrator()
    private val amplitudeControl = available && vibrator.hasAmplitudeControl()
    private val prefs = context.getSharedPreferences("feedback", Context.MODE_PRIVATE)
    var options = FeedbackOptions(prefs.getBoolean("rumble", false), prefs.getInt("intensity", 65),
        prefs.getBoolean("native", true), prefs.getBoolean("impacts", false), prefs.getBoolean("buttons", true))
        private set
    private var motor = 0
    val buttonFeedback get() = options.buttons && motor == 0
    private var played = false
    private var lastNative = -1000L

    fun configure(value: FeedbackOptions) {
        stop()
        options = value
        prefs.edit().putBoolean("rumble", value.rumble).putInt("intensity", value.intensity)
            .putBoolean("native", value.native).putBoolean("impacts", value.impacts)
            .putBoolean("buttons", value.buttons).apply()
    }

    fun stop() {
        if (played) vibrator.cancel()
        played = false
        motor = 0
    }

    fun native(weak: Float, strong: Float) {
        if (!available) return
        val level = options.strength(weak, strong)
        if (level == motor) return
        lastNative = SystemClock.elapsedRealtime()
        if (level == 0) {
            stop()
            return
        }
        motor = level
        // The core reports changes only. Bound each effect in case a stop event is lost.
        val effect = if (amplitudeControl) VibrationEffect.createOneShot(5000, level)
        else VibrationEffect.createWaveform(LongArray(100) { i ->
            val on = (level * 49L / 255).coerceAtLeast(6)
            if (i % 2 == 0) on else 50 - on
        }, IntArray(100) { if (it % 2 == 0) VibrationEffect.DEFAULT_AMPLITUDE else 0 }, -1)
        vibrator.vibrate(effect)
        played = true
    }

    fun impact() {
        if (options.impacts && motor == 0 && SystemClock.elapsedRealtime() - lastNative > 400) pulse()
    }

    fun pulse() {
        if (!available || !options.rumble) return
        val level = (options.intensity * 2.55f).roundToInt()
        val duration = if (amplitudeControl) 45L else 12L + options.intensity / 2
        val high = if (amplitudeControl) level else VibrationEffect.DEFAULT_AMPLITUDE
        val low = if (amplitudeControl) (level * .6f).roundToInt() else high
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(duration, 48, duration * 2 / 3),
            intArrayOf(high, 0, low), -1))
        played = true
    }
}
