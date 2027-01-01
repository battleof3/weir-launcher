package dev.cleanroom.launcher.settings

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.HomeActivity
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.companion.CompanionChoice
import dev.cleanroom.launcher.companion.CompanionKind
import dev.cleanroom.launcher.companion.CompanionPicture
import dev.cleanroom.launcher.data.DotPosition
import dev.cleanroom.launcher.motion.WallpaperOwn
import dev.cleanroom.launcher.preview.LivePreview
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.HomePicture
import dev.cleanroom.launcher.theme.LookFade
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.ThemeSpec
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Variants
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.theme.WallpaperRenderer
import dev.cleanroom.launcher.theme.WallpaperTones
import dev.cleanroom.launcher.theme.Wallpapers
import dev.cleanroom.launcher.ui.MessageBox
import dev.cleanroom.launcher.ui.MessageText
import dev.cleanroom.launcher.ui.syncLayoutDirection
import dev.cleanroom.launcher.wallpaper.BackdropView
import dev.cleanroom.launcher.wallpaper.Photo
import dev.cleanroom.launcher.wallpaper.PhotoCrop
import dev.cleanroom.launcher.wallpaper.WallpaperSetter
import dev.cleanroom.launcher.wallpaper.WallpaperTarget
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Task 025 G to I: the theme page. Above, a grid of the themes, each tile a small Home in that theme's look; a tap applies the theme and
 * shows it on Home. Below, in a part of its own that stays in place, the wallpapers: the theme's, the user's photos, other apps'. A tap on
 * one shows Home over it, and nothing is set before the button of the confirmation is pressed.
 */
class ThemeActivity : ComponentActivity() {
    private val app get() = application as LauncherApp
    private lateinit var split: Split
    private lateinit var scroll: SettingsScroll
    private lateinit var content: LinearLayout
    private lateinit var lower: FrameLayout
    private lateinit var views: SettingsViews
    private lateinit var messageBar: MessageText
    private lateinit var live: LivePreview
    private var t: Theme = ThemeManager.current

    /** What the confirmation is about: one of the launcher's wallpapers by id, or the photo; null: the row of wallpapers shows. */
    private var picked: String? = null
    private var target = WallpaperTarget.HOME
    /** The confirmation came by itself after a theme was chosen (G3): one Back leaves the page all the same. */
    private var offer = false
    private var question: View? = null
    private var reading = false
    private val held by viewModels<Held>()
    /** The photo picked, as long as the page asks about it; not stored anywhere. */
    class Held : ViewModel() { var photo: Bitmap? = null; var at = 0.5f }

    private val themeTiles = LinkedHashMap<String, Tile>()
    private val images = HashMap<String, Bitmap>()
    /** The tiles and the row below each have their own queue, so neither waits for the other. */
    private val drawing = Semaphore(2)
    private val drawingRow = Semaphore(1)
    private var drawingNow: Job? = null
    private var letGo = false
    private var supported = true
    private var restoreY = -1
    private var bottomFirst = false
    private var card: MessageBox? = null
    private var cardWaits = false

    private val leaveQuestion = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { if (card != null) endCard() else if (live.showing && picked == null) live.back() else closeQuestion() }
    }
    private val choosePhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) onPhoto(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = SettingsScroll(this).apply { addView(content); defaultFocusHighlightEnabled = false }
        lower = FrameLayout(this)
        split = Split(this)
        split.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        split.addView(lower, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        live = LivePreview(this, split, scroll) { t }
        setContentView(live.stage)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(split) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        bottomFirst = intent.getBooleanExtra(EXTRA_WALLPAPERS, false) && savedInstanceState == null
        savedInstanceState?.let { st ->
            picked = st.getString(S_PICKED)?.takeIf { it != PHOTO || held.photo != null }
            target = WallpaperTarget.entries.firstOrNull { it.name == st.getString(S_TARGET) } ?: WallpaperTarget.HOME
            offer = st.getBoolean(S_OFFER); restoreY = st.getInt(S_SCROLL, -1); cardWaits = st.getBoolean(S_CARD)
        }
        supported = WallpaperSetter.supported(this)
        onBackPressedDispatcher.addCallback(this, leaveQuestion)
        live.outside = { ev -> backdrop?.drag(ev); backdrop?.let { if (picked == PHOTO) held.at = it.at } }
        live.onChange = { on -> if (!on) { undress(); if (cardWaits) split.post { showCard() } }; backs() }
        applyTheme()
        buildGrid()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { app.themes.theme.collect { if (it !== t) { applyTheme(); restyle(); buildBottom() } } }
                launch { WallpaperOwn.behind.drop(1).collect { if (picked == null) buildBottom() } }
                launch { WallpaperSetter.status.collect { onStatus(it) } }
            }
        }
    }

    /** Task 014 D3: the cross-fade after a wallpaper change. */
    private val lookFade by lazy { LookFade(window, split, seeThrough = false) }
    override fun onStart() {
        super.onStart(); lookFade.register()
        supported = WallpaperSetter.supported(this)
        lifecycleScope.launch(Dispatchers.IO) { WallpaperOwn.look(this@ThemeActivity) }
        if (letGo) { letGo = false; buildGrid(); buildBottom() }
    }
    override fun onResume() { super.onResume(); live.onResume(); live.prepare(); if (cardWaits) split.post { showCard() } }
    override fun onPause() { super.onPause(); live.onPause() }
    /** Tiles and wallpapers are let go while nobody sees the page (J, 011 B3). */
    override fun onStop() {
        super.onStop(); lookFade.unregister(); live.onStop()
        if (!isChangingConfigurations) { endCard(); letGo = true; drawingNow?.cancel(); drawingNow = null; images.clear(); content.removeAllViews(); themeTiles.clear(); restoreY = scroll.scrollY; if (isFinishing) held.photo = null }
    }
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean { app.themes.onTouch(ev); return live.onTouch(ev) || super.dispatchTouchEvent(ev) }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(S_PICKED, picked); outState.putString(S_TARGET, target.name); outState.putBoolean(S_OFFER, offer)
        outState.putInt(S_SCROLL, if (restoreY >= 0) restoreY else scroll.scrollY); outState.putBoolean(S_CARD, card != null || cardWaits)
    }

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()
    private fun reader() = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    private val spec get() = app.themes.shown().spec
    private val list get() = Wallpapers.shownFirst(spec.id, app.themes.shown().dark)
    private fun backs() { leaveQuestion.isEnabled = live.showing || card != null || picked != null && !offer }

    // ------------------------------------------------------------------ the page

    private fun applyTheme() {
        t = ThemeManager.current
        views = SettingsViews(this, t)
        ThemeKit.applyWindow(this, t)
        live.ground(t)
        if (this::messageBar.isInitialized) split.removeView(messageBar)
        messageBar = views.messageBar().also { it.onGone = { WallpaperSetter.acknowledge() }; split.addView(it, views.messageParams()) }
        if (WallpaperSetter.status.value in listOf(WallpaperSetter.Status.DONE, WallpaperSetter.Status.FAILED)) split.post { onStatus(WallpaperSetter.status.value) }
        lower.background = HomeKit.surface(this, t, HomeKit.cardColor(t), ThemeKit.dp(this, t.shapes.sheetDp), topOnly = true, trim = false)
    }

    /** The grid's text and marks in the page's new look; the tiles stay where they are. */
    private fun restyle() {
        if (content.childCount == 0) return
        // The themes' fonts differ in height; the grid doesn't move by that.
        val high = content.getChildAt(0).height
        content.removeViewAt(0); content.addView(views.titleBar(getString(R.string.setting_theme)) { finish() }, 0, LinearLayout.LayoutParams(-1, if (high > 0) high else -2))
        val now = spec.id
        for ((id, tile) in themeTiles) { tile.look(id == now); lookOf(Themes.byId(id, BuildConfig.DEBUG)).let { if (it != tile.shown) tile.put(pictureOf(Themes.byId(id, BuildConfig.DEBUG), it), it) } }
    }

    /** [s] as its Home would look over its own first wallpaper, in the variant it would show now. Wallpaper tint takes its colors from that wallpaper. */
    private fun lookOf(s: ThemeSpec): Theme {
        val accent = app.settings.current().accentId
        val now = app.themes.preview(s, accent)
        val tone = if (s.usesWallpaper) Wallpapers.shownFirst(s.id, now.dark).firstOrNull()?.tone else null
        if (tone == null) return now
        return s.resolve(now.dark, WallpaperTones(android.graphics.Color.rgb(tone.r.toInt(), tone.g.toInt(), tone.b.toInt()), null, null, false)) // theme-ok: the wallpaper's own color, not a choice made here
    }

    private var tileWidth = 0
    private val tileHeight get() = (tileWidth * TILE_RATIO).toInt()
    private val date by lazy {
        val locale = resources.configuration.locales[0]
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale).format(Date())
    }

    /** The wallpapers of a new grid, drawn from the chosen tile outward: what is in view comes first. */
    private var waiting: ArrayList<Pair<Int, () -> Unit>>? = null

    private fun pictureOf(s: ThemeSpec, look: Theme): HomePicture {
        val set = app.settings.current()
        val dotLeft = when (set.dotPosition) { DotPosition.LEFT -> true; DotPosition.RIGHT -> false; DotPosition.STRIP -> null }
        val w = Wallpapers.shownFirst(s.id, look.dark).firstOrNull()
        return HomePicture(this, look, w, getString(R.string.theme_preview_label), getString(R.string.theme_preview_line), date, dotLeft, set.stripLeft).also { v ->
            val go = { if (w != null && look.look.cover == null) draw(w, tileWidth, tileHeight, drawing) { v.image = it } }
            waiting?.add(themeTiles.size to go) ?: go()
        }
    }

    private fun buildGrid() {
        content.removeAllViews(); themeTiles.clear()
        content.addView(views.titleBar(getString(R.string.setting_theme)) { finish() })
        val offered = Themes.offered(BuildConfig.DEBUG)
        val wide = resources.displayMetrics.widthPixels
        val side = dp(16f); val gap = dp(12f)
        val name = TextView(this).apply { textSize = t.type.rowSp; typeface = ThemeKit.typeface(context, t.type.medium) }
        // As many columns as keep a name on its tile, two on a phone held upright (G1).
        val longest = offered.maxOf { s -> getString(s.nameRes).split(' ').maxOf { name.paint.measureText(it) } }
        var columns = (wide / dp(200f)).coerceIn(2, 4)
        while (columns > 1 && longest > (wide - 2 * side - (columns - 1) * gap) / columns) columns--
        tileWidth = (wide - 2 * side - (columns - 1) * gap) / columns
        if (columns == 1) tileWidth = (tileWidth * 0.8f).toInt()
        // Two rows with the page's title above the wallpapers, where that takes only a little off the tiles.
        val m = resources.displayMetrics
        val rows = ((m.heightPixels - dp(24f)) * (1 - ROW_SHARE) - dp(64f)) / 2 - dp(18f) - name.apply { text = "X"; measure(0, 0) }.measuredHeight
        if (columns > 1 && rows / TILE_RATIO in tileWidth * 0.82f..tileWidth.toFloat()) tileWidth = (rows / TILE_RATIO).toInt()
        val between = maxOf(gap, (wide - columns * tileWidth) / (columns + 1))
        val now = spec.id
        val queue = ArrayList<Pair<Int, () -> Unit>>().also { waiting = it }
        for (row in offered.chunked(columns)) {
            val line = LinearLayout(this).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, 0, 0, dp(12f)) }
            for ((i, s) in row.withIndex()) {
                val tile = Tile(this, getString(s.nameRes), getString(ThemeSettings.description(s.id)), null, null, tileWidth, tileHeight, 16f) { choose(s) }
                tile.tag = "theme:${s.id}"
                lookOf(s).let { tile.put(pictureOf(s, it), it) }
                tile.look(s.id == now)
                themeTiles[s.id] = tile
                line.addView(tile, LinearLayout.LayoutParams(tileWidth, -2).apply { if (i > 0) marginStart = between })
            }
            for (i in row.size until columns) line.addView(View(this), LinearLayout.LayoutParams(tileWidth, 1).apply { marginStart = between })
            content.addView(line, LinearLayout.LayoutParams(-1, -2))
        }
        waiting = null
        val first = offered.indexOfFirst { it.id == now }
        for (q in queue.sortedBy { kotlin.math.abs(it.first - first) }) q.second()
        OneShotPreDrawListener.add(scroll) {
            if (restoreY >= 0) { scroll.scrollTo(0, restoreY); restoreY = -1 }
            else themeTiles[now]?.let { scroll.keepVisible(it, it) }
        }
    }

    /** A few at a time, off the main thread. */
    private fun draw(w: Wallpaper, width: Int, height: Int, queue: Semaphore, done: (Bitmap) -> Unit) {
        val key = "${w.themeId}-${w.id}-$width"
        images[key]?.let { done(it); return }
        if (letGo) return
        val all = drawingNow ?: SupervisorJob(lifecycleScope.coroutineContext[Job]).also { drawingNow = it }
        CoroutineScope(lifecycleScope.coroutineContext + all).launch {
            done(queue.withPermit { images[key] ?: withContext(Dispatchers.Default) { WallpaperRenderer.render(w, width, height) }.also { images[key] = it } })
        }
    }

    // ------------------------------------------------------------------ choosing a theme (G1, G3)

    private fun choose(s: ThemeSpec) {
        if (live.showing || WallpaperSetter.status.value == WallpaperSetter.Status.WORKING) return
        if (s.id == spec.id) return
        endCard()
        val tile = { themeTiles[s.id] as View? }
        val at = IntArray(2).also { tile()?.getLocationInWindow(it) }[1]
        val offers = !app.settings.companionOffered && !CompanionChoice.on(app.settings.current())
        picked = null; offer = false; held.photo = null
        app.settings.update { Variants.choose(it, s.id, BuildConfig.DEBUG) }
        split.announceForAccessibility(getString(s.nameRes))
        live.changed(LivePreview.Use(key = "theme", scene = HomeActivity.Scene.HOME, control = tile, anchor = { null }, at = at, then = {
            offerWallpaper()
            // What has grown below doesn't lie over the tile that was tapped.
            OneShotPreDrawListener.add(scroll) { tile()?.let { scroll.keepVisible(it, it) } }
            cardWaits = offers
            if (!live.showing) split.post { showCard() }
        }))
    }

    private fun offerWallpaper() {
        val w = list.firstOrNull()
        if (w != null && supported && WallpaperOwn.behind.value.let { it == null || it.themeId != w.themeId || it.id != w.id }) {
            picked = w.id; offer = true; target = firstTarget()
        }
        buildBottom(); backs()
    }

    private fun covered() = t.look.cover != null
    /** Where a theme hides the wallpaper on Home, the lock screen is what is left of it (G4). */
    private fun firstTarget() = if (covered()) WallpaperTarget.LOCK else WallpaperTarget.HOME

    // ------------------------------------------------------------------ the lower part (G2, G4, H)

    private fun buildBottom() { question = null; split.room = 0; split.requestLayout() }

    /** Called while the page is measured, so that the first frame has the part in its size. [room]: the page's height. */
    private fun fill(room: Int) {
        lower.removeAllViews(); question = null
        val full = split.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        if (!supported) { lower.addView(part(R.string.wallpapers_title).apply { addView(views.panelBox().apply { addView(views.panelText(getString(R.string.wallpaper_blocked))) }) }); return }
        if (picked == null) { lower.addView(row((room * ROW_SHARE).toInt(), small = false), FrameLayout.LayoutParams(-1, -2)); arrive(); return }
        val most = (room * ASK_SHARE).toInt()
        val ask = ask()
        ask.measure(View.MeasureSpec.makeMeasureSpec(full, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(most, View.MeasureSpec.AT_MOST))
        val left = most - ask.measuredHeight
        question = ask
        lower.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (left >= dp(88f)) addView(row(minOf(left, (room * ROW_SHARE * 0.7f).toInt()), small = true), LinearLayout.LayoutParams(-1, -2))
            addView(ask, LinearLayout.LayoutParams(-1, minOf(ask.measuredHeight, most)))
        }, FrameLayout.LayoutParams(-1, -2))
    }

    /** From the Wallpaper row: what it led to gets the focus and is pointed out once. */
    private fun arrive() {
        if (!bottomFirst) return
        bottomFirst = false
        lower.post {
            val first = lower.findViewWithTag<View>(FIRST) ?: return@post
            views.highlight(lower.getChildAt(0))
            if (reader()) first.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) else if (!first.isInTouchMode) first.requestFocus()
        }
    }

    private fun part(title: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(views.sectionHeader(getString(title)).apply { setPadding(paddingLeft, dp(10f), paddingRight, dp(4f)) })
    }

    /** The wallpapers side by side, no higher than [room]; [small]: only their pictures, above a confirmation. */
    private fun row(room: Int, small: Boolean): View {
        val box = if (small) LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } else part(R.string.wallpapers_title)
        val line = TextView(this).apply { text = "X"; textSize = t.type.captionSp; typeface = ThemeKit.typeface(context, t.type.medium); measure(0, 0) }
        val head = if (small) 0 else box.getChildAt(0).apply { measure(0, 0) }.measuredHeight
        val free = room - head - dp(if (small) 16f else 12f)
        // The names stand below; where that leaves too little of the picture, beside it.
        val below = free - (if (small) 0 else 2 * line.measuredHeight + dp(6f))
        val beside = !small && below < dp(64f)
        val high = (if (beside) free else below).coerceIn(dp(40f), dp(180f)); val wide = (high / ROW_RATIO).toInt()
        val tiles = ArrayList<Tile>()
        val now = WallpaperOwn.behind.value
        fun add(tile: Tile) { if (tiles.isEmpty()) tile.tag = FIRST; tile.layoutParams = RecyclerView.LayoutParams(-2, -2); tiles += tile }
        for (w in list) {
            val home = now?.themeId == w.themeId && now.id == w.id
            val kind = getString(if (home) { if (w.dark) R.string.wallpaper_dark_home else R.string.wallpaper_light_home } else if (w.dark) R.string.wallpaper_group_dark else R.string.wallpaper_group_light)
            val p = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY; setBackgroundColor(t.colors.iconPlaceholder) }
            val tile = Tile(this, getString(w.nameRes), null, kind, home, wide, high, 12f, showText = !small, beside = beside) { ask(w) }
            tile.put(p, null); tile.look(if (small) picked == w.id else false)
            draw(w, wide, high, drawingRow) { p.setImageBitmap(it) }
            add(tile)
        }
        fun other(name: Int, icon: Int, go: () -> Unit) {
            val p = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER; setImageResource(icon); ThemeKit.tintIcon(this, t.colors.textPrimary); setBackgroundColor(t.colors.field) }
            add(Tile(this, getString(name), null, null, null, wide, high, 12f, showText = !small, beside = beside, button = true, onClick = go).apply { put(p, null); look(small && name == R.string.wallpaper_photos && picked == PHOTO) })
        }
        if (photos) other(R.string.wallpaper_photos, R.drawable.ic_role_photo) { pickPhoto() }
        if (others) other(R.string.wallpaper_more, R.drawable.ic_more) { more() }
        box.addView(Sideways(this, tiles, dp(12f)).apply {
            setPadding(dp(16f), dp(if (small) 12f else 0f), dp(16f), dp(if (small) 4f else 12f))
            val at = tiles.indexOfFirst { it.isSelected }
            if (at > 0) (layoutManager as LinearLayoutManager).scrollToPositionWithOffset(at, dp(40f))
        }, LinearLayout.LayoutParams(-1, -2))
        return box
    }

    private val photos by lazy { ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this) || Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").resolveActivity(packageManager) != null }
    private val others by lazy { Intent(Intent.ACTION_SET_WALLPAPER).let { packageManager.queryIntentActivities(it, 0).isNotEmpty() } }

    private fun pickPhoto() {
        try { choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: ActivityNotFoundException) { messageBar.show(getString(R.string.wallpaper_photo_failed), MESSAGE_MS) }
    }
    /** What is set over there is set by that app; the page is what the user comes back to. */
    private fun more() {
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.wallpaper_more))) } catch (_: ActivityNotFoundException) { }
    }

    /** The confirmation: where it goes, what happens, and the two buttons, which are always in view. */
    private fun ask(): View {
        val photo = picked == PHOTO
        val w = list.firstOrNull { it.id == picked }
        if (!photo && w == null) { picked = null; offer = false; return View(this) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12f), 0, dp(4f))
            val inner = views.panelBox().apply { setPadding(paddingLeft, 0, paddingRight, 0) }
            val working = WallpaperSetter.status.value == WallpaperSetter.Status.WORKING
            val title = if (working) getString(R.string.wallpaper_setting) else if (reading) getString(R.string.wallpaper_reading) else if (photo) getString(R.string.wallpaper_use_photo) else getString(R.string.wallpaper_use, getString(w!!.nameRes))
            inner.addView(views.panelText(title, secondary = false).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp); ViewCompat.setAccessibilityHeading(this, true); tag = TITLE
                if (working || reading) accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                isFocusable = false
            })
            if (working || reading) {
                inner.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true; indeterminateTintList = android.content.res.ColorStateList.valueOf(t.colors.accent) }, LinearLayout.LayoutParams(-1, dp(16f)))
                addView(inner, LinearLayout.LayoutParams(-1, -2)); return@apply
            }
            val places = listOf(WallpaperTarget.HOME to R.string.wallpaper_home, WallpaperTarget.LOCK to R.string.wallpaper_lock, WallpaperTarget.BOTH to R.string.wallpaper_both)
            val note = views.panelText(noteText())
            inner.addView(views.pills(getString(R.string.wallpaper_goes), places.map { getString(it.second) }, places.indexOfFirst { it.first == target }) { i -> target = places[i].first; note.text = noteText() })
            inner.addView(note)
            addView(ScrollView(context).apply { addView(inner); isFocusable = false; defaultFocusHighlightEnabled = false }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(views.panelButtons(
                views.panelButton(getString(R.string.wallpaper_set)) { set() },
                views.panelButton(getString(android.R.string.cancel)) { closeQuestion() }), LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(12f); marginEnd = dp(12f) })
        }.let { box -> if (box.childCount < 2) box else Fitted(this, box) }
    }

    private fun noteText(): String {
        val p = held.photo.takeIf { picked == PHOTO }
        return listOfNotNull(
            if (covered()) getString(R.string.wallpaper_hidden_by, getString(spec.nameRes)) else null,
            p?.let { b -> val s = WallpaperSetter.screenSize(this); if (PhotoCrop.chooses(b.width, b.height, s.x, s.y) && !reader()) getString(R.string.wallpaper_drag) else null },
            getString(R.string.wallpaper_confirm_note),
            // Android shows Home's picture on the lock screen as long as that one has none of its own (QA r24 p1 usability 1).
            if (target == WallpaperTarget.HOME && WallpaperSetter.lockFollowsHome(this)) getString(R.string.wallpaper_confirm_lock_follows) else null).joinToString(" ")
    }

    private fun ask(w: Wallpaper) {
        if (live.showing || WallpaperSetter.status.value == WallpaperSetter.Status.WORKING) return
        endCard()
        picked = w.id; offer = false; target = firstTarget(); held.photo = null
        buildBottom(); backs()
        show { size -> WallpaperRenderer.render(w, size.x, size.y) }
    }

    internal fun onPhoto(uri: Uri) {
        endCard()
        picked = PHOTO; offer = false; target = firstTarget(); held.photo = null; held.at = 0.5f; reading = true
        buildBottom(); backs()
        val size = WallpaperSetter.screenSize(this)
        lifecycleScope.launch {
            val b = withContext(Dispatchers.Default) { Photo.read(this@ThemeActivity, uri, size) }
            reading = false
            if (picked != PHOTO) return@launch
            if (b == null) { picked = null; buildBottom(); backs(); messageBar.show(getString(R.string.wallpaper_photo_failed), MESSAGE_MS); return@launch }
            held.photo = b
            buildBottom()
            show { b }
        }
    }

    private var backdrop: BackdropView? = null
    private var showing: Job? = null

    /** G4: Home over the picture, drawn here, until the user answers; where the theme hides the wallpaper, the picture alone. */
    private fun show(make: (android.graphics.Point) -> Bitmap) {
        val about = picked; val size = WallpaperSetter.screenSize(this)
        showing?.cancel()
        showing = lifecycleScope.launch {
            val (b, tones) = withContext(Dispatchers.Default) { make(size).let { it to (if (covered()) null else app.themes.tonesOf(it)) } }
            val look = withContext(Dispatchers.Default) { app.themes.over(tones) }
            if (picked != about) return@launch
            focusQuestion()
            if (!live.may()) return@launch // a screen reader, or a window that isn't the whole screen: the confirmation alone
            val v = BackdropView(this@ThemeActivity, b, held.at.takeIf { about == PHOTO } ?: 0.5f, moves = about == PHOTO)
            live.changed(LivePreview.Use(key = "wallpaper", scene = HomeActivity.Scene.HOME, control = { question }, anchor = { null }, at = 0, hold = LivePreview.STAYS,
                worth = { h -> if (backdrop !== v) { backdrop = v; live.under(v, alone = covered()); h.over(look, tones) }; true },
                then = { if (leaving) { leaving = false; endQuestion() } }))
        }
    }
    private fun undress() { if (backdrop == null) return; backdrop = null; live.under(null); live.home?.over(null, null) }
    private var leaving = false

    private fun focusQuestion() {
        val q = question ?: return
        if (reader()) q.findViewWithTag<View>(TITLE)?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        else if (!q.isInTouchMode) q.requestFocus(View.FOCUS_DOWN)
    }

    /** Canceled: nothing was set; the page comes back with the row. */
    private fun closeQuestion() {
        if (picked == null) return
        showing?.cancel()
        leaving = true
        if (!live.back()) { leaving = false; endQuestion() }
    }
    private fun endQuestion() {
        val was = picked
        picked = null; offer = false; reading = false; held.photo = null
        buildBottom(); backs()
        if (!lower.isInTouchMode && was != null) lower.post { lower.findViewWithTag<View>(FIRST)?.requestFocus() }
    }

    private fun set() {
        val goal = target
        showing?.cancel()
        if (picked == PHOTO) { val b = held.photo ?: return; val at = held.at; WallpaperSetter.set(app, goal, null) { Photo.cut(b, at, it) } }
        else WallpaperSetter.set(app, list.firstOrNull { it.id == picked } ?: return, goal)
        buildBottom()
        live.back()
    }

    private fun onStatus(status: WallpaperSetter.Status) {
        if (status != WallpaperSetter.Status.DONE && status != WallpaperSetter.Status.FAILED) return
        if (picked != null && !live.showing) endQuestion() else if (picked != null) { leaving = true; live.back() }
        val left = MESSAGE_MS - (SystemClock.uptimeMillis() - WallpaperSetter.finishedAt)
        if (left <= 0) WallpaperSetter.acknowledge()
        else messageBar.show(getString(if (status == WallpaperSetter.Status.DONE) R.string.wallpaper_done else R.string.wallpaper_failed), left)
    }

    // ------------------------------------------------------------------ the companion's card (I)

    private fun showCard() {
        if (!cardWaits || card != null || live.showing || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        cardWaits = false
        val s = app.settings.current()
        if (CompanionChoice.on(s)) return
        val kind = CompanionKind.of(CompanionChoice.turn(s, true).companion, spec.id) ?: return
        val box = MessageBox(this).apply {
            orientation = LinearLayout.VERTICAL
            background = HomeKit.surface(context, t, HomeKit.cardColor(t), ThemeKit.dp(context, t.shapes.cardDp))
            foreground = ThemeKit.rounded(0, ThemeKit.dp(context, t.shapes.cardDp)).apply { setStroke(dp(1f), t.colors.textSecondary) } // it lies over pictures of every color
            elevation = dp(6f).toFloat()
            isClickable = true // what lies below it isn't meant
            setPadding(0, dp(8f), 0, dp(4f))
        }
        val title = views.panelText(getString(R.string.companion_offer_title, getString(kind.nameRes)), secondary = false).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp); ViewCompat.setAccessibilityHeading(this, true); tag = TITLE }
        val text = views.panelText(getString(R.string.companion_offer_text))
        box.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPaddingRelative(dp(12f), 0, dp(16f), 0)
            addView(CompanionPicture(context, kind, t))
            addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8f) })
        }, LinearLayout.LayoutParams(-1, -2))
        box.addView(text, LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(20f); marginEnd = dp(20f) })
        box.addView(views.panelButtons(
            views.panelButton(getString(R.string.companion_offer_yes)) { turnOn() },
            views.panelButton(getString(R.string.companion_offer_no)) { endCard() }), LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(8f); marginEnd = dp(8f) })
        box.onGone = { endCard() }
        box.stay(LivePreview.STAYS, title, text)
        card = box
        split.addView(box, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(12f), 0, dp(12f), 0) })
        backs()
        OneShotPreDrawListener.add(box) {
            app.settings.companionOffered = true // from here on it has been shown, whatever ends it
            themeTiles[spec.id]?.let { tile ->
                val a = IntArray(2); val b = IntArray(2); tile.getLocationInWindow(a); box.getLocationInWindow(b)
                val over = a[1] + tile.height + dp(8f) - b[1]
                if (over > 0) scroll.scrollBy(0, over)
            }
        }
        split.announceForAccessibility(title.text)
        box.postDelayed({ if (card === box && reader()) title.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }, 600)
    }

    private fun turnOn() {
        val box = card ?: return
        app.settings.update { CompanionChoice.turn(it, true) }
        live.changed(LivePreview.Use(key = "companion", scene = HomeActivity.Scene.HOME, control = { box.takeIf { card === it } }, anchor = { null }, at = 0, then = { endCard() }))
    }

    private fun endCard() {
        cardWaits = false
        val box = card ?: return
        card = null
        val focused = box.hasFocus() || reader()
        box.onGone = {}; box.hideNow(); split.removeView(box); backs()
        if (focused) themeTiles[spec.id]?.let { if (reader()) it.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) else it.requestFocus() }
    }

    // ------------------------------------------------------------------ views

    /** The grid above, the part that stays below. The grid can always be scrolled as far as with the highest lower part, so a change there never moves it. */
    private inner class Split(c: Context) : FrameLayout(c) {
        /** The height the lower part was made for; 0: it is made anew. */
        var room = 0
        override fun onMeasure(w: Int, h: Int) {
            val high = MeasureSpec.getSize(h) - paddingTop - paddingBottom
            if (high > 0 && high != room) { room = high; fill(high) }
            val wide = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w) - paddingLeft - paddingRight, MeasureSpec.EXACTLY)
            lower.measure(wide, MeasureSpec.makeMeasureSpec((high * ASK_SHARE).toInt(), MeasureSpec.AT_MOST))
            val b = lower.measuredHeight
            (scroll.layoutParams as LayoutParams).bottomMargin = b
            val below = ((high * ASK_SHARE).toInt() - b).coerceAtLeast(0) + dp(16f)
            if (content.paddingBottom != below) content.setPadding(0, 0, 0, below)
            for (i in 0 until childCount) getChildAt(i).let { v -> if (v === card || v === messageBar) (v.layoutParams as LayoutParams).bottomMargin = b + dp(12f) }
            super.onMeasure(w, h)
        }
    }

    /** Tiles side by side, all of them made already. (The platform's own sideways scroller goes on reckoning a fling at its end and uses up the next taps.) */
    private class Sideways(c: Context, tiles: List<View>, gap: Int) : RecyclerView(c) {
        init {
            layoutManager = LinearLayoutManager(c, HORIZONTAL, false)
            adapter = object : Adapter<ViewHolder>() {
                override fun getItemCount() = tiles.size
                override fun getItemViewType(position: Int) = position
                override fun onCreateViewHolder(parent: ViewGroup, type: Int) = object : ViewHolder(tiles[type]) {}
                override fun onBindViewHolder(holder: ViewHolder, position: Int) { (holder.itemView.layoutParams as LayoutParams).marginStart = if (position > 0) gap else 0 }
            }
            clipToPadding = false; overScrollMode = OVER_SCROLL_NEVER; itemAnimator = null; defaultFocusHighlightEnabled = false
        }
    }

    /** As high as its content, its middle part giving way where there isn't the room. */
    @SuppressLint("ViewConstructor")
    private class Fitted(c: Context, private val box: LinearLayout) : FrameLayout(c) {
        init { addView(box, LayoutParams(-1, -1)) }
        override fun onMeasure(w: Int, h: Int) {
            val text = (box.getChildAt(0) as ViewGroup).getChildAt(0); val buttons = box.getChildAt(1)
            val own = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w), MeasureSpec.EXACTLY); val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            text.measure(own, free); buttons.measure(own, free)
            val want = text.measuredHeight + buttons.measuredHeight + box.paddingTop + box.paddingBottom
            val high = if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) want else minOf(want, MeasureSpec.getSize(h))
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(high, MeasureSpec.EXACTLY))
        }
    }

    /**
     * A picture with its name: a theme, a wallpaper, or a way to another one ([button]). The chosen one has a frame and a check; [mark]: it is
     * the one behind Home.
     */
    @SuppressLint("ViewConstructor")
    private inner class Tile(c: Context, private val name: String, private val about: String?, kind: String?, private val mark: Boolean?, private val wide: Int, private val high: Int, private val cornerDp: Float,
                             showText: Boolean = true, beside: Boolean = false, private val button: Boolean = false, onClick: () -> Unit) : LinearLayout(c) {
        var shown: Theme? = null
            private set
        private val frame = Frame(c)
        private val title = TextView(c)
        private val second = if (kind != null) TextView(c) else null

        init {
            orientation = if (beside) HORIZONTAL else VERTICAL
            gravity = if (beside) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
            isFocusable = true; defaultFocusHighlightEnabled = false
            addView(frame, LayoutParams(wide, high))
            if (showText) {
                val words = LinearLayout(c).apply { orientation = VERTICAL; if (beside) setPaddingRelative(dp(10f), 0, 0, 0) else setPadding(0, dp(6f), 0, 0) }
                for ((v, s) in listOf(title to name, second to kind)) if (v != null) words.addView(v.apply { text = s; gravity = if (beside) Gravity.START else Gravity.CENTER_HORIZONTAL }, LayoutParams(-1, -2))
                addView(words, LayoutParams(-2, -2))
            }
            if (about != null) title.apply { height = (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp, resources.displayMetrics) * 1.5f).toInt(); gravity = Gravity.CENTER; maxLines = 1 }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            contentDescription = listOfNotNull(name, kind, about).joinToString(", ")
            for (v in listOfNotNull(title, second)) v.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnClickListener { onClick() }
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    if (about == null) { info.className = "android.widget.Button"; return }
                    info.className = "android.widget.RadioButton"; info.isCheckable = true; info.isChecked = isSelected; info.isSelected = false
                }
            })
        }

        fun put(picture: View, look: Theme?) { shown = look; frame.removeAllViews(); frame.addView(picture, FrameLayout.LayoutParams(-1, -1)) }

        fun look(chosen: Boolean) {
            isSelected = chosen
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (about != null) t.type.rowSp else t.type.captionSp + 1f); title.setTextColor(t.colors.textPrimary); title.typeface = ThemeKit.typeface(context, t.type.medium)
            second?.apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.captionSp); setTextColor(t.colors.textSecondary); typeface = ThemeKit.typeface(context, t.type.body) }
            frame.invalidate()
        }

        override fun drawableStateChanged() { super.drawableStateChanged(); @Suppress("SENSELESS_COMPARISON") if (frame != null) frame.invalidate() }

        private inner class Frame(c: Context) : FrameLayout(c) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val path = Path()
            private val corner = dp(cornerDp).toFloat()
            override fun dispatchDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
                path.rewind(); path.addRoundRect(0f, 0f, w, h, corner, corner, Path.Direction.CW)
                c.save(); c.clipPath(path); super.dispatchDraw(c); c.restore()
                fun ring(inset: Float, width: Float, color: Int) {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = width; paint.color = color
                    c.drawRoundRect(inset, inset, w - inset, h - inset, corner - inset, corner - inset, paint) // theme-ok: a picture's corner, the same in every theme
                }
                ring(d / 2f, d, t.colors.textSecondary)
                val on = this@Tile.isSelected || mark == true
                if (this@Tile.isSelected) ring(1.5f * d, 3f * d, t.colors.accent)
                if (on) { // a check on a disc: more than a color
                    val r = (if (about != null) 13f else 9f) * d; val x = w - r - 7f * d; val y = r + 7f * d
                    paint.style = Paint.Style.FILL; paint.color = t.colors.accent; c.drawCircle(x, y, r, paint)
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = r / 5.5f; paint.color = t.colors.background; paint.strokeCap = Paint.Cap.ROUND
                    c.drawCircle(x, y, r, paint)
                    path.rewind(); path.moveTo(x - 0.42f * r, y + 0.02f * r); path.lineTo(x - 0.1f * r, y + 0.34f * r); path.lineTo(x + 0.44f * r, y - 0.3f * r); c.drawPath(path, paint)
                }
                if (this@Tile.isFocused) { ring(1.5f * d, 3f * d, t.colors.textPrimary); ring(4f * d, 2f * d, t.colors.background) }
                if (this@Tile.isPressed) { paint.style = Paint.Style.FILL; paint.color = t.colors.ripple; c.drawRoundRect(0f, 0f, w, h, corner, corner, paint) } // theme-ok: as above
            }
        }
    }

    companion object {
        const val EXTRA_WALLPAPERS = "wallpapers"
        fun intent(c: Context, wallpapers: Boolean) = Intent(c, ThemeActivity::class.java).putExtra(EXTRA_WALLPAPERS, wallpapers)
        /** The lower part's share of the page's height with the row (G2), and with a confirmation (G4). */
        const val ROW_SHARE = 0.30f
        const val ASK_SHARE = 0.40f
        private const val TILE_RATIO = 1.5f
        private const val ROW_RATIO = 1.5f
        private const val PHOTO = "photo:"
        private const val FIRST = "first-tile"
        private const val TITLE = "title"
        private const val MESSAGE_MS = 4000L
        private const val S_PICKED = "picked"
        private const val S_TARGET = "target"
        private const val S_OFFER = "offer"
        private const val S_SCROLL = "scroll"
        private const val S_CARD = "card"
    }
}
