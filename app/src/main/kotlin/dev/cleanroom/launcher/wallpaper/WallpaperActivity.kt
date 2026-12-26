package dev.cleanroom.launcher.wallpaper

import android.graphics.Bitmap
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.DotPosition
import dev.cleanroom.launcher.settings.ExpandBox
import dev.cleanroom.launcher.settings.SettingsScroll
import dev.cleanroom.launcher.settings.SettingsViews
import dev.cleanroom.launcher.theme.Accents
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.theme.WallpaperPreviewView
import dev.cleanroom.launcher.theme.WallpaperRenderer
import dev.cleanroom.launcher.theme.WallpaperTones
import dev.cleanroom.launcher.theme.Wallpapers
import dev.cleanroom.launcher.ui.syncLayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Task 012 A1: the matching wallpapers of the chosen theme, opened from Appearance. A tap on a preview asks, below it, where
 * the wallpaper goes and then confirms; both questions are in the page (012 C). Back closes the question first. The picked
 * wallpaper, the question and the scroll position survive recreation and the process being ended.
 */
class WallpaperActivity : ComponentActivity() {
    private val app get() = application as LauncherApp
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var scroll: SettingsScroll
    private lateinit var views: SettingsViews
    private lateinit var messageBar: TextView
    private var t: Theme = ThemeManager.current
    private var themeId = ""

    private var picked: String? = null
    private var target: WallpaperTarget? = null
    private var box: ExpandBox? = null
    private val previews = LinkedHashMap<String, WallpaperPreviewView>()
    /** Drawn previews, kept while the screen lives (a theme change only redraws what is on top of them). */
    private val images = HashMap<String, Bitmap>()
    private val drawing = Mutex()
    /** The scroll position to return to, until the page has been laid out with it (QA r28 p1: a second [rebuild] before that lost it). */
    private var restoreY = 0
    private var supported = true

    private val closeOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { closeQuestion() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(24f)) }
        scroll = SettingsScroll(this).apply { addView(content); defaultFocusHighlightEnabled = false }
        root = FrameLayout(this).apply { addView(scroll, FrameLayout.LayoutParams(-1, -1)) }
        setContentView(root)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        savedInstanceState?.let { st ->
            picked = st.getString(S_PICKED)
            target = st.getString(S_TARGET)?.let { n -> WallpaperTarget.entries.firstOrNull { it.name == n } }
            restoreY = st.getInt(S_SCROLL)
        }
        onBackPressedDispatcher.addCallback(this, closeOnBack)
        rebuild()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { app.themes.theme.collect { if (it !== t) rebuild() } }
                launch { app.settings.state.filterNotNull().map { it.themeId }.distinctUntilChanged().collect { if (it != themeId) rebuild() } }
                launch { WallpaperSetter.status.collect { onStatus(it) } }
            }
        }
    }

    /** Task 014 D3: the cross-fade after a wallpaper change. */
    private val lookFade by lazy { dev.cleanroom.launcher.theme.LookFade(window, root, seeThrough = false) }
    override fun onStart() { super.onStart(); lookFade.register(); if (letGo) { letGo = false; rebuild() } }
    /** Task 011 B3: the previews take tens of megabytes, so a screen nobody sees doesn't hold them; they are drawn again when it is back. */
    override fun onStop() {
        super.onStop(); lookFade.unregister()
        if (!isChangingConfigurations) { letGo = true; drawingNow?.cancel(); drawingNow = null; images.clear(); for (v in previews.values) v.image = null }
    }
    private var letGo = false
    private var drawingNow: kotlinx.coroutines.Job? = null
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean { (application as LauncherApp).themes.onTouch(ev); return super.dispatchTouchEvent(ev) }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(S_PICKED, picked)
        outState.putString(S_TARGET, target?.name)
        outState.putInt(S_SCROLL, if (restoreY > 0) restoreY else scroll.scrollY)
    }

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    /**
     * The theme chosen now, as its Home would look over [w], in the variant [w] is meant for (014 C1; of the pair Daylight and
     * Night the one of that variant). Wallpaper tint takes its colors from that wallpaper.
     */
    private fun themeFor(w: Wallpaper): Theme {
        val s = app.settings.current()
        val chosen = Themes.byId(s.themeId, BuildConfig.DEBUG)
        val spec = if (chosen.only == null) chosen else if (w.dark) Themes.NIGHT else Themes.DAYLIGHT
        val tone = w.tone
        if (!spec.usesWallpaper || tone == null) return app.themes.variant(spec, w.dark, s.accentId)
        val primary = android.graphics.Color.rgb(tone.r.toInt(), tone.g.toInt(), tone.b.toInt()) // theme-ok: the wallpaper's own color, not a choice made here
        return spec.resolve(w.dark, WallpaperTones(primary, null, null, false))
    }

    private fun rebuild() {
        val s = app.settings.current()
        themeId = s.themeId
        val darkShown = app.themes.shown(s).dark
        val list = Wallpapers.shownFirst(Themes.byId(s.themeId, BuildConfig.DEBUG).id, darkShown)
        if (list.isEmpty()) { finish(); return } // Default has none (A3)
        if (restoreY == 0) restoreY = scroll.scrollY
        if (list.none { it.id == picked }) { picked = null; target = null }
        supported = WallpaperSetter.supported(this)
        t = ThemeManager.current
        views = SettingsViews(this, t)
        ThemeKit.applyWindow(this, t)
        if (this::messageBar.isInitialized) root.removeView(messageBar)
        messageBar = views.messageBar().also { root.addView(it, views.messageParams()) }
        if (WallpaperSetter.status.value in listOf(WallpaperSetter.Status.DONE, WallpaperSetter.Status.FAILED)) root.post { onStatus(WallpaperSetter.status.value) }
        val focused = previews.entries.firstOrNull { it.value.isFocused }?.key
        content.removeAllViews()
        previews.clear(); box = null
        content.addView(views.titleBar(getString(R.string.wallpaper_title)) { finish() })
        content.addView(views.panelBox().apply {
            addView(views.panelText(getString(if (supported) R.string.wallpaper_intro else R.string.wallpaper_not_allowed)))
        })
        val screen = WallpaperSetter.screenSize(this)
        val ratio = screen.y.toFloat() / screen.x
        val window = resources.displayMetrics
        // Large, and with a little of the next one (or of the question) still in view.
        val width = minOf((window.widthPixels * 0.66f).toInt(), (window.heightPixels * 0.62f / ratio).toInt())
        val locale = resources.configuration.locales[0]
        val date = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale).format(Date())
        val dotLeft = when (s.dotPosition) { DotPosition.LEFT -> true; DotPosition.RIGHT -> false; DotPosition.STRIP -> null }
        var group: Boolean? = null
        for (w in list) {
            if (group != w.dark) {
                group = w.dark
                content.addView(views.sectionHeader(getString(if (w.dark) R.string.wallpaper_group_dark else R.string.wallpaper_group_light)))
            }
            val name = getString(w.nameRes)
            val view = WallpaperPreviewView(this, themeFor(w), w, ratio, getString(R.string.theme_preview_label), getString(R.string.theme_preview_line),
                date, dotLeft, s.stripLeft, getString(R.string.wallpaper_selected))
            view.contentDescription = getString(if (w.dark) R.string.wallpaper_preview_dark else R.string.wallpaper_preview_light, name)
            view.isSelected = w.id == picked
            view.setOnClickListener { pick(w) }
            previews[w.id] = view
            content.addView(view, LinearLayout.LayoutParams(width, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(12f) })
            content.addView(TextView(this).apply {
                text = name; gravity = Gravity.CENTER
                textSize = t.type.rowSp; setTextColor(t.colors.textPrimary); typeface = ThemeKit.typeface(context, t.type.medium)
                setPadding(0, dp(8f), 0, dp(4f))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // the preview says it
            }, LinearLayout.LayoutParams(-1, -2))
            draw(w, view, width, Math.round(width * ratio))
            if (w.id == picked && supported) openQuestion(animate = false)
        }
        closeOnBack.isEnabled = box != null
        focused?.let { previews[it]?.requestFocus() }
        // Before a frame is drawn and after the layout: a position set earlier is cut to what the page has room for by then.
        OneShotPreDrawListener.add(scroll) { if (restoreY > 0) { scroll.scrollTo(0, restoreY); restoreY = 0 } }
    }

    /** One after the other, off the main thread. */
    private fun draw(w: Wallpaper, view: WallpaperPreviewView, width: Int, height: Int) {
        if (letGo) return // not on screen: drawn when it is back
        val key = w.themeId + "-" + w.id
        images[key]?.let { view.image = it; return }
        val all = drawingNow ?: kotlinx.coroutines.SupervisorJob(lifecycleScope.coroutineContext[kotlinx.coroutines.Job]).also { drawingNow = it }
        lifecycleScope.launch(all) {
            view.image = drawing.withLock { images[key] ?: withContext(Dispatchers.Default) { WallpaperRenderer.render(w, width, height) }.also { images[key] = it } }
        }
    }

    // ------------------------------------------------------------------ the questions below the picked preview

    private fun pick(w: Wallpaper) {
        if (WallpaperSetter.status.value == WallpaperSetter.Status.WORKING) return
        if (picked == w.id && box != null) { closeQuestion(); return }
        box?.let { content.removeView(it) }
        box = null
        picked = w.id; target = null
        for ((id, v) in previews) v.isSelected = id == w.id
        if (supported) openQuestion(animate = true)
    }

    private fun closeQuestion() {
        val b = box ?: return
        box = null; target = null; closeOnBack.isEnabled = false
        val view = previews[picked]
        picked = null
        view?.isSelected = false
        scroll.follow = null
        b.close(true) { content.removeView(b); if (view != null && !view.isInTouchMode) view.requestFocus() }
    }

    private fun openQuestion(animate: Boolean) {
        val view = previews[picked] ?: return
        val b = ExpandBox(this)
        b.setBody(question())
        content.addView(b, content.indexOfChild(view) + 2, LinearLayout.LayoutParams(-1, -2)) // below the name
        box = b
        closeOnBack.isEnabled = true
        if (!animate) { b.jumpTo(1f); return }
        // The question is what matters now: it is brought into view, however tall the preview above it is.
        scroll.follow = { scroll.keepVisible(b, b) }
        b.open(true) { scroll.postDelayed({ if (box === b) scroll.follow = null }, 50); focusQuestion() }
    }

    /** The next question, or the progress, in the same place. */
    private fun refreshQuestion() {
        val b = box ?: return
        b.setBody(question())
        scroll.follow = { scroll.keepVisible(b, b) }
        b.post { scroll.postDelayed({ if (box === b) scroll.follow = null }, 50); focusQuestion() }
    }

    private fun focusQuestion() {
        val b = box ?: return
        val reader = getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        if (!reader && b.isInTouchMode) return
        val first = b.body?.findViewWithTag<View>(FIRST) ?: return
        if (!b.isInTouchMode) first.requestFocus()
        if (reader) first.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
    }

    private fun question(): View {
        val w = Wallpapers.of(Themes.byId(themeId, BuildConfig.DEBUG).id).first { it.id == picked }
        if (WallpaperSetter.status.value == WallpaperSetter.Status.WORKING) return working()
        val cancel = views.panelButton(getString(android.R.string.cancel)) { closeQuestion() }
        val goal = target
        if (goal == null) {
            val choices = listOf(WallpaperTarget.HOME to R.string.wallpaper_home, WallpaperTarget.LOCK to R.string.wallpaper_lock,
                WallpaperTarget.BOTH to R.string.wallpaper_both).map { (k, label) -> views.panelButton(getString(label)) { target = k; refreshQuestion() } }
            choices.first().tag = FIRST
            return views.question(getString(R.string.wallpaper_where, getString(w.nameRes)), getString(R.string.wallpaper_where_note), *choices.toTypedArray(), cancel)
        }
        val confirm = views.panelButton(getString(R.string.wallpaper_set)) { WallpaperSetter.set(app, w, goal); refreshQuestion() }
        confirm.tag = FIRST
        val title = when (goal) { WallpaperTarget.HOME -> R.string.wallpaper_confirm_home; WallpaperTarget.LOCK -> R.string.wallpaper_confirm_lock; WallpaperTarget.BOTH -> R.string.wallpaper_confirm_both }
        return views.question(getString(title, getString(w.nameRes)), getString(R.string.wallpaper_confirm_note) +
            // Android shows Home's picture on the lock screen as long as that one has none of its own (QA r24 p1 usability 1).
            (if (goal == WallpaperTarget.HOME && WallpaperSetter.lockFollowsHome(this)) " " + getString(R.string.wallpaper_confirm_lock_follows) else ""), confirm, cancel)
    }

    /** Shown only if setting takes longer than half a second. */
    private fun working(): View = views.panelBox().apply {
        val line = views.panelText(getString(R.string.wallpaper_setting), secondary = false).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(t.colors.accent)
        }
        addView(line); addView(bar, ViewGroup.LayoutParams(-1, dp(16f)))
        visibility = View.INVISIBLE
        postDelayed({ visibility = View.VISIBLE }, 500)
    }

    private fun onStatus(status: WallpaperSetter.Status) {
        when (status) {
            WallpaperSetter.Status.DONE, WallpaperSetter.Status.FAILED -> {
                closeQuestion()
                val left = MESSAGE_MS - (android.os.SystemClock.uptimeMillis() - WallpaperSetter.finishedAt)
                if (left <= 0) WallpaperSetter.acknowledge()
                else message(getString(if (status == WallpaperSetter.Status.DONE) R.string.wallpaper_done else R.string.wallpaper_failed), left)
            }
            else -> Unit
        }
    }

    private var hideMessage: Runnable? = null
    private fun message(text: CharSequence, ms: Long) {
        messageBar.text = text
        messageBar.visibility = View.VISIBLE
        hideMessage?.let { messageBar.removeCallbacks(it) }
        hideMessage = Runnable { messageBar.visibility = View.GONE; WallpaperSetter.acknowledge() }.also { messageBar.postDelayed(it, ms) }
    }

    private companion object {
        const val S_PICKED = "picked"
        const val S_TARGET = "target"
        const val S_SCROLL = "scroll"
        const val FIRST = "first-button"
        const val MESSAGE_MS = 4000L
    }
}
