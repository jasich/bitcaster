package dev.projectx.arcade

import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import android.provider.Settings
import android.view.Display
import android.widget.FrameLayout

/** A public, switched-on screen that can show an app's own view. */
object Tv {
    fun isTv(display: Display?): Boolean =
        display != null && display.isValid && display.displayId != Display.DEFAULT_DISPLAY &&
            display.state != Display.STATE_OFF &&
            (display.flags and Display.FLAG_PRESENTATION) != 0 &&
            (display.flags and Display.FLAG_PRIVATE) == 0

    /** The connected TV, or null. */
    fun find(context: Context): Display? =
        context.getSystemService(DisplayManager::class.java)?.displays?.firstOrNull(::isTv)

    /** Android's Cast page, where the user picks the TV (a Miracast "Wireless display", such as a Roku). */
    fun openCastSettings(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
        } catch (_: Exception) {
            runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                .onFailure { context.toast("Open Smart View or Cast in Quick Settings.") }
        }
    }
    /** Android has no public Miracast disconnect API. A successful invocation alone proves nothing. */
    suspend fun stop(activity: ComponentActivity, target: Display) {
        val manager = activity.getSystemService(DisplayManager::class.java)
        fun gone() = !isTv(manager.getDisplay(target.displayId))
        if (gone()) return
        val disconnected = CompletableDeferred<Unit>()
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = Unit
            override fun onDisplayRemoved(id: Int) = onDisplayChanged(id)
            override fun onDisplayChanged(id: Int) {
                if (gone()) disconnected.complete(Unit)
            }
        }
        manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        try {
            runCatching { DisplayManager::class.java.getMethod("disconnectWifiDisplay").invoke(manager) }
            if (!gone()) withTimeoutOrNull(1500) { disconnected.await() }
        } finally {
            manager.unregisterDisplayListener(listener)
        }
        if (!gone() && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            openCastSettings(activity)
            activity.toast("Tap ${target.name}, then Disconnect")
        }
    }
}

/** The TV's own screen: just the game, full screen on black. The phone shows the gamepad. */
class TvScreen(context: Context, display: Display) : Presentation(context, display) {
    val frame: FrameLayout = FrameLayout(getContext()).apply { setBackgroundColor(Color.BLACK) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(frame)
    }
}
