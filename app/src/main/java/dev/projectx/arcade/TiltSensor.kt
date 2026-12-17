package dev.projectx.arcade

import android.app.Activity
import android.content.Context
import android.hardware.*

internal data class NeutralPosition(val rotation: Int, val angles: Angles)

internal class TiltSensor(private val activity: Activity) : SensorEventListener {
    private val manager = activity.getSystemService(SensorManager::class.java)
    private val gameRotation = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    val enhancedAvailable get() = gameRotation != null
    private val matrix = FloatArray(9)
    private val up = FloatArray(3)
    private val sensors = listOfNotNull(manager.getDefaultSensor(Sensor.TYPE_GRAVITY),
        manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER))
    private val prefs = activity.getSharedPreferences("tilt", Context.MODE_PRIVATE)
    val available get() = enhancedAvailable || sensors.isNotEmpty()
    var options = TiltOptions(prefs.getBoolean("enabled", false), prefs.getInt("sensitivity", 6),
        prefs.getInt("deadZone", 5), prefs.getBoolean("invertY", false), prefs.getBoolean("horizontal", false),
        prefs.getBoolean("enhanced", true))
        private set
    private var filter = TiltFilter()
    private var pad = TiltPad()
    private var rotation = -1
    private var center: Angles? = null
    private var current: Angles? = null
    private var callback: ((Angles, TiltPad) -> Unit)? = null

    fun configure(value: TiltOptions) {
        if (options.enhanced != value.enhanced) stop()
        options = value
        prefs.edit().putBoolean("enabled", value.enabled).putInt("sensitivity", value.sensitivity)
            .putInt("deadZone", value.deadZone).putBoolean("invertY", value.invertY)
            .putBoolean("horizontal", value.horizontalOnly)
            .putBoolean("enhanced", value.enhanced).apply()
        pad = TiltPad()
        emit()
    }

    fun start(listener: (Angles, TiltPad) -> Unit): Boolean {
        if (callback != null) return true
        callback = listener
        if (options.enhanced && gameRotation != null &&
            manager.registerListener(this, gameRotation, SensorManager.SENSOR_DELAY_GAME)) return true
        if (sensors.any { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }) return true
        callback = null
        return false
    }

    fun stop() {
        if (callback != null) manager.unregisterListener(this)
        callback = null
        current = null
        filter = TiltFilter()
        pad = TiltPad()
        rotation = -1
    }

    val position get() = current?.let { NeutralPosition(rotation, it) }

    fun calibrate() { position?.let(::saveNeutral) }

    fun saveNeutral(neutral: NeutralPosition) {
        val (rotation, position) = neutral
        if (rotation == this.rotation) center = position
        prefs.edit().putFloat("right$rotation", position.right).putFloat("down$rotation", position.down).apply()
        emit()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (callback == null) return
        // The third row projects world up into device axes. Identity rotation is valid.
        val values = if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            matrix.copyInto(up, 0, 6, 9)
        } else event.values
        if ((0..2).any { !values[it].isFinite() } || (0..2).all { values[it] == 0f }) return
        val screen = activity.window.decorView.display?.rotation ?: return
        val position = filter.sample(values, event.timestamp, screen, event.sensor.type == Sensor.TYPE_ACCELEROMETER)
        if (screen != rotation) {
            rotation = screen
            pad = TiltPad()
            center = Angles(prefs.getFloat("right$screen", position.right), prefs.getFloat("down$screen", position.down))
        }
        current = position
        emit()
    }

    private fun emit() {
        val delta = current?.relativeTo(center ?: return) ?: return
        pad.update(delta, options)
        callback?.invoke(delta, pad)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
