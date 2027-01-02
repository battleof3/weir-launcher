package dev.cleanroom.launcher.report

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.settings.SettingItem
import dev.cleanroom.launcher.settings.SettingsScroll
import dev.cleanroom.launcher.settings.SettingsViews
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.LookFade
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.MessageText
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.syncLayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Task 035: the page that puts a report together and shows all of it. The launcher sends nothing: a browser opens GitHub's form with the report in
 * its address, or the user shares or copies the text.
 */
class ReportActivity : ComponentActivity() {
    private val app get() = application as LauncherApp
    private val draft get() = app.report
    private val base = ReportAddress.base(BuildConfig.PROJECT_URL)
    private lateinit var root: FrameLayout
    private lateinit var scroll: SettingsScroll
    private lateinit var content: LinearLayout
    private lateinit var views: SettingsViews
    private lateinit var bar: MessageText
    private var t: Theme = ThemeManager.current

    private lateinit var label: TextView
    private lateinit var field: EditText
    private lateinit var room: TextView
    private lateinit var clear: View
    private val switches = HashMap<ReportPart, View>()
    private lateinit var crashBox: View
    private lateinit var whole: TextView
    private lateinit var notice: TextView
    private lateinit var why: TextView
    private var open: Button? = null
    private lateinit var choice: LinearLayout

    /** What there is to report, read when the page comes to the front. The crash comes from [CrashStore]. */
    private var phone = emptyList<String>()
    private var settings = emptyList<String>()
    private var access = emptyList<String>()
    private var browsers = emptyList<Browsers.Browser>()
    private var browser: Browsers.Browser? = null
    private var looked = false

    private val closeChoice = object : OnBackPressedCallback(false) { override fun handleOnBackPressed() = offer(false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UiScale.factor = UiScale.forStep(app.settings.sizeStepNow()) // the page may be the first screen of the process
        WindowCompat.setDecorFitsSystemWindows(window, false)
        draft.restore(savedInstanceState)
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_CRASH, false)) { draft.kind = ReportKind.PROBLEM; draft.set[ReportPart.CRASH] = true }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = SettingsScroll(this).apply { addView(content); defaultFocusHighlightEnabled = false }
        root = FrameLayout(this).apply { addView(scroll, FrameLayout.LayoutParams(-1, -1)) }
        setContentView(root)
        syncLayoutDirection(resources.configuration)
        dev.cleanroom.launcher.ui.roomForMessage(content) { bar }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        onBackPressedDispatcher.addCallback(this, closeChoice)
        build(t)
        DebugAids.reportPage(this)
        app.crashes.look()
        savedInstanceState?.getInt(S_Y)?.let { y -> scroll.post { scroll.scrollTo(0, y) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { app.themes.theme.collect { if (it !== t) { build(it); read() } } }
                launch { app.crashes.state.collect { refresh() } }
            }
        }
    }

    /** DEBUG_REPORT `words` and `text`. */
    internal fun put(words: String) { field.setText(words); field.setSelection(field.length()) }
    internal fun shown() = whole.text.toString() to notice.text.toString()

    private val lookFade by lazy { LookFade(window, root, seeThrough = false) }
    override fun onStart() { super.onStart(); lookFade.register() }
    override fun onStop() { super.onStop(); lookFade.unregister() }
    override fun onResume() { super.onResume(); read() }
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean { app.themes.onTouch(ev); return super.dispatchTouchEvent(ev) }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); draft.save(outState); outState.putInt(S_Y, scroll.scrollY) }

    private fun read() {
        lifecycleScope.launch {
            withContext(Dispatchers.Default) {
                val p = ReportReader.phone(this@ReportActivity); val s = ReportReader.settings(app); val a = ReportReader.access(this@ReportActivity)
                val all = if (base == null) emptyList() else Browsers.all(this@ReportActivity)
                val one = Browsers.default(this@ReportActivity, all)
                withContext(Dispatchers.Main) { phone = p; settings = s; access = a; browsers = all; browser = one; looked = true; refresh() }
            }
        }
    }

    // ------------------------------------------------------------------ building

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()
    private fun card(title: Int): LinearLayout {
        content.addView(views.sectionHeader(getString(title)))
        return views.card().also { content.addView(it, views.cardParams()) }
    }
    private fun LinearLayout.add(v: View) = addView(v, LinearLayout.LayoutParams(-1, -2))

    private fun build(theme: Theme) {
        t = theme; views = SettingsViews(this, theme, pad = 16f)
        ThemeKit.applyWindow(this, theme)
        val typing = if (this::field.isInitialized && field.isFocused) field.selectionStart to field.selectionEnd else null
        content.removeAllViews(); switches.clear()
        content.addView(views.titleBar(getString(R.string.report_title)) { finish() })

        card(R.string.report_sec_words).add(views.panelBox().apply {
            val kinds = listOf(getString(R.string.report_problem), getString(R.string.report_idea))
            addView(views.pills(getString(R.string.report_kind), kinds, draft.kind.ordinal) { i -> draft.kind = ReportKind.entries[i]; refresh() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8f) })
            label = views.panelText("", secondary = false).apply { isFocusable = false; labelFor = R.id.report_words }
            add(label)
            field = newField()
            add(field)
            room = views.panelText("")
            clear = views.panelButton(getString(R.string.report_clear)) { field.setText(""); field.requestFocus() }
            add(views.panelButtons(clear, room.apply { minHeight = dp(48f); gravity = Gravity.CENTER_VERTICAL }))
        })

        val along = card(R.string.report_sec_along)
        for (p in ReportPart.entries) {
            val (name, note) = when (p) {
                ReportPart.PHONE -> R.string.report_part_phone to R.string.report_part_phone_note
                ReportPart.SETTINGS -> R.string.report_part_settings to R.string.report_part_settings_note
                ReportPart.ACCESS -> R.string.report_part_access to R.string.report_part_access_note
                ReportPart.CRASH -> R.string.report_part_crash to R.string.report_part_crash_note
            }
            val item = SettingItem.Toggle("report_${p.name}", getString(name), getString(note), draft.on(p)) { on -> draft.set[p] = on; refresh(); true }
            val row = views.itemRow(item, { item }, { false }) {}
            switches[p] = row
            if (p != ReportPart.CRASH) along.add(row)
            else {
                crashBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    add(row)
                    add(views.panelBox().apply { addView(views.panelButton(getString(R.string.report_crash_remove)) { app.crashes.remove() }, LinearLayout.LayoutParams(-2, -2)) })
                }
                along.add(crashBox)
            }
        }

        card(R.string.report_sec_whole).add(views.panelBox().apply {
            if (resources.configuration.locales[0].language != "en") add(views.panelText(getString(R.string.report_english)))
            whole = views.panelText("", secondary = false).apply {
                // Each line goes by its own first letter: the report's from left to right, the user's own as they are written.
                textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR; textAlignment = View.TEXT_ALIGNMENT_TEXT_START
                setPadding(0, dp(12f), 0, dp(4f))
            }
            add(whole)
        })

        card(R.string.report_sec_send).add(views.panelBox().apply {
            if (base != null) add(views.panelText(getString(R.string.report_public)).apply { setPadding(0, dp(12f), 0, dp(4f)) })
            notice = views.panelText("", secondary = false).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
            add(notice)
            why = views.panelText("")
            add(why)
            val buttons = ArrayList<View>()
            open = if (base == null) null else (views.panelButton(getString(R.string.report_open)) { openOnGitHub() } as Button).also { buttons += it }
            buttons += views.panelButton(getString(R.string.report_share)) { share() }
            buttons += views.panelButton(getString(R.string.report_copy)) { copy() }
            if (views.smallRoom()) for (b in buttons) add(b) else add(views.panelButtons(*buttons.toTypedArray()))
            choice = LinearLayout(this@ReportActivity).apply { orientation = LinearLayout.VERTICAL }
            add(choice)
        })
        content.addView(View(this), LinearLayout.LayoutParams(-1, dp(24f)))

        if (this::bar.isInitialized) root.removeView(bar)
        bar = views.messageBar(); root.addView(bar, views.messageParams())
        if (typing != null) { field.requestFocus(); field.setSelection(typing.first.coerceIn(0, field.length()), typing.second.coerceIn(0, field.length())) }
        ViewCompat.requestApplyInsets(root)
        if (closeChoice.isEnabled) offer(true)
        refresh()
    }

    private fun newField() = EditText(this).apply {
        id = R.id.report_words
        isSaveEnabled = false // the draft holds it
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        minLines = 4; gravity = Gravity.TOP or Gravity.START
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG; textAlignment = View.TEXT_ALIGNMENT_TEXT_START
        setTextSize(TypedValue.COMPLEX_UNIT_SP, t.type.rowSp)
        background = HomeKit.surface(this@ReportActivity, t, t.colors.field, ThemeKit.dp(this@ReportActivity, t.shapes.fieldDp), trim = false)
        (background as? android.graphics.drawable.GradientDrawable)?.setStroke(maxOf(1, dp(1f)), t.colors.divider) // a field of the card's own color still shows
        ThemeKit.styleField(this, t)
        setPaddingRelative(dp(14f), dp(10f), dp(14f), dp(10f))
        filters = arrayOf(MaxCharacters)
        setText(draft.words)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { draft.words = e?.toString().orEmpty(); refresh() }
        })
    }

    /** At most [Report.MAX_WORDS] characters as the user counts them; of a longer insertion the beginning stays. */
    private object MaxCharacters : InputFilter {
        override fun filter(s: CharSequence, start: Int, end: Int, d: Spanned, ds: Int, de: Int): CharSequence? {
            val put = s.subSequence(start, end).toString()
            val before = d.substring(0, ds); val after = d.substring(de)
            fun ok(x: String) = before.length + x.length + after.length <= MOST && (before.length + x.length + after.length <= Report.MAX_WORDS || Report.count(before + x + after) <= Report.MAX_WORDS)
            if (put.isEmpty() || ok(put)) return null
            val ends = Report.ends(put)
            var low = 0; var high = ends.size
            while (high - low > 1) { val mid = (low + high) / 2; if (ok(put.substring(0, ends[mid - 1]))) low = mid else high = mid }
            return if (low == 0) "" else s.subSequence(start, start + ends[low - 1])
        }
        /** A character can be made of any number of marks; the saved state has to stay small. */
        private const val MOST = 30_000
    }

    // ------------------------------------------------------------------ what is shown

    private fun facts() = ReportFacts(ReportReader.version(), phone, settings, access, app.crashes.state.value?.crash?.lines.orEmpty()).only(ReportPart.entries.filter(draft::on).toSet())
    private fun text() = Report.text(draft.kind, draft.words, facts())

    /** Everything that follows the words, the kind and the switches. */
    private fun refresh() {
        if (!this::choice.isInitialized) return
        label.setText(if (draft.kind == ReportKind.PROBLEM) R.string.report_words_problem else R.string.report_words_idea)
        val n = if (draft.words.length < Report.MAX_WORDS - NEAR) Report.MAX_WORDS else Report.MAX_WORDS - Report.count(draft.words)
        room.visibility = if (n <= NEAR) View.VISIBLE else View.GONE
        if (n <= NEAR) room.text = resources.getQuantityString(R.plurals.report_left, n, n)
        clear.visibility = if (draft.words.isEmpty()) View.GONE else View.VISIBLE
        for ((p, v) in switches) views.setToggle(v, draft.on(p))
        crashBox.visibility = if (app.crashes.state.value == null) View.GONE else View.VISIBLE
        val s = text()
        if (whole.text.toString() != s) whole.text = s
        val none = looked && base != null && browsers.isEmpty()
        val words = Report.hasWords(draft.words)
        val can = base != null && !none && words
        open?.let { it.isEnabled = can; it.setTextColor(if (can) t.colors.accent else t.colors.textDisabled) }
        why.visibility = if (base == null || can) View.GONE else View.VISIBLE
        if (why.visibility == View.VISIBLE) why.setText(if (none) R.string.report_no_browser else R.string.report_need_words)
        root.removeCallbacks(fit); root.postDelayed(fit, FIT_MS)
    }

    /** C2: what the address has no room for. A moment after the last letter. */
    private val fit = Runnable {
        val miss = address()?.let { a -> a.missing.map { m -> getString(name(m, m in a.gone)) } }.orEmpty()
        val s = if (miss.isEmpty()) "" else getString(R.string.report_too_long, miss.joinToString(", "))
        if (notice.text.toString() != s) notice.text = s
        notice.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
    }
    private fun name(m: Missing, all: Boolean) = when (m) {
        Missing.CRASH -> if (all) R.string.report_miss_crash_all else R.string.report_miss_crash
        Missing.SETTINGS -> if (all) R.string.report_miss_settings_all else R.string.report_miss_settings
        Missing.ACCESS -> if (all) R.string.report_miss_access_all else R.string.report_miss_access
        Missing.WORDS -> R.string.report_miss_words
        Missing.TITLE -> R.string.report_miss_title
    }
    private fun address() = base?.let { ReportAddress.make(it, draft.kind, draft.words, facts()) }

    // ------------------------------------------------------------------ sending

    private fun openOnGitHub() {
        val url = address()?.url ?: return
        if (DebugAids.reportAddress(this, url)) return told()
        val b = browser
        if (b == null) offer(true) else go(b, url)
    }
    private fun go(b: Browsers.Browser, url: String) { if (Browsers.open(this, b, url)) { offer(false); told() } else { say(R.string.report_no_browser); read() } }

    /** No browser is the phone's default: the installed ones, and nothing else. */
    private fun offer(on: Boolean) {
        closeChoice.isEnabled = on
        choice.removeAllViews()
        if (!on) return
        choice.add(views.panelText(getString(R.string.report_open_with), secondary = false).apply { isFocusable = false; ViewCompat.setAccessibilityHeading(this, true) })
        for (b in browsers) choice.add(views.plainRow(b.label, null) { address()?.let { go(b, it.url) } })
        choice.post { if (choice.childCount > 1) { val r = android.graphics.Rect(0, 0, choice.width, choice.height); choice.requestRectangleOnScreen(r); choice.getChildAt(1).requestFocus() } }
    }

    private fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text())
            .putExtra(Intent.EXTRA_SUBJECT, Report.title(draft.words).ifEmpty { draft.kind.heading })
        try { startActivity(Intent.createChooser(send, null)); told() } catch (e: android.content.ActivityNotFoundException) { /* the chooser itself says that no app is there */ }
    }

    private fun copy() {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.report_title), text()))
        if (Build.VERSION.SDK_INT < 33) say(R.string.report_copied) // later ones show it themselves
        told()
    }

    /** The line in About goes once a report with the crash went out. */
    private fun told() { if (draft.on(ReportPart.CRASH)) app.crashes.told() }
    private fun say(s: Int) = bar.show(getString(s), 3500)

    companion object {
        private const val EXTRA_CRASH = "crash"
        private const val S_Y = "y"
        private const val NEAR = 200
        private const val FIT_MS = 120L
        /** [crash]: from the line about it in About. */
        fun open(a: Activity, crash: Boolean = false) = a.startActivity(Intent(a, ReportActivity::class.java).putExtra(EXTRA_CRASH, crash))
    }
}
