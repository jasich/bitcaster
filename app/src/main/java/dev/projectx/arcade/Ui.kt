package dev.projectx.arcade

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

internal val mint = Player.P1.ink
internal val muted = 0xffc3bbdf.toInt()
internal val danger = 0xffffa19e.toInt()
internal val panel = 0xff211b38.toInt()
internal fun Context.dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
internal fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
internal fun Context.label(s: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) =
    TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
    }

internal fun Context.round(fill: Int, radius: Int, border: Int = 0) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = dp(radius).toFloat()
    if (border != 0) setStroke(dp(1), border)
}

internal fun View.tap(action: () -> Unit) {
    isFocusable = true
    setOnClickListener { action() }
    foreground = RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff), null,
        context.round(Color.WHITE, 16))
}

internal fun View.safePadding() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
        insets
    }
}

/** A scrollable bottom sheet also fits short landscape windows and large system fonts. */
internal class Sheet(private val owner: Activity, title: String, detail: String? = null) : Dialog(owner) {
    private val column = LinearLayout(owner).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(owner.dp(16), owner.dp(16), owner.dp(16), owner.dp(16))
        background = owner.round(0xff18142b.toInt(), 24, 0xff63548b.toInt())
    }

    init {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setDimAmount(.6f)
        }
        setCanceledOnTouchOutside(true)
        setOnKeyListener { _, code, event ->
            if (code == KeyEvent.KEYCODE_BUTTON_MODE) {
                if (event.action == KeyEvent.ACTION_UP) cancel()
                true
            } else false
        }
        column.addView(owner.label(title, 21f, Color.WHITE, true).apply {
            setPadding(owner.dp(10), 0, owner.dp(10), owner.dp(6))
            maxLines = 2
        })
        if (detail != null) column.addView(owner.label(detail, 14f, muted).apply {
            setPadding(owner.dp(10), 0, owner.dp(10), owner.dp(10))
        })
        setContentView(ScrollView(owner).apply {
            safePadding()
            addView(column)
        })
    }

    fun control(view: View) { column.addView(view, MATCH_PARENT, WRAP_CONTENT) }

    fun option(name: String, color: Int = Color.WHITE, enabled: Boolean = true, action: () -> Unit) {
        val button = owner.label(name, 16f, if (color == mint) panel else color, true).apply {
            minHeight = owner.dp(48)
            setPadding(owner.dp(16), owner.dp(8), owner.dp(16), owner.dp(8))
            background = owner.round(if (color == mint) mint else panel, 14)
            if (enabled) tap { dismiss(); action() } else alpha = .45f
        }
        column.addView(button, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = owner.dp(5) })
    }

    override fun show() {
        super.show()
        window?.setLayout(minOf(owner.resources.displayMetrics.widthPixels, owner.dp(520)), WRAP_CONTENT)
    }
}

/** The radius of the phone screen's corners in dp, or a typical one when the phone doesn't say. */
internal fun android.view.View.screenCorner(): Float {
    if (android.os.Build.VERSION.SDK_INT < 31) return Shell.FALLBACK
    val insets = rootWindowInsets ?: return Shell.FALLBACK
    val radius = listOf(android.view.RoundedCorner.POSITION_TOP_LEFT, android.view.RoundedCorner.POSITION_TOP_RIGHT,
        android.view.RoundedCorner.POSITION_BOTTOM_LEFT, android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)
        .mapNotNull { insets.getRoundedCorner(it)?.radius }.maxOrNull() ?: return Shell.FALLBACK
    return radius / resources.displayMetrics.density
}
