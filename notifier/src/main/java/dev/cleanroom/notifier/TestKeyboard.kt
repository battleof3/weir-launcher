package dev.cleanroom.notifier

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Region
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Task 021 F: a small input method for testing how the launcher makes room for a keyboard. Id
 * `dev.cleanroom.notifier/.TestKeyboard`. Keys: a to z, space, delete and "go" (the editor's own action).
 *
 *   adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd kbd [extras]
 *     --ei height DP      height of the keys' view (default 300), without the navigation bar
 *     --ez animate true   a change of height while open slides over 250 ms; false (default): at once
 *     --ez floating true  a small panel over the app; the keyboard reports that it covers nothing
 *     --ez bar true       a suggestions bar of 44 dp above the keys, through the platform's candidates view
 *     --ez tall true      the keyboard's window begins 24 dp above the bar, as with keyboards that keep room above themselves. Only then does
 *                         Android 14 tell the app about the bar: it drops the inset of a window that begins with the bar
 *     --ez keys false     the suggestions bar alone, as with a hardware keyboard
 *     --ez reset true     back to the defaults (before the other extras are applied)
 *
 * With a hardware keyboard (the emulator has one) the keys show only with `settings put secure show_ime_with_hard_keyboard 1`;
 * with 0, `bar true` still shows the bar (set it before the field is tapped).
 * What is not given stays. The values are kept across restarts.
 */
class TestKeyboard : InputMethodService() {
    private var keysView: KeysView? = null
    private var barView: View? = null

    private fun prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val heightDp get() = prefs().getInt("height", 300)
    private val animated get() = prefs().getBoolean("animate", false)
    private val floating get() = prefs().getBoolean("floating", false)
    private val keys get() = prefs().getBoolean("keys", true)
    private val bar get() = prefs().getBoolean("bar", false) || !keys

    override fun onCreate() {
        super.onCreate()
        running = this
    }

    /** The time tools/open_bench.py reads. */
    override fun onWindowShown() {
        super.onWindowShown()
        Log.i("TestKeyboard", "shown at ${android.os.SystemClock.uptimeMillis()}")
    }

    override fun onDestroy() {
        running = null
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode() = false

    /** The platform says no with a hardware keyboard, unless `show_ime_with_hard_keyboard` is on. */
    override fun onEvaluateInputViewShown(): Boolean {
        val platform = super.onEvaluateInputViewShown()
        return keys && platform
    }

    override fun onCreateInputView(): View = KeysView(this).also { keysView = it; it.show(dp(heightDp), floating) }

    /**
     * The platform's candidates view is shown whenever the keys are; the bar in it is hidden or not. A candidates view first
     * shown while the keyboard is open is not laid out, so showing it only when the bar is asked for does not work.
     */
    override fun onCreateCandidatesView(): View {
        val bar = object : TextView(this) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec(dp(44), MeasureSpec.EXACTLY))
        }
        bar.text = "suggestion    suggestions bar    another"
        bar.gravity = Gravity.CENTER
        bar.setTextColor(Color.BLACK)
        bar.setBackgroundColor(0xFFFFC94D.toInt())
        barView = bar
        return FrameLayout(this).also { barFrame = it; it.addView(bar); showBar() }
    }

    /**
     * [setCandidatesViewShown] alone leaves the frame around the candidates view as it was last set up, so a bar asked for
     * while the window is up may stay undrawn. Switching the (unused) extract view off and on makes the platform set it again.
     */
    private fun showCandidates(shown: Boolean) {
        setCandidatesViewShown(shown)
        setExtractViewShown(false)
        setExtractViewShown(true)
    }

    private var barFrame: View? = null
    private val tall get() = prefs().getBoolean("tall", false)
    private fun showBar() { barView?.visibility = if (bar) View.VISIBLE else View.GONE; barFrame?.setPadding(0, if (tall && bar) dp(24) else 0, 0, 0) }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        showBar()
        // Without keys nothing else brings the window up; with them, asking here would open a window for every editor.
        if (!onEvaluateInputViewShown()) showCandidates(bar && hasEditor(attribute))
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keysView?.show(dp(heightDp), floating)
        showBar()
        showCandidates(true)
    }

    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean {
        if (onEvaluateInputViewShown() || !bar) return super.onShowInputRequested(flags, configChange)
        // No input view, only the bar. Saying yes lets the platform count the keyboard as visible, as with a real one.
        showCandidates(true)
        return true
    }

    override fun onFinishInput() {
        setCandidatesViewShown(false)
        super.onFinishInput()
    }

    override fun onComputeInsets(out: Insets) {
        super.onComputeInsets(out)
        barView?.let { if (tall && it.isShown) { val at = IntArray(2); it.getLocationInWindow(at); out.visibleTopInsets = at[1] } }
        if (!floating) return
        val decor = window.window?.decorView ?: return
        out.contentTopInsets = decor.height
        out.visibleTopInsets = decor.height
        out.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        out.touchableRegion.setEmpty()
        keysView?.let { if (it.isShown) add(out.touchableRegion, it.panel) }
        barView?.let { if (it.isShown) add(out.touchableRegion, it) }
    }

    private fun add(region: Region, v: View) {
        val at = IntArray(2)
        v.getLocationInWindow(at)
        region.op(Rect(at[0], at[1], at[0] + v.width, at[1] + v.height), Region.Op.UNION)
    }

    private fun hasEditor(info: EditorInfo?) = info != null && info.inputType != InputType.TYPE_NULL

    /** Applies the stored values to a keyboard that is open. */
    private fun apply() {
        keysView?.show(dp(heightDp), floating, animated && isInputViewShown)
        showBar()
        val open = currentInputStarted && hasEditor(currentInputEditorInfo) && window.window?.decorView?.isShown == true
        updateInputViewShown()
        if (open) {
            val wanted = onEvaluateInputViewShown()
            showCandidates(wanted || bar)
            if (wanted && android.os.Build.VERSION.SDK_INT >= 28 && !isInputViewShown) requestShowSelf(0) // the window was up for the bar alone
        }
        window.window?.decorView?.requestLayout()
    }

    private fun press(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            DELETE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            GO -> {
                val action = currentInputEditorInfo.imeOptions and EditorInfo.IME_MASK_ACTION
                Log.i(TAG, "go action=$action")
                ic.performEditorAction(action)
            }
            SPACE -> ic.commitText(" ", 1)
            else -> ic.commitText(key, 1)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    /** The keys' view: as high as asked for. Its panel fills it, or floats in its middle. */
    private inner class KeysView(c: Context) : FrameLayout(c) {
        val panel = LinearLayout(c)
        private var high = 0
        private var slide: ValueAnimator? = null

        init {
            panel.orientation = LinearLayout.VERTICAL
            for (row in listOf("q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m $DELETE", "$SPACE $GO")) {
                val line = LinearLayout(c)
                for (key in row.split(' ')) {
                    val block = TextView(c)
                    block.text = key
                    block.textSize = 18f
                    block.gravity = Gravity.CENTER
                    block.setTextColor(Color.WHITE)
                    block.background = GradientDrawable().apply { setColor(if (key == GO) 0xFF2F6FD6.toInt() else 0xFF5A6068.toInt()) }
                    block.setOnClickListener { press(key) }
                    val weight = if (key == SPACE) 4f else 1f
                    line.addView(block, LinearLayout.LayoutParams(0, MATCH_PARENT, weight).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
                }
                panel.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            }
            addView(panel)
        }

        fun show(height: Int, float: Boolean, sliding: Boolean = false) {
            panel.setBackgroundColor(0xFF2B2F36.toInt())
            panel.layoutParams = LayoutParams(MATCH_PARENT, MATCH_PARENT).apply {
                if (float) setMargins(dp(40), dp(24), dp(40), dp(24))
            }
            slide?.cancel()
            if (sliding && high > 0 && high != height) {
                slide = ValueAnimator.ofInt(high, height).apply {
                    duration = 250
                    addUpdateListener { high = it.animatedValue as Int; requestLayout() }
                    start()
                }
            } else {
                high = height
                requestLayout()
            }
        }

        override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec(high, MeasureSpec.EXACTLY))
    }

    companion object {
        private const val TAG = "NotifierKbd"
        private const val PREFS = "test_keyboard"
        private const val DELETE = "del"
        private const val GO = "go"
        private const val SPACE = "space"
        private var running: TestKeyboard? = null

        fun command(c: Context, e: Bundle) {
            val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val edit = p.edit()
            if (e.getBoolean("reset", false)) edit.clear()
            if (e.containsKey("height")) edit.putInt("height", e.getInt("height").coerceIn(60, 700))
            for (name in listOf("animate", "floating", "bar", "keys", "tall")) if (e.containsKey(name)) edit.putBoolean(name, e.getBoolean(name))
            edit.commit()
            Log.i(TAG, "kbd ${p.all.toSortedMap()} open=${running?.isInputViewShown}")
            running?.apply()
        }
    }
}
