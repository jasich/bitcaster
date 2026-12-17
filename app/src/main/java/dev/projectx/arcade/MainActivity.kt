package dev.projectx.arcade

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.addCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import android.hardware.display.DisplayManager
import android.os.*
import android.view.*
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var castKey: CastKey? = null
    private lateinit var top: LinearLayout
    private lateinit var empty: View
    private lateinit var carousel: SystemCarousel
    private lateinit var dock: LinearLayout
    private lateinit var searchBar: LinearLayout
    private lateinit var addGame: View
    private lateinit var cancelSearch: View
    private lateinit var search: EditText
    private lateinit var count: TextView
    private lateinit var noMatches: View
    private var searching = false
    private val compact get() = resources.configuration.screenHeightDp < 620
    private val closeSearch by lazy { onBackPressedDispatcher.addCallback(this, false) { setSearch(false) } }
    private lateinit var list: ListView
    private val rows = Rows()
    private var library = emptyList<LibraryGame>()
    private var filter: Console? = null
    private var sheet: Sheet? = null
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = showTv()
        override fun onDisplayRemoved(id: Int) = showTv()
        override fun onDisplayChanged(id: Int) = showTv()
    }
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val result = withContext(Games.io) { runCatching { Games.import(this@MainActivity, uri) } }
            result.exceptionOrNull()?.let {
                toast(if (it is ImportTooLarge) "That ZIP is too large. Try adding fewer games at once."
                    else "Couldn’t read that file. Nothing was added.")
                return@launch
            }
            val games = result.getOrThrow()
            if (games.isNotEmpty()) {
                filter = null
                setSearch(false)
            }
            refresh()
            when (games.size) {
                0 -> toast("Pick a .nes, .gb, .gbc or .zip file.")
                1 -> play(games.first())
                else -> toast("Added ${games.size} games")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        filter = Console.entries.find { it.name == savedInstanceState?.getString("filter") }
        searching = savedInstanceState?.getBoolean("searching") == true
        val root = FrameLayout(this)
        val resin = Resin(this)
        root.addView(resin)
        val safe = FrameLayout(this)
        root.addView(safe)
        val page = object : LinearLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = minOf(MeasureSpec.getSize(widthMeasureSpec), dp(if (compact) 660 else 580))
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
            }
        }.apply { orientation = LinearLayout.VERTICAL }
        val split = compact && resources.configuration.screenWidthDp >= 540
        if (split) page.orientation = LinearLayout.HORIZONTAL
        safe.addView(page, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
        ViewCompat.setOnApplyWindowInsetsListener(safe) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            // Keep the screw heads below the clock without resizing the board when the IME opens.
            val params = resin.layoutParams as FrameLayout.LayoutParams
            if (params.topMargin != bars.top) {
                params.topMargin = bars.top
                resin.layoutParams = params
            }
            // The sections sit inside the rim, between the corner screws, never on top of them.
            val clear = dp(Shell.clear(view.screenCorner()).toInt())
            val bottom = if (keyboard.bottom > bars.bottom) dp(if (compact) 6 else 12)
                else maxOf(dp(if (compact) 6 else 12), clear - bars.bottom)
            page.setPadding(dp(18), maxOf(dp(if (compact) 4 else 12), clear), dp(18), bottom)
            insets
        }
        top = column().apply {
            background = housing()
            isFocusableInTouchMode = true
            setPadding(dp(10), 0, dp(10), dp(8))
        }
        if (split) page.addView(ScrollView(this).apply {
            addView(this@MainActivity.top)
        }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        else page.addView(top)
        val shelf = column()
        page.addView(shelf, if (split) LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
            marginStart = dp(12)
        } else LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        empty = firstRun()
        shelf.addView(empty, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        top.addView(header())
        searchBar = searchTools(savedInstanceState?.getString("query").orEmpty())
        top.addView(searchBar)
        carousel = SystemCarousel(this) {
            filter = it
            showResults(true)
        }
        val height = resources.configuration.screenHeightDp
        top.addView(carousel, LinearLayout.LayoutParams(MATCH_PARENT,
            dp(if (compact) 82 else (height / 5).coerceIn(112, 156))).apply { topMargin = dp(8) })
        dock = column()
        top.addView(dock)
        count = label("", 16f, Color.WHITE, true).apply {
            letterSpacing = .05f
            setPadding(dp(6), dp(10), 0, dp(6))
            isVisible = false
        }
        shelf.addView(count)
        list = ListView(this).apply {
            divider = null
            // Rows fade out at the edges instead of looking cut off by the sections around them.
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(28))
            adapter = rows
            itemsCanFocus = true
            isVisible = false
        }
        shelf.addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
        noMatches = label("No matches  ·  Clear filters", 16f, mint, true).apply {
            background = housing()
            gravity = Gravity.CENTER
            isVisible = false
            tap { filter = null; setSearch(false) }
        }
        shelf.addView(noMatches, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
        setContentView(root)
        if (searching) search.requestFocus() else top.requestFocus()
    }

    private fun header() = FrameLayout(this).apply {
        addView(ConsoleMark(context).apply { contentDescription = "BitCaster, Player 1" }, MATCH_PARENT, dp(48))
        addView(label("⚙︎", 26f, muted, true).apply {
            gravity = Gravity.CENTER
            contentDescription = "Settings"
            tap {
                sheet = settings(TiltSensor(this@MainActivity), help = ::howToPlay).also { it.show() }
            }
        }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END))
        addView(newCastKey(), FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END).apply { marginEnd = dp(44) })
    }

    private fun howToPlay() {
        sheet = Sheet(this@MainActivity, "How to play",
            "Add a backup or homebrew game. A ZIP can hold several games.\n\n" +
                "Swipe the controllers to choose a system. Search finds games across all systems. " +
                "Press a shelf cartridge to start or the top cartridge to resume. " +
                "Tap ••• or press Back to pause and save.\n\n" +
                "Tap the cast icon, here or above the game, to play on your TV. " +
                "Your phone becomes the controller.").apply {
            option("Got it", mint) {}
            show()
        }
    }

    private fun newCastKey() = CastKey(this).apply {
        tap { tvOptions() }
        bind(Tv.find(this@MainActivity)?.name)
        castKey = this
    }

    private fun firstRun() = ScrollView(this).apply {
        isFillViewport = true
        isVisible = false
        addView(column().apply {
            gravity = Gravity.CENTER
            if (!compact) addView(EmptySlot(context), MATCH_PARENT,
                dp((resources.configuration.screenHeightDp / 3).coerceIn(140, 274)))
            addView(column().apply {
                gravity = Gravity.CENTER
                background = housing()
                setPadding(dp(18), dp(21), dp(18), dp(18))
                addView(label("Add your first game", 23f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
                addView(label("Choose a backup or homebrew game from your phone.", 15f, muted).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(9), dp(6), dp(19))
                })
                addView(hardwareKey("+  Add game", true).apply { tap { chooseFile() } }, MATCH_PARENT, dp(54))
                addView(label(".nes    .gb    .gbc    .zip", 14f, muted).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(14), 0, 0)
                })
            })
        })
    }

    private fun searchTools(initial: String) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        val field = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = round(0xff0b0a16.toInt(), 11, 0xff514e6b.toInt())
        }
        addView(field, LinearLayout.LayoutParams(0, dp(48), 1f))
        field.addView(SearchKey(context).apply {
            contentDescription = "Search all games"
            tap { setSearch(true) }
        }, dp(38), dp(48))
        search = EditText(context).apply {
            hint = "Search all games"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 15f
            background = null
            setPadding(0, 0, dp(4), 0)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setText(initial)
            setSelection(text.length)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEARCH) { hideKeyboard(); true } else false
            }
            onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
                if (focused && !searching) {
                    searching = true
                    showResults(true)
                }
            }
            doAfterTextChanged { if (searching) showResults(true) }
        }
        field.addView(search, LinearLayout.LayoutParams(0, dp(48), 1f))
        addGame = hardwareKey("+ Add", true).apply { tap { chooseFile() } }
        addView(addGame,
            LinearLayout.LayoutParams(dp(78), dp(48)).apply { marginStart = dp(8) })
        cancelSearch = label("×", 26f, mint).apply {
            contentDescription = "Close search"
            gravity = Gravity.CENTER
            tap { setSearch(false) }
        }
        addView(cancelSearch, dp(48), dp(48))
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)
        top.requestFocus()
    }

    private fun setSearch(open: Boolean) {
        searching = open
        if (!open) {
            hideKeyboard()
            search.text.clear()
        }
        showResults(true)
        if (open) {
            search.requestFocus()
            search.post { getSystemService(InputMethodManager::class.java).showSoftInput(search, 0) }
        }
    }

    override fun onStart() {
        super.onStart()
        displays.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        showTv()
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("filter", filter?.name)
        outState.putString("query", search.text.toString())
        outState.putBoolean("searching", searching)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        displays.unregisterDisplayListener(listener)
        super.onStop()
    }

    override fun onDestroy() {
        sheet?.dismiss()
        super.onDestroy()
    }

    private fun showTv() { castKey?.bind(Tv.find(this)?.name) }

    private fun tvOptions() {
        val tv = Tv.find(this) ?: return Tv.openCastSettings(this)
        sheet = Sheet(this, tv.name, "The game plays on your TV. This phone is your controller.").apply {
            option("Stop casting", mint) { lifecycleScope.launch { Tv.stop(this@MainActivity, tv) } }
            option("Cast settings") { Tv.openCastSettings(this@MainActivity) }
            show()
        }
    }

    private fun refresh() {
        lifecycleScope.launch {
            library = withContext(Games.io) {
                Games.list(this@MainActivity).map { LibraryGame(Games.files(this@MainActivity, it)) }
            }
            if (library.isEmpty()) filter = null
            if (library.isEmpty() && searching) setSearch(false)
            showResults(false)
        }
    }

    private fun showResults(resetScroll: Boolean) {
        val result = library.page(filter, if (searching) search.text.toString() else null)
        val hasGames = library.isNotEmpty()
        empty.isVisible = !hasGames
        searchBar.isVisible = hasGames
        addGame.isVisible = !searching
        cancelSearch.isVisible = searching
        carousel.isVisible = hasGames && !searching
        carousel.bind(filter)
        closeSearch.isEnabled = searching
        dock.removeAllViews()
        result.resume?.let { game ->
            dock.addView(label("PRESS TO RESUME", 11f, mint, true).apply {
                typeface = Typeface.MONOSPACE
                letterSpacing = .10f
                gravity = Gravity.CENTER
            }, MATCH_PARENT, dp(24))
            dock.addView(ContactStrip(this, resume = true).apply {
                bind(game, { play(game.files.game, true) }, { gameOptions(game) })
            }, MATCH_PARENT, dp(74))
        }
        count.isVisible = hasGames
        count.text = getString(if (searching) R.string.search_count else R.string.library_count, result.shelf.size)
        noMatches.isVisible = hasGames && result.shelf.isEmpty() && result.resume == null
        list.isVisible = result.shelf.isNotEmpty()
        rows.games = result.shelf
        rows.notifyDataSetChanged()
        if (resetScroll) list.setSelection(0)
    }

    private fun gameOptions(game: LibraryGame) {
        sheet = Sheet(this, game.files.game.name, game.console.label).apply {
            if (game.saved) option("Continue", mint) { play(game.files.game, true) }
            option("Play game", if (game.saved) Color.WHITE else mint) { play(game.files.game) }
            option("Delete game", danger) { confirmDelete(game.files) }
            show()
        }
    }

    /** Recycle the visible cartridge spines. The resume slot uses the same hardware. */
    private inner class Rows : BaseAdapter() {
        var games = emptyList<LibraryGame>()
        override fun getCount() = games.size
        override fun getItem(position: Int) = games[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun isEnabled(position: Int) = false
        override fun areAllItemsEnabled() = false
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val game = getItem(position)
            val strip = convertView as? ContactStrip ?: ContactStrip(this@MainActivity).apply {
                layoutParams = AbsListView.LayoutParams(MATCH_PARENT, dp(81))
            }
            strip.bind(game, { play(game.files.game) }, { gameOptions(game) })
            return strip
        }
    }

    private fun confirmDelete(files: GameFiles) {
        sheet = Sheet(this, "Delete ${files.game.name}?", "This also deletes its saves.").apply {
            option("Cancel", mint) {}
            option("Delete", danger) {
                lifecycleScope.launch {
                    val result = withContext(Games.io) {
                        runCatching {
                            files.migrate(Games.list(this@MainActivity))
                            files.delete()
                        }
                    }
                    if (result.isFailure) toast("Couldn’t delete game.")
                    refresh()
                }
            }
            show()
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun chooseFile() = pick.launch(arrayOf("*/*"))
    private fun play(game: File, resume: Boolean = false) {
        if (searching) {
            filter = null
            setSearch(false)
        }
        startActivity(Intent(this, GameActivity::class.java)
            .putExtra(GameActivity.EXTRA_GAME, game.absolutePath)
            .putExtra(GameActivity.EXTRA_CONTINUE, resume))
    }
}
