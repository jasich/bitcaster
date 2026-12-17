package dev.projectx.arcade

import android.content.Context
import android.hardware.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.sqrt

internal class ActiveSensor(context: Context) : SensorEventListener {
    private val prefs = context.getSharedPreferences("activePlay", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val available get() = sensor != null
    // Upgrade the old default once. Explicit tuning in the new version always wins.
    private fun runThreshold(): Int {
        val old = prefs.getInt("threshold", 175)
        if (prefs.getBoolean("paceV2", false)) return old
        val updated = if (old == 150) 175 else old
        prefs.edit().putBoolean("paceV2", true).putInt("threshold", updated).apply()
        return updated
    }

    var options = ActiveOptions(
        prefs.getBoolean("enabled", false),
        JumpKey.valueOf(prefs.getString("jump", "A")!!),
        RunDirection.valueOf(prefs.getString("direction", "RIGHT")!!),
        RunKey.valueOf(prefs.getString("run", "B")!!),
        prefs.getInt("jumpSensitivity", 5), prefs.getInt("stepSensitivity", 5),
        JumpHold.valueOf(prefs.getString("hold", "MOTION")!!),
        RunMode.valueOf(prefs.getString("runMode", "AUTO")!!),
        runThreshold(), prefs.getInt("momentum", 500)
    ).distinctButtons()
        private set
    var profile: JumpProfile? = if (prefs.contains("lowPush") && prefs.contains("highPush"))
        JumpProfile(prefs.getFloat("lowPush", 0f), prefs.getFloat("highPush", 0f)) else null
        private set
    var pace = PaceProfile.learn(prefs.getInt("walkPace", 0), prefs.getInt("jogPace", 0), prefs.getInt("runPace", 0))
        private set

    fun saveCalibration(jumps: JumpProfile, strides: PaceProfile, sensitivity: Int) {
        stop()
        profile = jumps
        pace = strides
        options = options.copy(threshold = strides.threshold, momentum = strides.momentum, stepSensitivity = sensitivity)
        prefs.edit().putFloat("lowPush", jumps.low).putFloat("highPush", jumps.high)
            .putInt("walkPace", strides.walk).putInt("jogPace", strides.jog).putInt("runPace", strides.run)
            .putInt("threshold", options.threshold).putBoolean("paceV2", true)
            .putInt("momentum", options.momentum).putInt("stepSensitivity", sensitivity).apply()
    }

    val jumpScore get() = detector.jumpScore

    fun setCalibration(value: JumpProfile?) {
        profile = value
        detector.profile = value
        val edit = prefs.edit()
        if (value == null) edit.remove("lowPush").remove("highPush")
        else edit.putFloat("lowPush", value.low).putFloat("highPush", value.high)
        edit.apply()
    }

    private val handler = Handler(Looper.getMainLooper())
    private var detector = MovementDetector(options)
    private var listener: ((Movement) -> Unit)? = null
    private var previous = Movement()
    // Release even if the sensor stops delivering samples during a button hold.
    private val expire = object : Runnable {
        override fun run() {
            publish(detector.state(SystemClock.elapsedRealtime()))
            if (previous.jumping || previous.moving) handler.postDelayed(this, 16)
        }
    }

    fun configure(value: ActiveOptions) {
        stop()
        options = value.distinctButtons()
        prefs.edit().putBoolean("enabled", value.enabled).putString("jump", value.jump.name)
            .putString("direction", value.direction.name).putString("run", options.run.name)
            .putString("hold", value.hold.name).putString("runMode", value.runMode.name)
            .putInt("threshold", value.threshold).putInt("momentum", value.momentum)
            .putInt("jumpSensitivity", value.jumpSensitivity).putInt("stepSensitivity", value.stepSensitivity).apply()
    }

    private var samples: ((Long, Float) -> Unit)? = null

    fun start(config: ActiveOptions = options, jumps: JumpProfile? = profile,
        record: ((Long, Float) -> Unit)? = null, callback: (Movement) -> Unit): Boolean {
        if (listener != null) return true
        if (!config.enabled || sensor == null) return false
        detector = MovementDetector(config).also { it.profile = jumps }
        if (!manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)) return false
        samples = record
        listener = callback
        callback(previous)
        return true
    }

    fun stop() {
        if (listener != null) manager.unregisterListener(this)
        handler.removeCallbacks(expire)
        samples = null
        listener = null
        previous = Movement()
    }

    private fun publish(next: Movement) {
        if (next == previous) return
        previous = next
        listener?.invoke(next)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (listener == null) return
        val (x, y, z) = event.values
        val time = event.timestamp / 1_000_000
        val now = SystemClock.elapsedRealtime()
        if (now - time > 150) return
        val magnitude = sqrt(x * x + y * y + z * z)
        samples?.invoke(time, magnitude)
        detector.sample(time, magnitude)
        val state = detector.state(now)
        if (state != previous) {
            publish(state)
            handler.removeCallbacks(expire)
            if (state.jumping || state.moving) handler.postDelayed(expire, 16)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
