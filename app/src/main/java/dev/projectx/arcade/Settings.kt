package dev.projectx.arcade

import android.view.Gravity
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.math.roundToInt

internal fun ComponentActivity.settings(tilt: TiltSensor, feedback: Feedback = Feedback(this),
    active: ActiveSensor = ActiveSensor(this), help: (() -> Unit)? = null,
    done: () -> Unit = {}): Sheet {
    val sheet = Sheet(this, "Settings")
    val preview = label("", 17f, mint, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(54)
        background = round(panel, 14)
    }
    val calibrate = label("Set neutral position", 16f, mint, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        tap { tilt.calibrate(); toast("Neutral position saved for this orientation.") }
    }
    val threshold = label("", 14f, muted)
    fun showThreshold() {
        threshold.text = "Press at ${tilt.options.pressAngle}°  ·  Release at ${tilt.options.deadZone}°"
    }
    fun refresh() {
        val options = tilt.options
        showThreshold()
        calibrate.isEnabled = false
        calibrate.alpha = .45f
        preview.text = when {
            !tilt.available -> "Motion sensor unavailable"
            !options.enabled -> "Tilt is off"
            else -> "Hold your phone steady…"
        }
        if (!options.enabled) {
            tilt.stop()
            return
        }
        val started = tilt.start { delta, pad ->
            if (!calibrate.isEnabled) {
                calibrate.isEnabled = true
                calibrate.alpha = 1f
            }
            val direction = when (pad.y) {
                -1 -> listOf("↖", "↑", "↗")
                1 -> listOf("↙", "↓", "↘")
                else -> listOf("←", "Center", "→")
            }[pad.x + 1]
            val reading = "$direction   ·   X ${delta.right.roundToInt()}°   Y ${delta.down.roundToInt()}°"
            if (preview.text != reading) preview.text = reading
        }
        if (!started) preview.text = "Motion sensor unavailable"
    }

    fun toggle(title: String, checked: Boolean, available: Boolean = true, change: (Boolean) -> Unit) {
        sheet.control(Switch(this).apply {
            text = title
            textSize = 16f
            minHeight = dp(48)
            isChecked = checked
            isEnabled = available
            setOnCheckedChangeListener { _, on -> change(on) }
        })
    }
    fun motion(title: String, checked: Boolean, change: (Boolean) -> TiltOptions) {
        toggle(title, checked, tilt.available) { tilt.configure(change(it)); refresh() }
    }

    val refreshSliders = mutableListOf<() -> Unit>()
    fun slider(title: String, value: Int, maximum: Int, unit: String,
        group: LinearLayout? = null, minimum: Int = 1, step: Int = 1, current: (() -> Int)? = null, change: (Int) -> Unit) {
        fun add(view: android.view.View) {
            if (group == null) sheet.control(view) else group.addView(view, -1, -2)
        }
        val caption = label("$title   $value$unit", 15f)
        add(caption)
        add(SeekBar(this).apply {
            contentDescription = title
            max = (maximum - minimum) / step
            progress = (value - minimum) / step
            minimumHeight = dp(44)
            if (current != null) refreshSliders += {
                progress = (current() - minimum) / step
                caption.text = "$title   ${current()}$unit"
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val selected = minimum + progress * step
                    caption.text = "$title   $selected$unit"
                    change(selected)
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        })
    }

    val activeGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val movement = label("Ready", 17f, mint, true).apply {
        background = round(panel, 14)
        gravity = Gravity.CENTER
        minHeight = dp(50)
    }
    val teach = label("", 15f, mint, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
    }
    val reset = label("Reset jump calibration", 14f, muted).apply {
        gravity = Gravity.CENTER
        minHeight = dp(44)
    }
    val samples = mutableListOf<Float>()
    var learning = false
    var allowedAt = 0L
    fun calibrationControls() {
        val usable = active.options.jump != JumpKey.OFF && active.options.hold == JumpHold.MOTION
        teach.visibility = if (usable) android.view.View.VISIBLE else android.view.View.GONE
        reset.visibility = if (usable && !learning && active.profile != null)
            android.view.View.VISIBLE else android.view.View.GONE
        teach.text = when {
            learning -> "Cancel calibration"
            active.profile == null -> "Calibrate jump height"
            else -> "Recalibrate jump height"
        }
    }
    fun prompt() {
        movement.text = when (samples.size) {
            0 -> "Do one low hop · 1 of 2"
            1 -> "Pause, then repeat the low hop · 2 of 2"
            2 -> "Pause, then jump higher · 1 of 2"
            else -> "Pause, then repeat the higher jump · 2 of 2"
        }
    }
    fun previewMovement() {
        learning = false
        calibrationControls()
        val options = active.options
        activeGroup.visibility = if (options.enabled && active.available) android.view.View.VISIBLE else android.view.View.GONE
        if (!options.enabled || !active.available) return
        val ready = when {
            options.jump == JumpKey.OFF && !options.detectRun -> "Choose a jump or run control"
            options.jump == JumpKey.OFF -> "Ready · Try three steps"
            !options.detectRun -> "Ready · Try a jump"
            else -> "Ready · Try a jump or three steps"
        }
        var jumps = 0
        var wasJumping = false
        var pressedAt = 0L
        var heldFor = 0L
        movement.text = ready
        if (!active.start { state ->
            if (learning) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (state.jumping && !wasJumping && now >= allowedAt) {
                    samples.add(active.jumpScore)
                    allowedAt = now + 1000
                    if (samples.size < 4) prompt()
                    else {
                        val learned = JumpProfile.learn(samples[0], samples[1], samples[2], samples[3])
                        if (learned != null) active.setCalibration(learned)
                        learning = false
                        calibrationControls()
                        toast(if (learned == null) "Jumps too similar. Try again. Calibration unchanged."
                            else "Jump calibration saved")
                    }
                }
                wasJumping = state.jumping
                if (!learning) {
                    jumps = 0
                    movement.text = ready
                }
                return@start
            }
            if (state.jumping && !wasJumping) {
                jumps++
                pressedAt = android.os.SystemClock.elapsedRealtime()
            }
            if (!state.jumping && wasJumping) heldFor = android.os.SystemClock.elapsedRealtime() - pressedAt
            wasJumping = state.jumping
            val height = when {
                heldFor >= 500 -> "High"
                heldFor >= 200 -> "Medium"
                else -> "Low"
            }
            val pace = if (state.running) "Run" else "Walk"
            movement.text = when {
                state.jumping && state.running -> "Jump + Run"
                state.jumping -> "Jump · ${options.jump.label}"
                state.moving && jumps > 0 -> "$pace · ${state.cadence} steps/min\nLast jump · $height · ${heldFor} ms"
                state.running -> "Run · ${state.cadence} steps/min · ${options.run.label}"
                state.moving -> "Walk · ${state.cadence} steps/min"
                jumps > 0 -> "Jumps $jumps · $height · ${heldFor} ms"
                else -> ready
            }
        }) movement.text = "Accelerometer unavailable"
    }
    fun configureActive(value: ActiveOptions) {
        active.configure(value)
        previewMovement()
    }
    toggle("Active Play", active.options.enabled, active.available) {
        configureActive(active.options.copy(enabled = it))
    }
    if (!active.available) sheet.control(label("Active Play needs an accelerometer.", 14f, muted))
    sheet.control(activeGroup)
    var wizard: Sheet? = null
    val summary = label("", 14f, muted).apply { gravity = Gravity.CENTER }
    fun showProfile() {
        val pace = active.pace
        summary.text = if (pace == null) "Set neutral, jump height and three movement speeds"
            else "Walk ${pace.walk}   ·   Jog ${pace.jog}   ·   Run ${pace.run} steps/min"
    }
    if (tilt.available) {
        activeGroup.addView(label("Calibration wizard", 16f, panel, true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            background = round(mint, 14)
            tap {
                if (wizard != null) return@tap
                active.stop()
                tilt.stop()
                wizard = CalibrationWizard(this@settings, tilt, active) {
                    wizard = null
                    if (sheet.isShowing && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                        refreshSliders.forEach { it() }
                        showProfile()
                        refresh()
                        previewMovement()
                    }
                }.sheet.also { it.show() }
            }
        }, -1, -2)
        summary.setPadding(0, dp(8), 0, dp(12))
        showProfile()
        activeGroup.addView(summary, -1, -2)
    }
    activeGroup.addView(movement, -1, -2)
    teach.tap {
        if (learning) {
            active.stop()
            previewMovement()
        } else {
            samples.clear()
            learning = true
            allowedAt = android.os.SystemClock.elapsedRealtime() + 300
            calibrationControls()
            prompt()
        }
    }
    reset.tap {
        active.setCalibration(null)
        calibrationControls()
        toast("Jump calibration reset")
    }
    activeGroup.addView(teach, -1, -2)
    activeGroup.addView(reset, -1, -2)
    activeGroup.addView(label("Hold your phone securely near your chest. Jump or give it a quick upward lift. Take two gentle steps to walk. Jog faster to run. Tap a mapping to change it.", 14f, muted).apply {
        setPadding(0, dp(8), 0, dp(6))
    })
    val mappings = mutableListOf<() -> Unit>()
    fun mapping(title: String, current: () -> String, next: (ActiveOptions) -> ActiveOptions) {
        val row = label("", 16f, mint, true).apply {
            minHeight = dp(48)
            tap {
                configureActive(next(active.options))
                mappings.forEach { it() }
            }
        }
        mappings += { row.text = "$title   ·   ${current()}   ›" }
        activeGroup.addView(row, -1, -2)
    }
    activeGroup.addView(label("Use platformer controls  ·  A jump + B run", 15f, mint, true).apply {
        gravity = Gravity.CENTER
        background = round(panel, 14)
        minHeight = dp(48)
        tap {
            configureActive(active.options.platformer())
            mappings.forEach { it() }
            toast("Jump A · Run B · Automatic · Right")
        }
    }, -1, -2)
    mapping("Run mode", { active.options.runMode.label }) {
        it.copy(runMode = RunMode.entries[(it.runMode.ordinal + 1) % RunMode.entries.size])
    }
    mapping("Run button", { active.options.run.label }) {
        val next = RunKey.entries[(it.run.ordinal + 1) % RunKey.entries.size]
        val jump = if (next.name != it.jump.name) it.jump else if (next == RunKey.A) JumpKey.B else JumpKey.A
        it.copy(run = next, jump = jump)
    }
    mapping("Step direction", { active.options.direction.label }) {
        it.copy(direction = RunDirection.entries[(it.direction.ordinal + 1) % RunDirection.entries.size])
    }
    activeGroup.addView(label("Automatic adds the run button at your target pace. Always run adds it while moving. Manual leaves it to you. Tilt or touch to steer. Step direction applies when the phone is level.", 14f, muted).apply {
        setPadding(0, 0, 0, dp(10))
    })
    slider("Run threshold", active.options.threshold, 210, " steps/min", activeGroup, 90, 5, { active.options.threshold }) {
        configureActive(active.options.copy(threshold = it))
    }
    slider("Momentum", active.options.momentum, 1000, " ms", activeGroup, 250, 50, { active.options.momentum }) {
        configureActive(active.options.copy(momentum = it))
    }
    activeGroup.addView(label("Momentum keeps movement going between steps. A jump carries your pace through landing.", 14f, muted))
    mapping("Jump", { active.options.jump.label }) {
        it.copy(jump = JumpKey.entries[(it.jump.ordinal + 1) % JumpKey.entries.size]).distinctButtons()
    }
    mapping("Jump hold", { active.options.hold.label }) {
        it.copy(hold = JumpHold.entries[(it.hold.ordinal + 1) % JumpHold.entries.size])
    }
    mappings.forEach { it() }
    activeGroup.addView(label("Motion uses takeoff strength and airtime. Calibrate to match your low and high jumps. Choose High for a full press on every jump or Short for a quick tap.", 14f, muted).apply {
        setPadding(0, 0, 0, dp(10))
    })
    slider("Jump sensitivity", active.options.jumpSensitivity, 10, " / 10", activeGroup) {
        configureActive(active.options.copy(jumpSensitivity = it))
    }
    slider("Step sensitivity", active.options.stepSensitivity, 10, " / 10", activeGroup, current = { active.options.stepSensitivity }) {
        configureActive(active.options.copy(stepSensitivity = it))
    }
    activeGroup.visibility = android.view.View.GONE

    sheet.control(label("Controller feedback", 17f, mint, true))
    if (feedback.available) {
        val test = label("Test vibration", 16f, mint, true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            background = round(panel, 14)
            tap { feedback.pulse() }
        }
        fun updateTest() {
            test.isEnabled = feedback.options.rumble
            test.alpha = if (test.isEnabled) 1f else .45f
        }
        updateTest()
        toggle("Rumble", feedback.options.rumble) {
            feedback.configure(feedback.options.copy(rumble = it))
            updateTest()
        }
        slider("Rumble intensity", feedback.options.intensity, 100, "%") {
            feedback.configure(feedback.options.copy(intensity = it))
        }
        sheet.control(test)
        toggle("Native game rumble", feedback.options.native) {
            feedback.configure(feedback.options.copy(native = it))
        }
        toggle("Experimental impact detection", feedback.options.impacts) {
            feedback.configure(feedback.options.copy(impacts = it))
        }
        sheet.control(label("Rumble follows supported games. Impact detection also reacts to brief screen flashes and may miss hits or trigger on other effects.", 14f, muted))
        toggle("Button feedback", feedback.options.buttons) {
            feedback.configure(feedback.options.copy(buttons = it))
        }
    } else sheet.control(label("This device has no vibration motor.", 14f, muted))

    sheet.control(label("Motion", 17f, mint, true).apply { setPadding(0, dp(14), 0, 0) })
    motion("Tilt controls", tilt.options.enabled) { tilt.options.copy(enabled = it) }
    sheet.control(preview)
    if (tilt.available) {
        sheet.control(label("Hold the phone in your playing position and set neutral. Lower an edge to move that way. Touch the D-pad to take over.", 14f, muted).apply {
            setPadding(0, dp(10), 0, 0)
        })
        sheet.control(calibrate)
        if (tilt.enhancedAvailable) motion("Enhanced gyroscope tracking", tilt.options.enhanced) {
            tilt.options.copy(enhanced = it)
        }
        slider("Sensitivity", tilt.options.sensitivity, 10, " / 10") {
            tilt.configure(tilt.options.copy(sensitivity = it))
            showThreshold()
        }
        slider("Dead zone", tilt.options.deadZone, 15, "°") {
            tilt.configure(tilt.options.copy(deadZone = it))
            showThreshold()
        }
        sheet.control(threshold)
        motion("Left and right only", tilt.options.horizontalOnly) { tilt.options.copy(horizontalOnly = it) }
        motion("Invert up and down", tilt.options.invertY) { tilt.options.copy(invertY = it) }
    }
    val observer = object : DefaultLifecycleObserver {
        override fun onResume(owner: LifecycleOwner) { refresh(); previewMovement() }
        override fun onPause(owner: LifecycleOwner) { wizard?.dismiss(); tilt.stop(); active.stop(); feedback.stop() }
    }
    sheet.setOnShowListener { lifecycle.addObserver(observer) }
    sheet.setOnDismissListener {
        lifecycle.removeObserver(observer)
        wizard?.dismiss()
        active.stop()
        feedback.stop()
        tilt.stop()
        if (!isDestroyed && !isFinishing) done()
    }
    if (help != null) sheet.option("How to play", action = help)
    sheet.option("Done", mint) {}
    return sheet
}
