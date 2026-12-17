package dev.projectx.arcade

import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.*
import android.text.format.DateUtils
import android.view.*
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

class GameActivity : ComponentActivity(), GamepadView.Listener {
    private lateinit var files: GameFiles
    private lateinit var core: Session
    private lateinit var pad: GamepadView
    private val feedback by lazy { Feedback(this) }
    private var impacts: Job? = null
    private val activePlay by lazy { ActiveSensor(this) }
    private val tilt by lazy { TiltSensor(this) }
    private var configuring = false
    private var monitor: LinkMonitor? = null
    private var tv: TvScreen? = null
    private var phoneChosen = false
    private var resumed = false
    private var paused = false
    private var busy = false
    private var leaving = false
    private var sessionStart = 0L
    private var sheet: Sheet? = null
    private val keys = mutableMapOf<Pair<Int, Int>, KeyEvent>()
    private val joysticks = mutableMapOf<Int, Pair<Int, Int>>()
    private val main = Handler(Looper.getMainLooper())
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = recheck()
        override fun onDisplayRemoved(id: Int) = recheck()
        override fun onDisplayChanged(id: Int) = recheck()
    }
    private val checkScreens = Runnable { checkDisplay() }
    private val dim = Runnable { brightness(.05f) }
    private val playing get() = resumed && !paused && !busy && !leaving

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val game = File(intent.getStringExtra(EXTRA_GAME) ?: run { finish(); return })
        val console = Console.forFile(game) ?: run { finish(); return }
        files = Games.files(this, game)
        phoneChosen = savedInstanceState?.getBoolean("phone") ?: false
        sessionStart = savedInstanceState?.getLong("session") ?: SystemClock.elapsedRealtime()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()
        onBackPressedDispatcher.addCallback(this) { onMenu() }

        lifecycleScope.launch {
            val ram = withContext(Games.io) {
                runCatching {
                    files.migrate(Games.list(this@GameActivity))
                    files.sram.takeIf(File::isFile)?.readBytes()
                }
            }
            if (ram.isFailure) {
                toast("Couldn’t open game saves.")
                finish()
                return@launch
            }
            if (!phoneChosen) Tv.find(this@GameActivity)?.let { display ->
                try {
                    tv = TvScreen(this@GameActivity, display).also { it.show() }
                } catch (_: RuntimeException) {
                    // Pin this connection to the phone until unplug or an explicit retry.
                    phoneChosen = true
                    toast("TV unavailable. Playing on phone.")
                }
            }
            val view = GLRetroView(tv?.context ?: this@GameActivity, GLRetroViewData(this@GameActivity).apply {
                coreFilePath = console.core
                gameFilePath = game.absolutePath
                systemDirectory = Games.system(this@GameActivity).absolutePath
                savesDirectory = Games.saves(this@GameActivity).absolutePath
                saveRAMState = ram.getOrNull()
                shader = ShaderConfig.Sharp
                rumbleEventsEnabled = feedback.available
                preferLowLatencyAudio = true
            })
            core = Session(view, files)
            val player = Player.P1
            monitor = tv?.let { LinkMonitor(this@GameActivity, player, game.nameWithoutExtension, it.display.name, sessionStart) }
            pad = GamepadView(this@GameActivity, monitor ?: view, player, this@GameActivity,
                console, monitor != null, feedback)
            if (savedInstanceState != null) pad.skipBoot()
            launch(start = CoroutineStart.UNDISPATCHED) {
                view.getRumbleEvents().collect { event ->
                    if (playing && event.port == 0) feedback.native(event.strengthWeak, event.strengthStrong)
                }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                view.getGLRetroErrors().collect { toast("Game stopped (error $it)."); finish() }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                view.getGLRetroEvents().first { it is GLRetroView.GLRetroEvents.FrameRendered }
                if (!core.start(intent.getBooleanExtra(EXTRA_CONTINUE, false) || savedInstanceState != null)) {
                    toast("Couldn’t restore progress.")
                }
                syncPlayback()
                recheck()
                while (isActive) {
                    delay(3000)
                    if (playing) core.refresh()
                }
            }
            setContentView(pad)
            tv?.frame?.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            syncPlayback()
            displays.registerDisplayListener(listener, main)
            touchBrightness()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideBars()
        if (::pad.isInitialized) {
            releaseInputs()
            syncPlayback()
            pad.requestApplyInsets()
            pad.requestLayout()
        }
        sheet?.window?.setLayout(minOf(resources.displayMetrics.widthPixels, dp(520)), -2)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("phone", phoneChosen)
        outState.putLong("session", sessionStart)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        hideBars()
        syncPlayback()
        touchBrightness()
        recheck()
    }

    override fun onPause() {
        resumed = false
        main.removeCallbacks(checkScreens)
        main.removeCallbacks(dim)
        syncPlayback()
        if (::core.isInitialized && !leaving) core.backgroundSave()
        super.onPause()
    }

    override fun onDestroy() {
        displays.unregisterDisplayListener(listener)
        main.removeCallbacksAndMessages(null)
        sheet?.dismiss()
        if (::core.isInitialized) core.destroy()
        tv?.dismiss()
        super.onDestroy()
    }

    private fun syncPlayback() {
        if (!::core.isInitialized) return
        if (playing && core.ready && feedback.available && feedback.options.rumble && feedback.options.impacts) {
            if (impacts == null) impacts = lifecycleScope.launch { watchImpacts(core.view, feedback) }
        } else {
            impacts?.cancel()
            impacts = null
        }
        if (!playing) {
            feedback.stop()
            releaseInputs()
        }
        else if (core.ready && tilt.options.enabled && !tilt.start { _, direction ->
            pad.tilt(direction.x, direction.y)
        }) toast("Tilt unavailable. Use the D-pad.")
        if (playing && core.ready && activePlay.options.enabled && !activePlay.start { movement ->
            pad.active(movement, activePlay.options)
        }) toast("Active Play unavailable. Use the touch controls.")
        monitor?.running = playing
        core.running(playing)
    }

    private fun recheck() {
        main.removeCallbacks(checkScreens)
        main.postDelayed(checkScreens, 450)
    }

    private fun checkDisplay() {
        if (!resumed || busy || leaving || isFinishing || !::core.isInitialized) return
        val connected = Tv.find(this)
        if (connected == null) phoneChosen = false
        val target = if (phoneChosen) null else connected?.displayId
        if (tv?.isShowing == false && target == tv?.display?.displayId) {
            // Android can dismiss a Presentation while the external display is still listed.
            phoneChosen = true
            switchDisplay()
        } else if (target != tv?.display?.displayId) {
            if (!core.ready && tv?.isShowing != false) return
            switchDisplay()
        } else if (!configuring && sheet?.isShowing == true && sheetHasTv != (connected != null)) {
            sheet?.dismiss()
            showPause()
        }
    }

    private fun switchDisplay() = action {
        val lost = tv?.let { !it.isShowing || !Tv.isTv(it.display) } == true
        if (core.ready && !core.save(files.handoff, allowFallback = true) && !lost) {
            phoneChosen = tv == null
            toast("Couldn’t save progress. Try again.")
            return@action
        }
        leaving = true
        recreate()
    }

    /** Serialize menu actions and display callbacks. A switch must finish writing before recreate. */
    private fun action(block: suspend () -> Unit) {
        if (busy || leaving) return
        sheet?.dismiss()
        busy = true
        paused = false
        syncPlayback()
        lifecycleScope.launch {
            try {
                block()
            } finally {
                if (!leaving && !isDestroyed) {
                    busy = false
                    syncPlayback()
                    recheck()
                }
            }
        }
    }

    override fun onMenu() {
        if (!playing || !::core.isInitialized || !core.ready) return
        paused = true
        syncPlayback()
        showPause()
    }

    private fun resumeGame() {
        paused = false
        syncPlayback()
        hideBars()
        recheck()
    }

    private var sheetHasTv = false
    private fun showPause() {
        val connected = Tv.find(this)
        sheetHasTv = connected != null
        val last = files.quick.lastModified()
        val time = if (last == 0L) "No manual save yet" else "Last save · " +
            DateUtils.formatDateTime(this, last, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
        sheet = Sheet(this, "Paused", time).apply {
            setOnCancelListener { resumeGame() }
            option("Resume", mint) { resumeGame() }
            option("Save") { action { toast(if (core.save(files.quick)) "Saved" else "Couldn’t save.") } }
            option("Load", enabled = last != 0L) {
                action { toast(if (core.restore(files.quick)) "Loaded" else "Couldn’t load that save.") }
            }
            option(if (tv == null) "Play on TV" else "Play on phone") {
                phoneChosen = tv != null
                if (tv == null && connected == null) {
                    Tv.openCastSettings(this@GameActivity)
                    resumeGame()
                } else switchDisplay()
            }
            if (connected != null) option("Stop casting") {
                action {
                    if (core.save(files.auto, allowFallback = true)) {
                        Tv.stop(this@GameActivity, connected)
                    } else toast("Couldn’t save. Try again.")
                }
            }
            option("Settings") {
                configuring = true
                sheet = settings(tilt, feedback, activePlay) {
                    configuring = false
                    showPause()
                }.also { it.show() }
            }
            option("Restart game") { confirmRestart() }
            option("Exit to games", danger) {
                action {
                    if (core.save(files.auto, allowFallback = true)) {
                        leaving = true
                        finish()
                    } else {
                        toast("Couldn’t save progress.")
                        confirmExit()
                    }
                }
            }
            show()
        }
    }

    private fun confirmExit() {
        paused = true
        sheet = Sheet(this, "Exit without saving?").apply {
            setOnCancelListener { showPause() }
            option("Keep playing", mint) { resumeGame() }
            option("Exit without saving", danger) { leaving = true; finish() }
            show()
        }
    }

    private fun confirmRestart() {
        sheet = Sheet(this, "Restart game?", "You’ll lose unsaved progress.").apply {
            setOnCancelListener { showPause() }
            option("Cancel", mint) { showPause() }
            option("Restart", danger) { action { if (!core.reset()) toast("Couldn’t restart.") } }
            show()
        }
    }

    /** The bezel's cast key: send the game to the TV, or bring it back, without opening the pause menu. */
    override fun onCast() {
        if (!playing || busy || leaving || !::core.isInitialized || !core.ready) return
        phoneChosen = tv != null
        if (tv == null && Tv.find(this) == null) Tv.openCastSettings(this) else switchDisplay()
    }

    override fun onDpad(x: Int, y: Int) =
        core.view.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, x.toFloat(), y.toFloat(), 0)

    override fun onButton(code: Int, down: Boolean) =
        core.view.sendKeyEvent(if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code, 0)

    private fun releaseInputs() {
        if (!configuring) {
            tilt.stop()
            activePlay.stop()
        }
        pad.active(ActiveInput.idle)
        pad.tilt(0, 0)
        pad.release()
        for (event in keys.values) core.view.onKeyUp(event.keyCode, KeyEvent.changeAction(event, KeyEvent.ACTION_UP))
        keys.clear()
        for (port in joysticks.keys) {
            core.view.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, 0f, 0f, port)
            core.view.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f, port)
            core.view.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, 0f, 0f, port)
        }
        joysticks.clear()
    }

    private fun isMenuKey(code: Int) = code == KeyEvent.KEYCODE_BUTTON_MODE || code == KeyEvent.KEYCODE_BACK

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isMenuKey(keyCode)) return true
        if ((event.device?.controllerNumber ?: 0) > 0 && ::core.isInitialized) {
            if (!playing) return true
            if (core.view.onKeyDown(keyCode, event)) {
                if (event.repeatCount == 0) {
                    keys[event.deviceId to keyCode] = KeyEvent(event)
                    monitor?.input()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isMenuKey(keyCode)) {
            if (!event.isCanceled) onMenu()
            return true
        }
        if ((event.device?.controllerNumber ?: 0) > 0 && ::core.isInitialized) {
            if (!playing) return true
            if (core.view.onKeyUp(keyCode, event)) {
                keys.remove(event.deviceId to keyCode)
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val port = (event.device?.controllerNumber ?: 0) - 1
        if (port >= 0 && event.isFromSource(InputDevice.SOURCE_JOYSTICK) && ::core.isInitialized) {
            if (playing) {
                core.view.onGenericMotionEvent(event)
                fun axis(hat: Int, stick: Int) = ((event.getAxisValue(hat) + event.getAxisValue(stick)) * 1.5f).toInt()
                val direction = axis(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_X) to axis(MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_Y)
                if (joysticks.put(port, direction) != direction && direction != (0 to 0)) monitor?.input()
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                main.removeCallbacks(dim)
                brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
                if (::pad.isInitialized) pad.skipBoot()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touchBrightness()
        }
        if (!playing) return true
        return super.dispatchTouchEvent(ev)
    }

    private fun touchBrightness() {
        main.removeCallbacks(dim)
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        if (tv != null && resumed) main.postDelayed(dim, 15_000)
    }

    private fun brightness(value: Float) {
        val params = window.attributes
        if (params.screenBrightness != value) {
            params.screenBrightness = value
            window.attributes = params
        }
    }

    private fun hideBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        const val EXTRA_GAME = "game"
        const val EXTRA_CONTINUE = "continue"
    }
}
