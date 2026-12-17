package dev.projectx.arcade

import kotlin.math.max
import kotlin.math.min

/** All measurements, including insets, are in dp. */
data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right get() = x + w
    val bottom get() = y + h
    val cx get() = x + w / 2
    val cy get() = y + h / 2
    fun contains(px: Float, py: Float) = px in x..right && py in y..bottom
}

data class PadLayout(
    val wide: Boolean, val screen: Box, val bezel: Box, val pad: Box, val b: Box,
    val a: Box, val select: Box, val start: Box, val menu: Box,
) {
    val controls = listOf(pad, b, a, select, start, menu)

    companion object {
        /**
         * safe is the window minus the stable system bars, navigation gestures and cutouts.
         * aspect is the game picture's width / height. top is the first row the bezel may use (clear of the screws).
         * window is the whole window: in landscape the screen isn't touched, so it may use the height the hidden
         * status bar and gesture bar keep free, inside the shell's rim.
         *
         * Portrait: the screen spans the width at the game's own shape. The d-pad and A/B share one row with
         * SELECT · ••• · START just below, each lever under its own control; that group is centred in the
         * height left under the screen. Landscape: the screen fills the height and the two columns
         * mirror each other (••• opposite the speaker, SELECT under the d-pad, START under A/B).
         */
        fun fit(safe: Box, aspect: Float = 4f / 3, top: Float = 0f, window: Box? = null, buttonRise: Float = 0f): PadLayout {
            val wide = safe.w > safe.h
            val x = safe.x + 16f
            val y = safe.y + 16f
            val w = (safe.w - 32f).coerceAtLeast(1f)
            val h = (safe.h - 32f).coerceAtLeast(1f)
            // Only scale below phone-size windows, e.g. split screen.
            val s = minOf(1f, w / (if (wide) 480 else 288), h / (if (wide) 258 else 460))
            val head = 24 * s
            val foot = 10 * s
            val lip = 6 * s
            val leverW = 78 * s
            val leverH = 48 * s
            fun centered(cx: Float, cy: Float, width: Float, height: Float) =
                Box(cx - width / 2, cy - height / 2, width, height)
            /** The largest A/B pair (key size, gap) that fits [room] across, next to a d-pad of size [d]. */
            fun keys(room: Float, d: Float): Pair<Float, Float> {
                val key = minOf(84 * s, (room - 2 * s) / 2, (d - 2 * s) / 2)
                return key to minOf(14 * s, room - 2 * key, d - 2 * key).coerceAtLeast(0f)
            }

            if (wide) {
                val tall = h - 2 * (leverH + 10 * s)
                // The screen comes first: the columns give up size, down to a 150dp d-pad, to keep its shape.
                // Each column keeps 16dp around its controls so their rings clear the bezel and the rim.
                val column = 182 * s
                val frameTop = if (window != null) min(y, window.y + 14f) else y
                val frameH = (if (window != null) max(y + h, window.bottom - 14f) else y + h) - frameTop
                val screenH = frameH - head - foot
                val screenW = min(screenH * aspect, w - 2 * column - 2 * lip - 16 * s).coerceAtLeast(1f)
                val frameW = screenW + 2 * lip
                val bezel = Box(safe.cx - frameW / 2, frameTop, frameW, frameH)
                val screen = Box(bezel.x + lip, bezel.y + head, screenW, screenH)
                val side = (w - frameW) / 2
                val left = x + side / 2
                val right = x + w - side / 2
                val d = minOf(186 * s, tall, side - 32 * s)
                val (key, gap) = keys(side - 32 * s, d)
                val cy = y + h / 2
                val offset = (key + gap) / 2
                val pad = centered(left, cy, d, d)
                val a = centered(right + offset, cy - key * buttonRise, key, key)
                val b = centered(right - offset, cy + key * buttonRise, key, key)
                val select = centered(left, y + h - leverH / 2, leverW, leverH)
                val start = centered(right, y + h - leverH / 2, leverW, leverH)
                val menu = centered(right, y + leverH / 2, 76 * s, leverH)
                return PadLayout(true, screen, bezel, pad, b, a, select, start, menu)
            }

            // Outer margin keeps the key rings off the shell's rim; the middle gap keeps B off the d-pad ring.
            val d = minOf(176 * s, max(150 * s, (w - 56 * s) * .5f))
            val key = minOf(80 * s, max(64 * s, (w - 68 * s - d) / 2), (d - 2 * s) / 2)
            val gap = minOf(12 * s, w - d - 2 * key - 1).coerceAtLeast(0f)
            val bank = 2 * key + gap
            val free = (w - d - bank).coerceAtLeast(0f)
            val inset = min(free * .3f, max(14 * s, free * .2f))
            val padX = x + inset + d / 2
            val bankX = x + w - inset - bank / 2
            val row = max(d, key * 1.64f)
            // The d-pad row and the levers under it form one group, like the controls on a handheld.
            val group = row + 28 * s + leverH

            // The bezel sits just inside the shell's inner rim.
            val edge = max(11 * s, 8 - 5 * s)
            val frameW = safe.w - 2 * edge
            val screenW = frameW - 2 * 5 * s
            val bezelY = maxOf(safe.y + 8 * s, top).coerceAtMost(y)
            val room = y + h - group - 14 * s - bezelY
            val screenH = min(screenW / aspect, room - head - foot).coerceAtLeast(1f)
            val bezel = Box(safe.x + edge, bezelY, frameW, screenH + head + foot)
            val screen = Box(bezel.x + 5 * s, bezel.y + head, screenW, screenH)
            // Centre the group in what is left, a little low so thumbs rest naturally.
            val spare = (y + h - bezel.bottom - group).coerceAtLeast(14 * s)
            val cy = bezel.bottom + spare * .7f + row / 2
            val leverY = cy + row / 2 + 28 * s + leverH / 2
            val menu = centered(safe.cx, leverY, 76 * s, leverH)
            val select = centered(min(padX, menu.x - 8 * s - leverW / 2), leverY, leverW, leverH)
            val start = centered(max(bankX, menu.right + 8 * s + leverW / 2), leverY, leverW, leverH)
            val offset = (key + gap) / 2
            val pad = centered(padX, cy, d, d)
            val a = centered(bankX + offset, cy - key * buttonRise, key, key)
            val b = centered(bankX - offset, cy + key * buttonRise, key, key)
            return PadLayout(false, screen, bezel, pad, b, a, select, start, menu)
        }
    }
}
