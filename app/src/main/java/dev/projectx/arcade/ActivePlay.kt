package dev.projectx.arcade

import kotlin.math.abs

internal enum class JumpKey(val label: String) { A("A"), B("B"), UP("Up"), OFF("Off") }
internal enum class JumpHold(val label: String) {
    MOTION("Motion"), HIGH("High · 700 ms"), SHORT("Short · 100 ms")
}

internal enum class RunMode(val label: String) { AUTO("Automatic"), ALWAYS("Always run"), MANUAL("Manual") }
internal enum class RunKey(val label: String) { B("B"), A("A"), NONE("None") }
internal enum class RunDirection(val label: String, val x: Int, val y: Int) {
    RIGHT("Right", 1, 0), LEFT("Left", -1, 0), UP("Up", 0, -1), DOWN("Down", 0, 1),
    MANUAL("Manual", 0, 0)
}

internal data class ActiveOptions(
    val enabled: Boolean = false,
    val jump: JumpKey = JumpKey.A,
    val direction: RunDirection = RunDirection.RIGHT,
    val run: RunKey = RunKey.B,
    val jumpSensitivity: Int = 5,
    val stepSensitivity: Int = 5,
    val hold: JumpHold = JumpHold.MOTION,
    val runMode: RunMode = RunMode.AUTO,
    val threshold: Int = 175,
    val momentum: Int = 500
) {
    // A held run key cannot generate another down edge for a jump.
    fun distinctButtons(): ActiveOptions = when {
        jump == JumpKey.A && run == RunKey.A -> copy(run = RunKey.B)
        jump == JumpKey.B && run == RunKey.B -> copy(run = RunKey.A)
        else -> this
    }

    val runMask get() = when (run) { RunKey.A -> 1; RunKey.B -> 2; RunKey.NONE -> 0 }
    val detectRun get() = direction != RunDirection.MANUAL || (run != RunKey.NONE && runMode != RunMode.MANUAL)

    fun platformer() = copy(jump = JumpKey.A, run = RunKey.B, direction = RunDirection.RIGHT,
        runMode = RunMode.AUTO, hold = JumpHold.MOTION)
}

internal data class ActiveInput(val x: Int = 0, val y: Int = 0, val buttons: Int = 0, val alwaysRun: Int = 0) {
    // A finger on the D-pad owns both axes. Otherwise tilt can steer a run.
    fun merge(touch: ActiveInput, touchingPad: Boolean, tiltX: Int, tiltY: Int): ActiveInput {
        val horizontal = if (touchingPad) touch.x else if (tiltX != 0) tiltX else x
        val vertical = if (touchingPad) touch.y else if (y != 0) y else tiltY
        val extra = if (horizontal != 0 || vertical != 0) alwaysRun else 0
        return ActiveInput(horizontal, vertical, buttons or touch.buttons or extra)
    }

    companion object {
        val idle = ActiveInput()
    }
}

internal data class Movement(val jumping: Boolean = false, val running: Boolean = false, val cadence: Int = 0) {
    val moving get() = cadence > 0 || running
    fun map(options: ActiveOptions, previousX: Int = 0): ActiveInput {
        if (!options.enabled) return ActiveInput.idle
        val direction = if (moving) options.direction else RunDirection.MANUAL
        val jump = if (jumping) options.jump else JumpKey.OFF
        val run = if (running && options.runMode != RunMode.MANUAL) options.run else RunKey.NONE
        val a = if (jump == JumpKey.A || run == RunKey.A) 1 else 0
        val b = if (jump == JumpKey.B || run == RunKey.B) 2 else 0
        val x = if (moving && jumping && previousX != 0) previousX else direction.x
        return ActiveInput(x, if (jump == JumpKey.UP) -1 else direction.y, a or b,
            if (options.runMode == RunMode.ALWAYS) options.runMask else 0)
    }
}

/** Acceleration magnitude in m/s² includes gravity. All timestamps are monotonic milliseconds. */
internal class MovementDetector(private val options: ActiveOptions) {
    var profile: JumpProfile? = null
    private val takeoff = Takeoff()
    var jumpScore = 0f
        private set
    private var heavySince = -1L
    private var gentleArmed = false
    private var lastGentle = -1500L
    private var pendingGentle = false
    private var pendingQuick = false
    private var gentleBlockedUntil = 0L
    private var settleUntil = 0L
    private var gentleUntil = 0L
    private var gentlePace = 0
    private var first = -1L
    private var last = -1L
    private var filtered = 9.81f
    private var armed = false
    private var lastStep = -1000L
    private var interval = 0L
    private var fastSteps = 0
    private var steps = 0
    private var launch = -1000L
    private var lightSince = -1L
    private var lightMin = Float.MAX_VALUE
    private var jumpStarted = 0L
    private var trackingLift = false
    private var jumpUntil = 0L
    private var movingFrom = 0L
    private var movingUntil = 0L
    private var cadence = 0
    private var sprint = false
    private var sprintUntil = 0L
    private var nextJump = 0L
    private var awaitingLanding = false

    fun state(now: Long): Movement {
        val moving = now >= movingFrom && now < movingUntil
        val pace = when {
            moving -> cadence
            now < gentleUntil -> gentlePace
            else -> 0
        }
        return Movement(now < jumpUntil, moving && (sprint || now < sprintUntil), pace)
    }

    // Track smaller, slower oscillations separately. They can supply a
    // direction, but never count toward the two fast strides that engage B.
    private fun gentleStep(now: Long, magnitude: Float) {
        if (!options.detectRun || options.stepSensitivity <= 5) return
        // Even an under-threshold hop has a low-force phase. Don't join
        // the push and rebound into a walk if it never became a jump.
        if (options.jump != JumpKey.OFF && magnitude < 7.5f && now >= gentleUntil &&
            now - lastGentle <= 350) {
            clearGentlePair(now)
        }
        if (now < gentleBlockedUntil) return
        if (pendingGentle && magnitude >= (if (pendingQuick) 18f else 13f)) pendingGentle = false
        val limit = 12.7f - .55f * (options.stepSensitivity - 5)
        // Wait for a return to neutral before starting movement.
        if (pendingGentle) {
            if (now - lastGentle > 260) pendingGentle = false
            else if (magnitude <= 10.4f && now - launch > 190) {
                gentleUntil = lastGentle + maxOf(options.momentum.toLong(), 60000L / gentlePace + 155)
                pendingGentle = false
            }
        }
        if (filtered < 9.5f) gentleArmed = true
        val gap = now - lastGentle
        if (!gentleArmed || filtered < limit || gap < 350) return
        gentleArmed = false
        lastGentle = now
        if (gap > 1000) return
        gentlePace = (60000.0 / gap + .5).toInt()
        pendingQuick = false
        pendingGentle = now >= gentleUntil && options.jump != JumpKey.OFF
        if (!pendingGentle) gentleUntil = now + maxOf(options.momentum.toLong(), gap + 155)
    }

    private fun clearGentlePair(now: Long) {
        gentleArmed = false
        pendingGentle = false
        lastGentle = now - 1100
        gentleBlockedUntil = now + 320
    }

    private fun step(now: Long, magnitude: Float, jumpThreshold: Float) {
        val possibleJump = options.jump != JumpKey.OFF && magnitude >= jumpThreshold
        val gap = now - lastStep
        lastStep = now
        val moving = now >= movingFrom && now < movingUntil
        val landing = moving && (awaitingLanding || now < jumpUntil)
        awaitingLanding = false
        if (landing) {
            // Keep the pre-jump pace until the next complete stride.
            steps = 3
        } else {
            val consistent = abs(gap - interval) <= interval * .35f
            steps = when {
                gap !in 265..1000 -> 1
                steps >= 3 -> 3  // A slower stride can arrive just after momentum expired.
                steps >= 2 && !consistent -> 2
                else -> steps + 1
            }
            // Smooth small timing differences but react immediately to deliberate pace changes.
            interval = if (steps >= 3 && consistent) (interval + gap) / 2 else gap
        }
        // One short interval can be a bounce or takeoff. Require two fast
        // intervals before switching from walking to holding the run button.
        if (!landing) {
            fastSteps = if (steps >= 2 && gap * options.threshold <= 60000) minOf(2, fastSteps + 1) else 0
        }
        if (!options.detectRun || now < settleUntil) return
        // Start walking on a quick pair once the push has eased. Still
        // require two fast intervals to engage the run button.
        if (steps < 3) {
            if (steps == 2 && gap <= 440 && !moving && options.stepSensitivity > 5 && now - gap >= gentleBlockedUntil &&
                (settleUntil == 0L || now - gap >= settleUntil + 200) && magnitude < 18f) {
                gentlePace = (60000.0 / gap + .5).toInt()
                lastGentle = now
                pendingQuick = true
                pendingGentle = true
            }
            return
        }
        cadence = (60000.0 / interval + .5).toInt()
        // A lower exit threshold prevents repeated presses when hovering at the cutoff.
        // A forceful push can look like the third stride. Hold only a new
        // start briefly while the jump detector checks for unloading.
        if (!moving) movingFrom = if (possibleJump && magnitude >= 18f && now >= gentleUntil) now + 200 else now
        val wasRunning = moving && sprint
        val cutoff = options.threshold - if (wasRunning) 8 else 0
        sprint = options.run != RunKey.NONE && when (options.runMode) {
            RunMode.AUTO -> if (landing) wasRunning else cadence >= cutoff && (wasRunning || fastSteps >= 2)
            RunMode.ALWAYS -> true
            RunMode.MANUAL -> false
        }
        // A late takeoff can look like a slower step. Allow time for unloading
        // to confirm the jump before dropping B, even with high jump sensitivity.
        sprintUntil = if (possibleJump && wasRunning && !sprint) now + 240 else 0L
        // Allow a slightly late stride without releasing direction between steps.
        val grace = if (options.stepSensitivity > 5) 165L else 80L
        val timeout = maxOf(options.momentum.toLong(), interval + grace)
        movingUntil = maxOf(movingUntil, now + timeout)
    }

    fun sample(now: Long, magnitude: Float): Movement {
        if (!options.enabled || !magnitude.isFinite() || now <= last) return state(maxOf(0L, now, last))
        if (first < 0 || now - last > 250) {
            first = now
            filtered = magnitude
            lastStep = now - 1000
            launch = lastStep
            steps = 0
            fastSteps = 0
            gentleArmed = false
            lastGentle = now - 1500
            gentleUntil = 0
            pendingGentle = false
            gentleBlockedUntil = 0
            settleUntil = 0
            armed = false
            lightSince = -1
            movingFrom = 0
            movingUntil = 0
            sprintUntil = 0
            jumpUntil = 0
            trackingLift = false
            nextJump = 0
            awaitingLanding = false
        }
        val dt = now - last
        last = now
        takeoff.add(now, dt, magnitude)
        filtered += (magnitude - filtered) * (dt.toFloat() / (dt + 18f))
        if (trackingLift) {
            // A single sideways jolt should not cut a sustained jump short.
            val elapsed = now - jumpStarted
            if (magnitude < 8f) heavySince = -1
            else if (heavySince < 0) heavySince = now
            if (now >= jumpUntil || elapsed >= 180 || (heavySince >= 0 && now - heavySince >= 30)) {
                trackingLift = false
            } else if (heavySince < 0 && elapsed >= 75) {
                holdJump(if (elapsed >= 125) 700 else 300)
                if (elapsed >= 125) trackingLift = false
            }
        }
        if (now - first < 300) return state(now)

        val jumpThreshold = 19.5f - .65f * options.jumpSensitivity
        // A takeoff and landing must not form a gentle pair. Strong steps
        // can rebuild a rhythm from scratch, but an impact cannot extend
        // an existing run or start movement during the landing window.
        if (now >= settleUntil) gentleStep(now, magnitude)
        if (filtered < 10.2f) armed = true
        // A quieter footfall can maintain a rhythm once established.
        val maintaining = now >= movingFrom && now < movingUntil && options.stepSensitivity > 5
        val stepLimit = 14.2f - .30f * options.stepSensitivity - if (maintaining) .65f else 0f
        if (armed && filtered >= stepLimit && now - lastStep >= 265) {
            armed = false
            if (now >= settleUntil || now >= movingUntil) {
                step(now, magnitude, jumpThreshold)
            }
        }
        if (now < nextJump) return state(now)
        // Look for takeoff on the raw signal: filtering short dips a second
        // time used to delay or suppress jumps, especially during a run.
        if (now >= jumpUntil + 40 && options.jump != JumpKey.OFF &&
            (filtered >= jumpThreshold || magnitude >= jumpThreshold + 1.5f)) {
            launch = now
            lightSince = -1
        }
        val lightLimit = 4.5f + .23f * options.jumpSensitivity
        if (now - launch <= 190 && magnitude < lightLimit) {
            if (lightSince < 0) {
                lightSince = now
                lightMin = magnitude
            }
            lightMin = minOf(lightMin, magnitude)
            // Running can briefly unload the phone on every stride. Require
            // sustained lift, or a deeper dip, before interrupting that rhythm.
            val inStride = now < movingUntil || now < gentleUntil || (steps >= 2 && now - lastStep <= 200)
            val minLift = when {
                !inStride || (lightMin < 3.5f && options.jumpSensitivity == 10) -> 15L
                lightMin < 3.5f -> 35L
                else -> 75L
            }
            if (now - lightSince >= minLift && lightMin < lightLimit - 1f) {
                // Never pair a takeoff with its landing or the next jump.
                // Retain only an established pace and its release deadline.
                if (now < movingFrom) movingUntil = 0
                awaitingLanding = now < movingUntil
                armed = false
                clearGentlePair(now)
                steps = 0
                fastSteps = 0
                lastStep = now - 1100
                settleUntil = now + 400
                jumpStarted = now
                jumpScore = takeoff.score(now)
                val personal = profile?.hold(jumpScore)
                // Use takeoff immediately for strong pushes. For comparable
                // takeoffs, sustained flight can still lengthen a single press.
                val duration = when (options.hold) {
                    JumpHold.SHORT -> 100L
                    JumpHold.HIGH -> 700L
                    JumpHold.MOTION -> personal ?: if (jumpScore >= 1.25f) 700L else 100L
                }
                trackingLift = options.hold == JumpHold.MOTION && personal == null &&
                    duration == 100L && jumpScore >= .6f
                heavySince = -1
                holdJump(duration)
                launch = now - 1000
                lightSince = -1
            }
        } else lightSince = -1
        return state(now)
    }

    private fun holdJump(duration: Long) {
        jumpUntil = jumpStarted + duration
        nextJump = jumpStarted + 270
        if (gentleUntil > jumpStarted) {
            gentleUntil = maxOf(gentleUntil, jumpStarted + options.momentum + 140, jumpUntil + 100)
        }
        if (movingUntil > jumpStarted) {
            if (jumpStarted < sprintUntil) sprint = true
            movingUntil = maxOf(movingUntil, jumpStarted + options.momentum + 140, jumpUntil + 100)
        }
    }
}
