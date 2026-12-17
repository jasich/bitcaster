package dev.projectx.arcade

import android.os.SystemClock.elapsedRealtime
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import kotlin.math.abs
import kotlin.math.roundToInt

/** All measurements are drafts until the player accepts the live test. */
internal class CalibrationWizard(
    private val owner: ComponentActivity, private val tilt: TiltSensor, private val active: ActiveSensor,
    private val closed: () -> Unit
) {
    val sheet = Sheet(owner, "Calibrate Active Play")
    private val titles = listOf("Neutral position", "Jump height", "Walk", "Jog", "Run", "Live test")
    private val title = owner.label("", 18f, mint, true)
    private val guide = owner.label("", 15f, muted)
    private val meter = owner.label("", 18f, mint, true)
    private val detail = owner.label("", 14f, muted)
    private val primary = owner.label("", 16f, panel, true)
    private val back = owner.label("", 15f, mint, true)
    private var stage = 0
    private var neutral: NeutralPosition? = null
    private var jumps: JumpProfile? = null
    private val recordings = mutableListOf<StrideRecording>()
    private var pace: PaceProfile? = null
    private var draft = active.options
    private var timer: Runnable? = null

    init {
        sheet.setCanceledOnTouchOutside(false)
        sheet.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        listOf(title, guide, meter, detail, primary, back).forEach {
            it.setPadding(owner.dp(10), owner.dp(9), owner.dp(10), owner.dp(9))
            sheet.control(it)
        }
        meter.apply {
            gravity = Gravity.CENTER
            minHeight = owner.dp(76)
            background = owner.round(panel, 14)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        for (button in listOf(primary, back)) {
            button.gravity = Gravity.CENTER
            button.minHeight = owner.dp(48)
        }
        primary.background = owner.round(mint, 14)
        sheet.option("Cancel") {}
        sheet.setOnDismissListener { stop(); closed() }
        sheet.setOnShowListener { showStage(0) }
    }

    private fun stop() {
        timer?.let { meter.removeCallbacks(it) }
        timer = null
        active.stop()
        tilt.stop()
    }

    private fun action(text: String, click: () -> Unit) {
        primary.text = text
        primary.visibility = View.VISIBLE
        primary.tap(click)
    }

    private fun retry(message: String) {
        stop()
        meter.text = message
        action("Try again") { showStage(stage) }
    }

    private fun showStage(index: Int) {
        stop()
        stage = index
        title.text = if (stage == 5) titles.last() else "Step ${stage + 1} of 5   ·   ${titles[stage]}"
        detail.text = "Your saved settings stay in place until you finish."
        back.visibility = if (stage == 0) View.GONE else View.VISIBLE
        back.text = if (stage == 5) "Repeat run" else "Back"
        back.tap { showStage(stage - 1) }
        primary.visibility = View.GONE
        meter.text = "Waiting for sensor…"
        when (stage) {
            0 -> center()
            1 -> jump()
            5 -> test()
            else -> stride()
        }
    }

    private fun center() {
        guide.text = "Hold the phone in your usual playing position. Keep it steady for one second, then set neutral for this orientation."
        var anchor: NeutralPosition? = null
        var since = 0L
        if (!tilt.start { _, _ ->
            val pos = tilt.position ?: return@start
            val delta = anchor?.let { pos.angles.relativeTo(it.angles) }
            if (delta == null || pos.rotation != anchor?.rotation || abs(delta.down) > 3 || abs(delta.right) > 3) {
                anchor = pos
                since = elapsedRealtime()
                primary.visibility = View.GONE
            }
            val ready = elapsedRealtime() - since >= 1000
            val angles = pos.angles
            val reading = "X ${angles.right.roundToInt()}°    Y ${angles.down.roundToInt()}°\n" +
                if (ready) "Steady" else "Hold still…"
            if (meter.text != reading) meter.text = reading
            if (ready && primary.visibility != View.VISIBLE) action("Set neutral") {
                neutral = tilt.position ?: return@action
                showStage(1)
            }
        }) retry("Tilt sensor unavailable")
    }

    private fun jump() {
        guide.text = "Hold the phone securely near your chest. Do two low hops, then two higher jumps. Pause between each. You can also use short and tall upward lifts."
        val scores = mutableListOf<Float>()
        var allowed = elapsedRealtime() + 700
        var held = false
        meter.text = "Low hop   ·   1 of 2"
        action("Restart jumps") { showStage(1) }
        detail.text = "If a jump is missed, pause and try again. You can adjust jump sensitivity in Settings."
        val config = active.options.copy(jump = JumpKey.A, hold = JumpHold.SHORT, direction = RunDirection.MANUAL, run = RunKey.NONE)
        if (!active.start(config, null) { state ->
            val pressed = state.jumping && !held
            held = state.jumping
            if (!pressed || elapsedRealtime() < allowed) return@start
            scores.add(active.jumpScore)
            allowed = elapsedRealtime() + 1000
            meter.text = when (scores.size) {
                1 -> "Pause, then low hop   ·   2 of 2"
                2 -> "Pause, then high jump   ·   1 of 2"
                3 -> "Pause, then high jump   ·   2 of 2"
                else -> "Four jumps recorded"
            }
            if (scores.size == 4) {
                jumps = JumpProfile.learn(scores[0], scores[1], scores[2], scores[3])
                if (jumps == null) retry("Jumps too similar or inconsistent")
                else {
                    active.stop()
                    action("Continue to walking") { showStage(2) }
                }
            }
        }) retry("Accelerometer unavailable")
    }

    private fun stride() {
        while (recordings.size > stage - 2) recordings.removeAt(recordings.lastIndex)
        val previous = recordings.lastOrNull()?.cadence()
        val name = titles[stage]
        guide.text = "$name in place with the phone near your chest. Start moving during the countdown and keep a steady rhythm for six seconds."
        meter.text = previous?.let { "Previous pace   ·   $it steps/min\nGo a little faster" } ?: "Start at a comfortable walk"
        action("Start ${name.lowercase()}") {
            primary.visibility = View.GONE
            val recording = StrideRecording()
            val start = elapsedRealtime() + 2000
            if (!active.start(record = { time, value ->
                if (time in start until start + 6000) recording.add(time, value)
            }) {}) {
                retry("Accelerometer unavailable")
                return@action
            }
            val tick = object : Runnable {
                override fun run() {
                    val t = elapsedRealtime() - start
                    when {
                        t < 0 -> meter.text = "Get ready   ·   ${(-t + 999) / 1000}"
                        t < 6000 -> meter.text = "$name   ·   ${(6999 - t) / 1000} s"
                        else -> { finishStride(recording); return }
                    }
                    meter.postDelayed(this, 200)
                }
            }
            timer = tick
            tick.run()
        }
    }

    private fun finishStride(recording: StrideRecording) {
        stop()
        val rate = recording.cadence() ?: return retry("No steady rhythm detected. Keep the phone moving with your steps.")
        val previous = recordings.lastOrNull()?.cadence() ?: 0
        if (stage == 2 && rate > 185) return retry("$rate steps/min · Try a slower walk")
        if (stage == 3 && rate > 205) return retry("$rate steps/min · Leave room to run faster")
        if (rate < previous + (if (stage == 4) 15 else 10) || stage == 3 && rate < 80)
            return retry("$rate steps/min · Try a faster pace or go back and slow the previous one")
        recordings.add(recording)
        if (stage == 4) {
            val rates = recordings.map { it.cadence()!! }
            val learned = PaceProfile.learn(rates[0], rates[1], rates[2])
                ?: return retry("Paces too close. Try a slower jog or a faster run.")
            pace = learned
            draft = active.options.copy(threshold = learned.threshold, momentum = learned.momentum)
            val best = learned.sensitivity(recordings, draft)
            if (best == null) {
                retry("Couldn’t match all three paces. Keep a consistent grip and use distinct speeds.")
                back.text = "Repeat from walking"
                back.tap { showStage(2) }
                return
            }
            draft = draft.copy(stepSensitivity = best)
        }
        meter.text = "${titles[stage]}   ·   $rate steps/min"
        action(if (stage == 4) "Try live controls" else "Continue to ${titles[stage + 1].lowercase()}") { showStage(stage + 1) }
    }

    private fun test() {
        val learned = checkNotNull(pace)
        guide.text = "Walk ${learned.walk}   ·   Jog ${learned.jog}   ·   Run ${learned.run} steps/min\nTry tilting, stepping and jumping. This test previews automatic movement and variable jump height."
        detail.text = "Run threshold ${draft.threshold} steps/min   ·   Momentum ${draft.momentum} ms\nStep sensitivity ${draft.stepSensitivity}/10\nApplies to all games. Your button mappings and modes stay unchanged."
        var axes = ""
        var motion = "Still"
        var lastJump = ""
        var pressed = 0L
        fun render() {
            val reading = "$motion$lastJump\n$axes"
            if (meter.text != reading) meter.text = reading
        }
        if (!tilt.start { _, _ ->
            val pos = tilt.position ?: return@start
            val center = checkNotNull(neutral)
            if (pos.rotation != center.rotation) {
                retry("Return to your starting orientation")
                return@start
            }
            val offset = pos.angles.relativeTo(center.angles)
            axes = "X ${offset.right.roundToInt()}°    Y ${offset.down.roundToInt()}°"
            render()
        }) return retry("Tilt sensor unavailable")
        // Show the learned gestures even if a game mapping is disabled or held manually.
        val preview = draft.platformer().copy(hold = JumpHold.MOTION)
        if (!active.start(preview, jumps) { state ->
            if (state.jumping && pressed == 0L) pressed = elapsedRealtime()
            if (!state.jumping && pressed != 0L) {
                val duration = elapsedRealtime() - pressed
                lastJump = "   ·   " + when {
                    duration >= 500 -> "High jump"
                    duration >= 200 -> "Medium jump"
                    else -> "Low jump"
                }
                pressed = 0
            }
            motion = when {
                state.jumping && state.running -> "Run + jump"
                state.jumping -> "Jump"
                state.running -> "Run ${state.cadence}/min"
                state.moving -> "${learned.label(state.cadence).let { if (it == "Run") "Jog" else it }} ${state.cadence}/min"
                else -> "Still"
            }
            if (state.jumping) lastJump = ""
            render()
        }) return retry("Accelerometer unavailable")
        action("Save calibration") {
            if (tilt.position?.rotation != neutral?.rotation) {
                retry("Return to your starting orientation")
                return@action
            }
            tilt.saveNeutral(checkNotNull(neutral))
            active.saveCalibration(checkNotNull(jumps), learned, draft.stepSensitivity)
            sheet.dismiss()
            owner.toast("Active Play calibration saved")
        }
    }
}
