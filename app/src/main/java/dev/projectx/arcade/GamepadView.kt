package dev.projectx.arcade

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.SystemClock.elapsedRealtime
import android.view.*
import android.view.KeyEvent.*
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.*

/** The surface stays attached when the window changes shape. Only its bounds change. */
internal class GamepadView(
    context: Context, private val display: View, private val player: Player, private val listener: Listener,
    private val console: Console,
    /** The game is on a TV and this screen shows the link monitor. Lights the cast key. */
    private val casting: Boolean,
    private val feedback: Feedback,
) : ViewGroup(context) {
    interface Listener {
        fun onDpad(x: Int, y: Int)
        fun onButton(code: Int, down: Boolean)
        fun onMenu()
        fun onCast()
    }

    private var stable = Insets.NONE
    private var density = resources.displayMetrics.density
    private lateinit var geometry: PadLayout
    private var shell: Bitmap? = null
    private val painter = Circuit()
    private var measuredInsets: Insets? = null
    private var corner = Shell.FALLBACK
    private val accent = player.ink.toLong()
    private var boot = elapsedRealtime()
    private val lights = LongArray(2) { -5000L }
    private val traces = Array(2) { PathMeasure() }
    private val point = FloatArray(2)
    private val codes = intArrayOf(KEYCODE_BUTTON_A, KEYCODE_BUTTON_B, KEYCODE_BUTTON_SELECT, KEYCODE_BUTTON_START)
    private val travel = FloatArray(4)
    private var lastDraw = 0L
    private var padId = -1
    private var touch = ActiveInput.idle
    private var movement = ActiveInput.idle
    private var tiltX = 0
    private var tiltY = 0
    private var dx = 0
    private var dy = 0
    private var held = 0
    private val latch = object : View(context) {
        override fun drawableStateChanged() {
            super.drawableStateChanged()
            this@GamepadView.invalidate()
        }
    }.apply {
        contentDescription = "Pause game"
        isFocusable = true
        setOnClickListener { listener.onMenu() }
    }

    /** Top-right of the bezel header, over the cast symbol. Reaches up past the bezel for an easier tap. */
    private val castArea get() = with(geometry) {
        Box(bezel.right - 50, bezel.y - 10, 50f, screen.y - bezel.y + 10)
    }
    private val castKey = View(context).apply {
        contentDescription = if (casting) "Playing on TV. Play on phone" else "Play on TV"
        setOnClickListener { listener.onCast() }
    }

    init {
        // Let the activity handle physical keys. The surface and latch must not eat controller events.
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        setWillNotDraw(false)
        addView(display)
        addView(latch)
        addView(castKey)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val next = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.mandatorySystemGestures()
            )
            if (next != stable) { stable = next; requestLayout() }
            insets
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val scale = resources.displayMetrics.density
        val round = screenCorner()
        if (measuredInsets != stable || density != scale || w != width || h != height || round != corner) {
            measuredInsets = stable
            corner = round
            val next = PadLayout.fit(Box(stable.left / scale, stable.top / scale,
                (w - stable.left - stable.right) / scale, (h - stable.top - stable.bottom) / scale),
                console.aspect, Shell.clear(round), Box(0f, 0f, w / scale, h / scale), console.buttonRise)
            release()
            density = scale
            geometry = next
            shell = null
            systemGestureExclusionRects = next.controls.map { it.pixels() }
            invalidate()
        }
        fun measureChild(view: View, box: Box) {
            val bounds = box.pixels()
            view.measure(MeasureSpec.makeMeasureSpec(bounds.width(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(bounds.height(), MeasureSpec.EXACTLY))
        }
        measureChild(display, geometry.screen)
        measureChild(latch, geometry.menu)
        measureChild(castKey, castArea)
    }

    private fun Box.pixels() = Rect((x * density).roundToInt(), (y * density).roundToInt(),
        (right * density).roundToInt(), (bottom * density).roundToInt())

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        geometry.screen.pixels().let { display.layout(it.left, it.top, it.right, it.bottom) }
        geometry.menu.pixels().let { latch.layout(it.left, it.top, it.right, it.bottom) }
        castArea.pixels().let { castKey.layout(it.left, it.top, it.right, it.bottom) }
        glass = glassCorners(geometry.screen.pixels())
    }

    /**
     * The game picture is a rectangle on its own surface. Views drawn after it land on top, so these four
     * bezel-coloured corner pieces round the picture off, like glass set into the shell.
     */
    private var glass = Path()
    private val glassInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff020308.toInt() }
    private fun glassCorners(r: Rect): Path {
        val radius = 9 * density
        val square = Path().apply { addRect(RectF(r), Path.Direction.CW) }
        val rounded = Path().apply { addRoundRect(RectF(r), radius, radius, Path.Direction.CW) }
        return Path().apply { op(square, rounded, Path.Op.DIFFERENCE) }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        canvas.drawPath(glass, glassInk)
    }

    private fun renderShell(): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(density, density)
        val l = geometry
        with(Circuit(canvas)) {
            board(width / density, height / density, l, corner)
            bezel(l, player, casting)
            (display as? LinkMonitor)?.paintPanel(this, l.screen)
            for (side in 0..1) {
                val sign = if (side == 0) 1 else -1
                val key = if (side == 0) l.pad else l.b
                val lever = if (side == 0) l.select else l.start
                // From the control, down and across to the lever that sits under it.
                val bend = lever.y - 12
                val trace = Path().apply {
                    moveTo(key.cx, key.cy)
                    lineTo(key.cx, bend - 8)
                    lineTo(key.cx + if (lever.cx < key.cx) -8 else 8, bend)
                    lineTo(lever.cx - 30 * sign, bend)
                    lineTo(lever.cx - 30 * sign, lever.cy)
                }
                path(trace, accent and 0x66ffffff, 1.6f)
                traces[side].setPath(trace, false)
            }
            sockets(l)
        }
        return bitmap
    }

    fun skipBoot() { boot = -5000L; invalidate() }

    private fun blip(right: Boolean) {
        lights[if (right) 1 else 0] = elapsedRealtime()
        (display as? LinkMonitor)?.input()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val base = shell ?: renderShell().also { shell = it }
        canvas.drawBitmap(base, 0f, 0f, null)
        val now = elapsedRealtime()
        val step = ((now - lastDraw) / 70f).coerceIn(.1f, .48f)
        lastDraw = now
        val power = (now - boot) / 1000f
        var animate = power < 1
        val l = geometry
        canvas.save()
        canvas.scale(density, density)
        painter.draw(canvas) {
            for (side in 0..1) {
                val age = (now - lights[side]) / 360f
                if (age >= 1 && power >= 1) continue
                val trace = traces[side]
                trace.getPosTan(trace.length * (if (age < 1) age else 1 - power), point, null)
                glow(point[0], point[1], 27f, accent and 0xb0ffffff)
                dot(point[0], point[1], 3.6f, accent)
                animate = true
            }
            if (power < 1) {
                val lamp = l.bezel
                glow(lamp.x + 20, lamp.y + 14, 12 + 36 * sin(power * PI).toFloat(), accent and 0xaaFFFFFF)
                for (x in listOf(lamp.x, lamp.right)) {
                    glow(x, lamp.bottom - lamp.h * power, 42f, accent and 0x88ffffff)
                }
            }
            for (i in codes.indices) {
                val target = if (held and (1 shl i) == 0) 0f else 1f
                travel[i] += (target - travel[i]).coerceIn(-step, step)
                if (travel[i] != target) animate = true
            }
            dpad(l.pad, dx, dy, accent)
            face(l.a, true, travel[0], accent)
            face(l.b, false, travel[1], accent)
            lever(l.select, "SELECT", travel[2], accent)
            lever(l.start, "START", travel[3], accent)
            lever(l.menu, "", if (latch.isPressed) 1f else 0f, accent)
        }
        canvas.restore()
        if (animate) postInvalidateOnAnimation()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        return !geometry.menu.contains(ev.x / density, ev.y / density)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            release()
            return true
        }
        val index = event.actionIndex
        val id = event.getPointerId(index)
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            val x = event.getX(index) / density
            val y = event.getY(index) / density
            if (padId == -1 && geometry.pad.contains(x, y)) padId = id
            if (geometry.menu.contains(x, y)) { latch.performClick(); return true }
            if (padId != id && castArea.contains(x, y)) { castKey.performClick(); return true }
        }
        if (action == MotionEvent.ACTION_POINTER_UP && id == padId) padId = -1
        var xDir = 0
        var yDir = 0
        var buttons = 0
        for (i in 0 until event.pointerCount) {
            if (action == MotionEvent.ACTION_POINTER_UP && i == index) continue
            val x = event.getX(i) / density
            val y = event.getY(i) / density
            if (event.getPointerId(i) == padId) {
                val ax = x - geometry.pad.cx
                val ay = y - geometry.pad.cy
                if (hypot(ax, ay) > geometry.pad.w * .11f) {
                    if (abs(ax) >= abs(ay) * .4142f) xDir = ax.sign.toInt()
                    if (abs(ay) >= abs(ax) * .4142f) yDir = ay.sign.toInt()
                }
            } else {
                buttons = buttons or hit(x, y)
            }
        }
        touch = ActiveInput(xDir, yDir, buttons)
        update(true)
        return true
    }

    private fun hit(x: Float, y: Float): Int = with(geometry) {
        when {
            // The bridge between the round keys is the A+B chord.
            hypot(x - (a.cx + b.cx) / 2, y - (a.cy + b.cy) / 2) < a.w * .19f -> 3
            a.contains(x, y) -> 1
            b.contains(x, y) -> 2
            select.contains(x, y) -> 4
            start.contains(x, y) -> 8
            else -> 0
        }
    }

    fun release() {
        padId = -1
        touch = ActiveInput.idle
        update(false)
    }

    fun tilt(x: Int, y: Int) {
        if (x == tiltX && y == tiltY) return
        tiltX = x
        tiltY = y
        update(false)
    }

    fun active(state: Movement, options: ActiveOptions) {
        active(state.map(options, dx))
    }

    fun active(input: ActiveInput) {
        movement = input
        update(false)
    }

    private fun update(tactile: Boolean) {
        val input = movement.merge(touch, padId != -1, tiltX, tiltY)
        val (x, y, buttons) = input
        if (x == dx && y == dy && buttons == held) return
        if (x != dx || y != dy) {
            dx = x
            dy = y
            listener.onDpad(x, y)
            if (x != 0 || y != 0) {
                if (tactile && padId != -1) tick(false) else blip(false)
            }
        }
        for (i in codes.indices) {
            val mask = 1 shl i
            if ((buttons xor held) and mask != 0) {
                val down = buttons and mask != 0
                listener.onButton(codes[i], down)
                if (down) {
                    if (tactile) tick(i != 2) else blip(i != 2)
                }
            }
        }
        held = buttons
        invalidate()
    }

    private fun tick(right: Boolean) {
        if (feedback.buttonFeedback) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        blip(right)
    }
}
