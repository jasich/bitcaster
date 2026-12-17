package dev.projectx.arcade

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.graphics.withScale

internal fun Context.housing() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    intArrayOf(0xff212234.toInt(), 0xff0c0d18.toInt())).apply {
    cornerRadius = dp(21).toFloat()
    setStroke(dp(1), 0xff8c80ac.toInt())
}

internal fun Context.hardwareKey(title: String, primary: Boolean = false) =
    label(title, 16f, if (primary) 0xff092735.toInt() else Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        val colors = if (primary) intArrayOf(0xffadfff1.toInt(), mint, 0xff36cfbc.toInt())
            else intArrayOf(0xff524e69.toInt(), 0xff363348.toInt(), 0xff272538.toInt())
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), if (primary) Color.WHITE else 0xff8d86a9.toInt())
        }
        elevation = dp(3).toFloat()
    }

internal abstract class Instrument(context: Context) : View(context) {
    private val brush = Circuit()
    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        canvas.withScale(density, density, 0f, 0f) {
            brush.draw(canvas) { paint(width / density, height / density) }
        }
    }
    abstract fun Circuit.paint(w: Float, h: Float)
}

internal class ConsoleMark(context: Context) : Instrument(context) {
    override fun Circuit.paint(w: Float, h: Float) {
        val cy = h / 2
        dot(21f, cy, 7f, 0xff070812)
        glow(21f, cy, 13f, 0x8862ffe0)
        dot(21f, cy, 3.4f, mint.toLong())
        label("P1", 41f, cy, 12f, mint.toLong(), true)
        mark(w / 2, cy, 18f)
    }
}

internal class SearchKey(context: Context) : Instrument(context) {
    override fun Circuit.paint(w: Float, h: Float) = at(w / 2, h / 2) {
        dot(-2f, -2f, 7.2f, 0xfff5f2ff, 2.3f)
        line(3f, 3f, 9.5f, 9.5f, 0xfff5f2ff, 2.5f)
    }
}

internal class EmptySlot(context: Context) : Instrument(context) {
    override fun Circuit.paint(w: Float, h: Float) = at(w / 2, h / 2, minOf(h / 230, w / 300)) {
        glow(0f, -18f, 138f, 0x808361ff)
        for (side in intArrayOf(-1, 1)) at(0f, 0f) {
            c.scale(side.toFloat(), 1f)
            for (i in 0..3) {
                val x = 101f + 7 * i
                val y = -49f + i * 9
                line(49f, y, x - 24, y, 0x99cbb6ff, 1.5f)
                line(x - 24, y, x, y + 24, 0x99cbb6ff, 1.5f)
                line(x, y + 24, x, 53f, 0x99cbb6ff, 1.5f)
                dot(x, 54f, 3f, 0xffc5acfb)
            }
        }
        box(-50f, 22f, 100f, 22f, 2f, 0xff1d3140)
        repeat(19) { box(-46f + it * 5, 34f, 3f, 9f, .3f, 0xffffce71) }
        box(-67f, -97f, 134f, 132f, 10f, 0xff241946)
        box(-67f, -100f, 134f, 129f, 9f, shader = fade(-100f, 129f, 0xffb49cff, 0xff7654de, 0xff472899))
        box(-67f, -100f, 134f, 129f, 9f, 0xffe4d9ff, 1.5f)
        repeat(3) { box(-43f, -91f + it * 6, 86f, 3f, 1f, 0xff372673) }
        box(-52f, -67f, 104f, 75f, 4f, 0xff191634)
        listOf(0xff9774ff, 0xffff8566, 0xffffd857).forEachIndexed { i, color ->
            line(-51f, -14f + i * 8, 51f, -58f + i * 8, color, 6f)
        }
        box(-20f, -50f, 40f, 40f, 6f, 0xff131126)
        box(-20f, -50f, 40f, 40f, 6f, mint.toLong(), 1.5f)
        box(-11f, -33f, 22f, 6f, 1f, mint.toLong())
        box(-3f, -41f, 6f, 22f, 1f, mint.toLong())
        box(-116f, 61f, 232f, 27f, 6f, 0xff0d0b19)
        box(-116f, 61f, 232f, 27f, 6f, 0xffc4b8fc, 2f)
        repeat(32) { box(-94f + it * 6, 75f, 3f, 7f, .5f, 0xffb8956c) }
        repeat(2) { i ->
            line(-8f, 94f + i * 9, 0f, 99f + i * 9, mint.toLong(), 2.6f)
            line(0f, 99f + i * 9, 8f, 94f + i * 9, mint.toLong(), 2.6f)
        }
    }
}

/** Cast symbol: an outline while games play on the phone, filled and lit once a TV is connected. */
internal class CastKey(context: Context) : Instrument(context) {
    private var tv: String? = null
    override fun Circuit.paint(w: Float, h: Float) =
        cast(w / 2, h / 2, 22f, tv != null, Player.P4.ink.toLong())

    fun bind(display: String?) {
        tv = display
        contentDescription = if (display == null) "Cast to a TV" else "Casting to $display. Options"
        invalidate()
    }
}

/** The socket stays put as the labeled face sinks behind its lower edge. */
internal class ContactStrip(context: Context, private val resume: Boolean = false) : FrameLayout(context) {
    private var handheld = false
    private val title = context.label("", 18f, 0xff171329.toInt(), true).apply {
        maxLines = 1
        isAllCaps = true
    }
    private val badge = context.label("", 11f, 0xff231b36.toInt(), true).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        letterSpacing = .08f
    }
    private val play = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        addView(title)
        addView(badge)
    }
    private val menu = context.label("⋮", 24f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
    private val face = object : FrameLayout(context) {
        private val brush = Circuit()
        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            val w = width / d
            val h = height / d
            val left = if (handheld) 20f else 27f
            canvas.withScale(d, d, 0f, 0f) {
                brush.draw(canvas) {
                    val plastic = if (handheld) fade(0f, h, 0xffece8f5, 0xffaaa6bc, 0xff716c89)
                        else fade(0f, h, 0xff78748b, 0xff493f63, 0xff25243b)
                    box(0f, 0f, w, h, 8f, shader = plastic)
                    box(.6f, .6f, w - 1, h - 1, 8f, 0xffbab5ce, 1.2f)
                    repeat(5) {
                        box(6f, h / 2 - 15 + it * 7, left - 12, 3f, 1.5f,
                            if (handheld) 0xff68647a else 0xff151229)
                    }
                    box(left - 3, 2f, w - left - 39, h - 4, 6f, 0xff100e24)
                    box(left, 5f, w - left - 45, h - 10, 4f, if (handheld) 0xff83dcff else 0xffb69aff)
                    repeat(4) {
                        val x = w - 49 - it * 6
                        line(x, 5f, x - 18, h - 5, 0x2e151125, 3f)
                    }
                }
            }
        }
    }
    private val socket = FrameLayout(context).apply {
        background = context.round(0xff050411.toInt(), 11, if (resume) mint else 0xffb5a2fa.toInt())
        clipToOutline = true
        addView(object : Instrument(context) {
            override fun Circuit.paint(w: Float, h: Float) {
                val n = (w / 12).toInt()
                repeat(n) { box(w / 2 - n * 3 + it * 6, h - 11, 3f, 8f, .4f, 0xffdda762) }
            }
        })
        face.setWillNotDraw(false)
        face.addView(play, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            rightMargin = context.dp(48)
        })
        face.addView(menu, LayoutParams(context.dp(48), LayoutParams.MATCH_PARENT, Gravity.END))
        addView(face, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            setMargins(context.dp(4), context.dp(4), context.dp(4), context.dp(10))
        })
    }

    init {
        addView(socket, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(72), Gravity.CENTER))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        socket.layoutParams.width = if (handheld) (width * .68f).toInt().coerceAtLeast(context.dp(205))
            .coerceAtMost(width) else width
        socket.layoutParams.height = context.dp(if (handheld) 62 else 72)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun bind(game: LibraryGame, launch: () -> Unit, options: () -> Unit) {
        handheld = game.console == Console.GAME_BOY
        play.setPadding(context.dp(if (handheld) 26 else 35), 0, context.dp(2), 0)
        title.textSize = if (handheld) 15f else 18f
        title.text = game.title
        badge.text = game.badge
        menu.setTextColor(if (handheld) 0xff171329.toInt() else Color.WHITE)
        play.contentDescription = (if (resume) "Resume " else "Play ") + game.title + ", " + game.badge
        face.animate().cancel()
        face.translationY = 0f
        play.isEnabled = true
        play.tap {
            play.isEnabled = false
            play.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            face.translationY = context.dp(5).toFloat()
            face.animate().translationY(socket.height.toFloat()).setDuration(220)
                .withEndAction {
                    if (isAttachedToWindow && isShown && hasWindowFocus()) launch()
                    play.isEnabled = true
                    face.translationY = 0f
                }.start()
        }
        menu.contentDescription = "Options for " + game.files.game.name
        menu.tap(options)
        face.invalidate()
        requestLayout()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (handheld) {
            val d = resources.displayMetrics.density
            val edge = socket.left / d
            canvas.withScale(d, d, 0f, 0f) {
                traces.draw(canvas) {
                    repeat(3) {
                        val y = height / (2 * d) + (it - 1) * 5
                        line(4f, y, edge, y, 0x749788c7)
                        line(width / d - edge, y, width / d - 4, y, 0x749788c7)
                    }
                }
            }
        }
        super.dispatchDraw(canvas)
    }
    private val traces = Circuit()
}
