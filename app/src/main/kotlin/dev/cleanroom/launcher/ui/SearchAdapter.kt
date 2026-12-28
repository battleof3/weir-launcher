package dev.cleanroom.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.format.DateUtils
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.search.ContactHit
import dev.cleanroom.launcher.search.ContactPhotos
import dev.cleanroom.launcher.search.MessageHit
import dev.cleanroom.launcher.search.Section
import dev.cleanroom.launcher.search.SearchItem
import dev.cleanroom.launcher.search.SettingsEntry
import dev.cleanroom.launcher.search.SmsText
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager

/** Everything a tap on a search row can do; implemented by the search controller. */
interface SearchActions {
    fun onApp(e: AppEntry, v: View)
    fun onAppLong(e: AppEntry, v: View)
    fun onStore(q: String)
    fun onContact(h: ContactHit, v: View)
    fun onContactLong(h: ContactHit, v: View)
    fun onCall(h: ContactHit, v: View)
    fun onMessage(h: ContactHit, v: View)
    fun onShowMore()
    fun onPermission(s: Section)
    fun onPermissionLong(s: Section, v: View)
    fun onSetting(e: SettingsEntry)
    fun onSms(h: MessageHit)
    fun onWeb(q: String)
    /** Supplies the photo bitmap if cached, else starts loading and calls [done] on the main thread. */
    fun photo(uri: String?, done: () -> Unit): android.graphics.Bitmap?
    fun senderName(address: String): String
    fun workBadged(b: Drawable): Drawable
    fun query(): String
}

/** The search result list: app rows (spec 04) and the rows of the extra sources (spec 07). */
class SearchAdapter(
    private val icons: IconLoader,
    private val act: SearchActions,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var items: List<SearchItem> = emptyList()
        private set

    /** Task 015 D1: an app result's place among the results. */
    private fun place(i: Int): Int { var n = 0; for (k in 0 until minOf(i, items.size)) if (items[k] is SearchItem.Result) n++; return n }
    private var places: PlaceKeeper? = null
    override fun onAttachedToRecyclerView(rv: RecyclerView) { places = PlaceKeeper(rv) { place(it) }.also { rv.addOnLayoutChangeListener(it) } }
    override fun onDetachedFromRecyclerView(rv: RecyclerView) { places?.let { rv.removeOnLayoutChangeListener(it) }; places = null }

    /** Task 007 B: rows re-read the theme when they are bound again. */
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun applyTheme() { notifyDataSetChanged() }

    fun submit(new: List<SearchItem>) {
        val old = items
        items = new
        DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = old.size
            override fun getNewListSize() = new.size
            override fun areItemsTheSame(a: Int, b: Int) = idOf(old[a]) == idOf(new[b])
            override fun areContentsTheSame(a: Int, b: Int) = contentOf(old[a]) == contentOf(new[b])
        }).dispatchUpdatesTo(this)
    }

    private fun idOf(i: SearchItem): String = when (i) {
        is SearchItem.Result -> "app/" + i.entry.key.id
        is SearchItem.Message -> "msg"
        is SearchItem.StoreAction -> "store"
        is SearchItem.Header -> "h/" + i.section
        is SearchItem.Contact -> "c/" + i.hit.lookupKey + i.hit.isWork
        is SearchItem.ShowMore -> "more"
        is SearchItem.Permission -> "perm/" + i.section
        is SearchItem.Setting -> "s/" + i.entry.title + "/" + i.entry.key
        is SearchItem.Sms -> "sms/" + i.hit.id
        is SearchItem.WebRow -> "web"
    }

    private fun contentOf(i: SearchItem): String = when (i) {
        is SearchItem.Result -> i.entry.label + "|" + i.subtitle
        is SearchItem.Message -> i.text
        is SearchItem.StoreAction -> i.query
        is SearchItem.Contact -> i.hit.name + i.hit.hasNumber + i.hit.photoUri + i.enterTarget
        is SearchItem.ShowMore -> i.extra.toString()
        is SearchItem.Setting -> i.entry.screenTitle.orEmpty() + i.enterTarget
        is SearchItem.Sms -> i.hit.body + i.hit.date + i.enterTarget
        is SearchItem.WebRow -> i.query + i.target + i.enterTarget
        else -> ""
    }

    override fun getItemCount() = items.size
    override fun getItemViewType(i: Int) = when (items[i]) {
        is SearchItem.Result -> T_APP
        is SearchItem.Message -> T_SIMPLE
        is SearchItem.StoreAction -> T_SIMPLE
        is SearchItem.Header -> T_HEADER
        is SearchItem.Contact -> T_CONTACT
        is SearchItem.Sms -> T_SMS
        else -> T_SIMPLE // settings, web, address, permission, show more
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
        val lp = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val ctx = p.context
        return when (t) {
            T_APP, T_SIMPLE -> RowHolder(AppRowView(ctx, HomeRows.rowPx(ctx, HomeRows.SEARCH_PITCH), compact = true, twoLineH = HomeRows.rowPx(ctx, HomeRows.SEARCH_PITCH_TWO_LINES)).apply { layoutParams = lp })
            T_CONTACT -> object : RecyclerView.ViewHolder(ContactRow(ctx).apply { layoutParams = lp }) {}
            T_SMS -> object : RecyclerView.ViewHolder(SmsRow(ctx).apply { layoutParams = lp }) {}
            T_HEADER -> object : RecyclerView.ViewHolder(TextView(ctx).apply {
                layoutParams = lp
                textSize = 12f * UiScale.factor
                isAllCaps = true
                letterSpacing = 0.08f
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPaddingRelative(ctx.dpi(28f), ctx.dpi(14f), ctx.dpi(28f), ctx.dpi(2f))
            }) {}
            else -> object : RecyclerView.ViewHolder(TextView(ctx).apply {
                layoutParams = lp
                textSize = CompactRows.LABEL * UiScale.factor
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPaddingRelative(ctx.dpi(28f), ctx.dpi(14f), ctx.dpi(28f), ctx.dpi(14f))
                minHeight = ctx.dpi(48f)
            }) {}
        }
    }

    override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
        val ctx = h.itemView.context
        when (val it = items[i]) {
            is SearchItem.Result -> {
                val v = (h as RowHolder).row
                v.place = place(i)
                v.bind(it.entry, null, it.subtitle, icons)
                v.setOnClickListener { _ -> act.onApp(it.entry, v) }
                v.setOnLongClickListener { _ -> act.onAppLong(it.entry, v); true }
            }
            is SearchItem.Message -> {
                // Same row height and title column as every other row (visual fix): blank icon column, dim text, not clickable.
                val v = (h as RowHolder).row
                v.bindCustom(it.text, null, android.graphics.drawable.ColorDrawable(Color.TRANSPARENT), null)
                v.setOnClickListener(null); v.setOnLongClickListener(null); v.isClickable = false; v.isLongClickable = false
            }
            is SearchItem.StoreAction -> simple(h, ctx.getDrawable(R.drawable.ic_store)!!,
                ctx.getString(R.string.search_store, it.query), null, ctx.getString(R.string.search_store), it.query) { act.onStore(it.query) }
            is SearchItem.Header -> (h.itemView as TextView).apply {
                val th = ThemeManager.current
                setTextColor(th.colors.homeAccent); typeface = ThemeKit.typeface(ctx, th.type.bold)
            }.setText(when (it.section) {
                Section.CONTACTS -> R.string.search_section_contacts
                Section.SETTINGS -> R.string.search_section_settings
                Section.MESSAGES -> R.string.search_section_messages
                Section.WEB -> R.string.search_section_web
            })
            is SearchItem.Contact -> (h.itemView as ContactRow).also { r -> if (r.th !== ThemeManager.current) r.applyTheme(ThemeManager.current) }.bind(it.hit, act, it.enterTarget)
            is SearchItem.Sms -> (h.itemView as SmsRow).also { r -> if (r.th !== ThemeManager.current) r.applyTheme(ThemeManager.current) }.bind(it.hit, act, it.enterTarget)
            is SearchItem.Setting -> simple(h, ctx.getDrawable(R.drawable.ic_settings)!!, it.entry.title,
                (it.entry.screenTitle ?: ctx.getString(R.string.search_settings_subtitle)).let { s ->
                    if (it.enterTarget) s + " \u00b7 " + ctx.getString(R.string.search_enter_hint) else s }) { act.onSetting(it.entry) }
            is SearchItem.WebRow -> simple(h, ctx.getDrawable(R.drawable.ic_web)!!,
                ctx.getString(R.string.search_web_row, it.query),
                if (it.enterTarget) ctx.getString(R.string.search_hint_enter, it.target) else it.target,
                ctx.getString(R.string.search_web_row), it.query) { act.onWeb(it.query) }
            is SearchItem.ShowMore -> simple(h, ctx.getDrawable(R.drawable.ic_dot_chevron)!!,
                ctx.getString(R.string.search_show_more, it.extra), null) { act.onShowMore() }
            is SearchItem.Permission -> {
                val msg = if (it.section == Section.CONTACTS) R.string.search_perm_contacts else R.string.search_perm_messages
                simple(h, ctx.getDrawable(R.drawable.ic_lock_open)!!, ctx.getString(msg), ctx.getString(R.string.search_perm_sub)) { act.onPermission(it.section) }
                (h as RowHolder).row.setOnLongClickListener { v -> act.onPermissionLong(it.section, v); true }
            }
        }
    }

    private fun simple(h: RecyclerView.ViewHolder, icon: Drawable, title: String, sub: String?, fmt: String? = null, arg: String? = null, click: () -> Unit) {
        val v = (h as RowHolder).row
        v.bindCustom(title, null, icon.mutate(), sub, fmt, arg)
        v.setOnClickListener { click() }
        v.setOnLongClickListener(null)
        v.isLongClickable = false
    }

    private companion object {
        const val T_APP = 0; const val T_MSG = 1; const val T_STORE = 2; const val T_HEADER = 3
        const val T_CONTACT = 4; const val T_SMS = 5; const val T_SIMPLE = 6
    }
}

/** Colored circle with the first letter of the name; the color comes from the name (spec 07 §2.4). */

class LetterDrawable(private val letter: String, name: String) : Drawable() {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val hue = ((name.lowercase().hashCode() and 0x7fffffff) % 360).toFloat() // theme-ok: a bit mask for a hash, not a color
        color = Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.62f)) // theme-ok: generated per-name avatar color
    }
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER } // theme-ok: letter on the generated avatar color
    override fun draw(c: Canvas) {
        val b = bounds
        c.drawCircle(b.exactCenterX(), b.exactCenterY(), b.width() / 2f, bg)
        fg.textSize = b.height() * 0.46f
        c.drawText(letter, b.exactCenterX(), b.exactCenterY() - (fg.descent() + fg.ascent()) / 2f, fg)
    }
    override fun setAlpha(a: Int) { bg.alpha = a }
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}


/** Contact row: picture, name, and call/message buttons when the contact has a number (spec 07 §2.4). */
class ContactRow(context: Context) : LinearLayout(context) {
    private val photo = ImageView(context)
    private val name = TextView(context)
    private val hint = TextView(context)
    private val call = ImageView(context)
    private val msg = ImageView(context)
    private var bound: ContactHit? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        setPaddingRelative(dpi(28f), sdpi(4f), dpi(8f), sdpi(4f)) // photo: same 30 dp size and 43 dp center as every row icon
        val frame = android.widget.FrameLayout(context)
        frame.addView(photo, android.widget.FrameLayout.LayoutParams(sdpi(CompactRows.ICON), sdpi(CompactRows.ICON)))
        photo.scaleType = ImageView.ScaleType.FIT_CENTER
        addView(frame, LayoutParams(sdpi(CompactRows.ICON), sdpi(CompactRows.ICON)))
        name.apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START; textSize = CompactRows.LABEL * UiScale.factor; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        col.addView(name)
        hint.apply { textAlignment = View.TEXT_ALIGNMENT_VIEW_START; textSize = 12f * UiScale.factor; maxLines = 1; visibility = GONE; text = context.getString(R.string.search_enter_hint) }
        col.addView(hint)
        addView(col, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = HomeRows.listGap(context) })
        for ((b, res, desc) in listOf(Triple(call, R.drawable.ic_call, R.string.search_call), Triple(msg, R.drawable.ic_message, R.string.search_message))) {
            b.setImageResource(res)
            b.contentDescription = context.getString(desc)
            b.setPadding(dpi(12f), dpi(12f), dpi(12f), dpi(12f))
            addView(b, LayoutParams(dpi(48f), dpi(48f)))
        }
        applyTheme(ThemeManager.current)
    }

    var th: Theme = ThemeManager.current
        private set

    fun applyTheme(t: Theme) {
        th = t
        foreground = ThemeKit.ripple(t.colors.ripple)
        name.setTextColor(t.colors.homeText); name.typeface = ThemeKit.typeface(context, t.type.body)
        name.setShadowLayer(context.dp(4f), 0f, context.dp(1f), t.colors.homeShadow)
        hint.setTextColor(t.colors.homeAccent); hint.typeface = ThemeKit.typeface(context, t.type.body)
        for (b in listOf(call, msg)) { b.setColorFilter(t.colors.homeAccent); b.background = ThemeKit.ripple(t.colors.ripple) }
    }

    fun bind(h: ContactHit, act: SearchActions, enterTarget: Boolean = false) {
        bound = h
        hint.visibility = if (enterTarget) VISIBLE else GONE
        minimumHeight = HomeRows.rowPx(context, if (enterTarget) HomeRows.SEARCH_PITCH_TWO_LINES else HomeRows.SEARCH_PITCH)
        val label = h.name.ifBlank { context.getString(R.string.search_unnamed_contact) }
        name.text = label
        contentDescription = if (enterTarget) label + ", " + context.getString(R.string.search_enter_hint) else label
        call.contentDescription = context.getString(R.string.search_call_named, label)
        msg.contentDescription = context.getString(R.string.search_message_named, label)
        val letter = label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
        val size = dpi(30f)
        fun render(bmp: android.graphics.Bitmap?): Drawable {
            val out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            if (bmp != null) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.shader = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                val m = android.graphics.Matrix()
                val sc = size.toFloat() / minOf(bmp.width, bmp.height)
                m.setScale(sc, sc)
                m.postTranslate((size - bmp.width * sc) / 2f, (size - bmp.height * sc) / 2f)
                paint.shader.setLocalMatrix(m)
                c.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            } else {
                LetterDrawable(letter, h.name).apply { setBounds(0, 0, size, size) }.draw(c)
            }
            val d = android.graphics.drawable.BitmapDrawable(resources, out)
            return if (h.isWork) act.workBadged(d) else d
        }
        photo.setImageDrawable(render(null))
        val bmp = act.photo(h.photoUri) { if (bound === h) photo.setImageDrawable(render(act.photo(h.photoUri) {})) }
        if (bmp != null) photo.setImageDrawable(render(bmp))
        val phone = if (h.hasNumber) VISIBLE else GONE
        call.visibility = phone; msg.visibility = phone
        setOnClickListener { act.onContact(h, this) }
        setOnLongClickListener { act.onContactLong(h, this); true }
        call.setOnClickListener { act.onCall(h, this) }
        msg.setOnClickListener { act.onMessage(h, this) }
    }
}

/** Message row: sender, relative time and a one-line snippet (spec 07 §4.4). */
class SmsRow(context: Context) : LinearLayout(context) {
    private val icon = ImageView(context)
    private val who = TextView(context)
    private val time = TextView(context)
    private val snippet = TextView(context)
    private val hint = TextView(context)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        setPaddingRelative(dpi(28f) - (sdpi(CompactRows.ICON_LARGE) - sdpi(CompactRows.ICON)) / 2, sdpi(4f), dpi(16f), sdpi(4f)) // its center on the line of the others'
        icon.setImageResource(R.drawable.ic_message)
        icon.setPadding(dpi(8f), dpi(8f), dpi(8f), dpi(8f))
        addView(icon, LayoutParams(sdpi(CompactRows.ICON_LARGE), sdpi(CompactRows.ICON_LARGE)))
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        // Who at the start edge, when at the end edge, whatever the script of the name (the layout decides, not the text).
        who.apply { textAlignment = View.TEXT_ALIGNMENT_VIEW_START; textDirection = View.TEXT_DIRECTION_LOCALE; textSize = CompactRows.LABEL_SMALL * UiScale.factor; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        time.apply { textAlignment = View.TEXT_ALIGNMENT_VIEW_END; textDirection = View.TEXT_DIRECTION_LOCALE; textSize = CompactRows.LABEL_SMALL * UiScale.factor; maxLines = 1 }
        val top = LinearLayout(context).apply { orientation = HORIZONTAL }
        top.addView(who, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        top.addView(time, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(8f) })
        snippet.apply { textAlignment = View.TEXT_ALIGNMENT_VIEW_START; textSize = 13f * UiScale.factor; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        hint.apply { textAlignment = View.TEXT_ALIGNMENT_VIEW_START; textSize = 12f * UiScale.factor; maxLines = 1; visibility = GONE; text = context.getString(R.string.search_enter_hint) }
        col.addView(top); col.addView(snippet); col.addView(hint)
        addView(col, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = HomeRows.listGap(context) - (sdpi(CompactRows.ICON_LARGE) - sdpi(CompactRows.ICON)) / 2 })
        applyTheme(ThemeManager.current)
    }

    var th: Theme = ThemeManager.current
        private set

    fun applyTheme(t: Theme) {
        th = t
        foreground = ThemeKit.ripple(t.colors.ripple)
        val body = ThemeKit.typeface(context, t.type.body)
        who.setTextColor(t.colors.homeText); who.typeface = body
        time.setTextColor(t.colors.homeTextSecondary); time.typeface = body
        snippet.setTextColor(t.colors.homeTextSecondary); snippet.typeface = body
        hint.setTextColor(t.colors.homeAccent); hint.typeface = body
        ThemeKit.tintIcon(icon, t.colors.homeText)
    }

    fun bind(h: MessageHit, act: SearchActions, enterTarget: Boolean = false) {
        hint.visibility = if (enterTarget) VISIBLE else GONE
        minimumHeight = HomeRows.rowPx(context, HomeRows.SEARCH_PITCH_TWO_LINES + if (enterTarget) HomeRows.LINE else 0f)
        val who = act.senderName(h.address)
        val whenText = DateUtils.getRelativeTimeSpanString(h.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE)
        this.who.text = who; time.text = whenText
        val s = SmsText.snippet(h.body, act.query(), if (h.sent) context.getString(R.string.search_sent_marker) else null)
        val sp = SpannableString(s.text)
        if (s.matchStart >= 0) sp.setSpan(StyleSpan(Typeface.BOLD), s.matchStart, s.matchEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        snippet.text = sp
        contentDescription = "$who, $whenText, ${s.text}" + if (enterTarget) ", " + context.getString(R.string.search_enter_hint) else ""
        setOnClickListener { act.onSms(h) }
    }

}
