package dev.cleanroom.launcher.icons

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.settings.ExpandBox
import dev.cleanroom.launcher.settings.SettingItem
import dev.cleanroom.launcher.settings.SettingsScroll
import dev.cleanroom.launcher.settings.SettingsViews
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.syncLayoutDirection
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Task 010 B1, B4 and D: the Icons screen, opened from Appearance › Icons. Lists System icons and every installed pack (the
 * current one marked), says while a pack is being prepared, shows the hard-to-see note with its ways out, and holds Get
 * Arcticons: the four variants with their size, installed state and the download, install and update flow (or, in the build
 * without the installer, links to their F-Droid pages).
 */
class IconsActivity : ComponentActivity() {
    private val app get() = application as LauncherApp
    private val packs get() = app.iconPacks
    private val installer: PackInstaller? get() = app.packInstaller
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var scroll: SettingsScroll
    private lateinit var views: SettingsViews
    private lateinit var bar: LinearLayout
    private lateinit var barText: TextView
    private lateinit var barAction: Button
    private var t: Theme = ThemeManager.current

    /** The variant whose download waits for the install permission (D4: continue when the user comes back). */
    private var awaitingPermission: Variant? = null
    private var permissionOff: Variant? = null
    /** Views updated in place while a download runs (no rebuild per progress step). */
    private var progressBar: ProgressBar? = null
    /** The card that shows the running download or the missing permission. */
    private var stateCard: View? = null
    private var shownOff: Variant? = null
    private var progressText: TextView? = null
    private var progressTextAt = 0L
    private var renderedJob: String? = null
    /** A download to begin once the listing is there: confirmed already ([pendingConfirmed]) or still to be asked for. */
    private var pending: Variant? = null
    private var pendingConfirmed = false

    /** Task 012 C: the section open in the page (one at a time): "ask:", "allow:" or "more:" with a package, or [RESET]. */
    private var openKey: String? = null
    private var openBox: ExpandBox? = null
    private var openRow: View? = null
    /** Opened just now: it grows and takes the focus in the next [render]. */
    private var opening = false
    /** The scroll position to return to once the page is as long as it was. */
    private var restoreY = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = SettingsScroll(this).apply { addView(content); defaultFocusHighlightEnabled = false }
        root = FrameLayout(this).apply { addView(scroll, FrameLayout.LayoutParams(-1, -1)) }
        setContentView(root)
        syncLayoutDirection(resources.configuration)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        // Allowing installs may end the launcher's process: what the user was doing survives it (D4).
        savedInstanceState?.let { st ->
            fun variant(k: String) = Families.variant(st.getString(k))
            awaitingPermission = variant(S_AWAITING); permissionOff = variant(S_OFF); offered = st.getString(S_KNOWN)?.split(',')?.toSet()
            openKey = st.getString(S_OPEN); restoreY = st.getInt(S_SCROLL, -1)
        }
        if (savedInstanceState == null) target(intent)
        onBackPressedDispatcher.addCallback(this, closeOnBack)
        applyTheme(ThemeManager.current)
        packs.refreshPacks()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { app.themes.theme.collect { if (it !== t) applyTheme(it) } }
                launch { packs.packs.collect { render() } }
                launch { packs.preparing.drop(1).collect { render() } }
                launch { packs.style.drop(1).collect { render() } }
                launch { packs.pickCount.drop(1).collect { render() } }
                launch { packs.failed.drop(1).collect { render() } }
                launch { packs.unavailable.drop(1).collect { render() } }
                launch { packs.packagesTick.drop(1).collect { render() } }
                launch { packs.notices.collect { if (it.isNotEmpty()) showNotices() } }
                launch { packs.packagesTick.collect { offerNewPack(packs.packs.value) } }
                installer?.let { ins ->
                    launch { ins.listing.collect { render(); if (it !is ListingState.Loading) continuePending() } }
                    launch { ins.job.collect { onJob(it) } }
                    launch { ins.event.collect { if (it != null) ins.takeEvent()?.let { e -> onEvent(e) } } }
                }
            }
        }
    }

    /**
     * D2/D5: opening the Icons screen, or coming back to it, reads the release listing (builds with the installer only), and an
     * interrupted download continues from where it stopped (D4). Coming back from the permission screen reads nothing new.
     */
    /** Task 014 D3: the cross-fade after a wallpaper change. */
    private val lookFade by lazy { dev.cleanroom.launcher.theme.LookFade(window, root, seeThrough = false) }
    override fun onStop() { super.onStop(); lookFade.unregister() }
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean { app.themes.onTouch(ev); return super.dispatchTouchEvent(ev) }

    override fun onStart() {
        super.onStart()
        lookFade.register()
        if (awaitingPermission == null || installer?.listing?.value !is ListingState.Ready) installer?.readListing()
        installer?.resume()
    }

    override fun onResume() {
        super.onResume()
        awaitingPermission?.let { v ->
            awaitingPermission = null
            if (installer?.canInstall() == true) { permissionOff = null; begin(v) } else permissionOff = v
        } ?: permissionOff?.let { v -> if (installer?.canInstall() == true) permissionOff = null } // allowed from elsewhere meanwhile
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(S_AWAITING, awaitingPermission?.pkg); outState.putString(S_OFF, permissionOff?.pkg)
        outState.putString(S_KNOWN, offered?.joinToString(","))
        outState.putString(S_OPEN, openKey); outState.putInt(S_SCROLL, if (restoreY >= 0) restoreY else scroll.scrollY)
    }

    /** A settings-search result: opens at its setting. */
    private fun target(i: Intent?) { when (i?.getStringExtra(EXTRA_AT)) { AT_LIST -> showList = true; AT_PICKS -> showPicks = true } }
    private var showList = false

    // ------------------------------------------------------------------ sections in the page (task 012 C)

    private val closeOnBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { closeSection() }
    }

    private fun openSection(key: String) {
        if (openKey == key && !opening && openBox?.closing != true) return
        openKey = key; opening = true
        render()
    }

    /** Collapses the open section; its card is as before then. */
    private fun closeSection(then: () -> Unit = {}) {
        val b = openBox
        if (openKey == null) { then(); return }
        openKey = null; opening = false; closeOnBack.isEnabled = false
        val row = openRow
        scroll.follow = null
        if (b == null) { render(); then() } else b.close(true) { if (row?.isFocusable == true && !row.isInTouchMode) row.requestFocus(); render(); then() }
    }

    private fun toggleSection(key: String) { if (openKey == key) closeSection() else openSection(key) }

    /** Puts [body] below [row] in [parent] while the section [key] is open. */
    private fun section(parent: LinearLayout, key: String, row: View, body: () -> View) {
        if (openKey != key) return
        val box = ExpandBox(this)
        box.setBody(body())
        parent.addView(box, LinearLayout.LayoutParams(-1, -2))
        openBox = box; openRow = row; closeOnBack.isEnabled = true
        if (!opening) { box.jumpTo(1f); return }
        opening = false
        scroll.follow = { scroll.keepVisible(row, box) }
        box.open(true) { scroll.post { if (openBox === box) scroll.follow = null } }
        box.post {
            if (!box.isInTouchMode) box.requestFocus(View.FOCUS_DOWN)
            val reader = getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
            var first: View = box.body ?: return@post
            while (first is ViewGroup && first.childCount > 0) first = first.getChildAt(0)
            if (reader) first.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    /** B1/D7: a pack installed while this screen is open (from F-Droid, say) is offered once. */
    private var offered: Set<String>? = null
    private fun offerNewPack(list: List<PackInfo>) {
        if (!packs.listed) return
        val now = list.map { it.pkg }.toSet()
        val new = offered?.let { known -> list.firstOrNull { it.pkg !in known } }
        offered = now
        // The launcher's own install switches by itself (D4).
        if (new == null || new.pkg == packs.chosen || installer?.job?.value != null || installer?.ownInstall(new.pkg) == true) return
        showBar(getString(R.string.icons_offer_use, new.label), getString(R.string.icons_use)) { packs.choose(new.pkg) }
    }

    private fun applyTheme(theme: Theme) {
        t = theme
        views = SettingsViews(this, theme)
        ThemeKit.applyWindow(this, theme)
        if (this::bar.isInitialized) root.removeView(bar)
        buildBar()
        render()
    }

    // ------------------------------------------------------------------ rendering

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private fun text(sp: Float, color: Int, s: CharSequence? = null) = TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color)
        typeface = ThemeKit.typeface(this@IconsActivity, t.type.body)
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        if (s != null) text = s
    }

    private fun button(label: CharSequence, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false
        ThemeKit.styleButton(this, t)
        setOnClickListener { onClick() }
    }

    private fun render() {
        if (!packs.ready) return
        val y = if (restoreY >= 0) restoreY else scroll.scrollY
        openBox = null; openRow = null
        content.removeAllViews()
        progressBar = null; progressText = null; stateCard = null
        content.addView(views.titleBar(getString(R.string.icons_title)) { finish() })
        renderChoices()
        renderList()
        renderPicks()
        renderGet()
        if (openKey != null && openBox == null) { openKey = null; opening = false } // what it belonged to is gone
        closeOnBack.isEnabled = openKey != null
        val sig = jobSignature(installer?.job?.value)
        // A download can be started from the note at the top while its card is below the screen's edge: a new state is brought into view.
        val show = (if (sig != renderedJob || permissionOff != shownOff) stateCard else null)
        renderedJob = sig; shownOff = permissionOff
        scroll.post {
            scroll.scrollTo(0, y)
            if (scroll.scrollY >= restoreY || installer?.listing?.value is ListingState.Ready) restoreY = -1 // the page is complete again
            show?.let { c -> scroll.post { c.requestRectangleOnScreen(android.graphics.Rect(0, 0, c.width, c.height)) } }
        }
    }

    /** Task 012 E: the switch for the Arcticons packs' own entries. */
    private fun renderList() {
        fun item() = SettingItem.Toggle("show_arcticons", getString(R.string.setting_show_arcticons), getString(R.string.setting_show_arcticons_note),
            packs.settings.current.showArcticons) { on -> packs.setShowArcticons(on); true }
        val row = views.itemRow(item(), { item() }, { false }, {})
        content.addView(row)
        if (showList) { showList = false; row.post { row.requestRectangleOnScreen(android.graphics.Rect(0, 0, row.width, row.height)); views.highlight(row) } }
    }

    /** Task 013 A4: how many apps have a chosen icon, and the way back for all of them. */
    private fun renderPicks() {
        val n = packs.pickCount.value
        if (n == 0) {
            val none = SettingItem.Info("picks", getString(R.string.picks_title), getString(R.string.picks_none))
            content.addView(views.itemRow(none, { none }, { false }, {})); showPicks = false
            return
        }
        val item = SettingItem.Panel("picks", getString(R.string.picks_reset), resources.getQuantityString(R.plurals.picks_count, n, n), null) { View(this) }
        val row = views.itemRow(item, { item }, { openKey == RESET }) { toggleSection(RESET) }
        content.addView(row)
        section(content, RESET, row) {
            views.question(getString(R.string.picks_reset_title), resources.getQuantityString(R.plurals.picks_reset_text, n, n),
                views.panelButton(getString(R.string.picks_reset_ok)) { closeSection { packs.resetPicks() } },
                views.panelButton(getString(android.R.string.cancel)) { closeSection() })
        }
        if (showPicks) { showPicks = false; row.post { row.requestRectangleOnScreen(android.graphics.Rect(0, 0, row.width, row.height)); views.highlight(row) } }
    }
    private var showPicks = false

    /** The options sheet's two actions for an app whose own entry may be hidden (task 012 E). */
    private fun appButtons(pkg: String): Array<View> = arrayOf(
        views.panelButton(getString(R.string.icons_app_info)) { appInfo(pkg) },
        views.panelButton(getString(R.string.sheet_uninstall)) {
            try { startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))) } catch (e: Exception) { showBar(getString(R.string.action_failed)) }
        })

    private fun appInfo(pkg: String) {
        try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) } catch (e: ActivityNotFoundException) { }
    }

    private fun renderChoices() {
        content.addView(views.sectionHeader(getString(R.string.icons_sec_choose)))
        val chosen = packs.chosen
        packs.preparing.value?.let { p ->
            content.addView(statusRow(getString(R.string.icons_preparing, IconPacks.label(this, p)), getString(R.string.icons_preparing_note), progress = true))
        }
        packs.failed.value?.let { p -> content.addView(note(getString(R.string.icons_failed_read, IconPacks.label(this, p)))) }
        if (packs.unavailable.value && chosen.isNotEmpty()) content.addView(note(getString(R.string.icons_unavailable_note, packs.label(chosen))))
        val installed = packs.packs.value
        val current = if (packs.unavailable.value) "" else chosen
        content.addView(choiceRow(getString(R.string.setting_icons_system), null, current.isEmpty()) { if (chosen.isNotEmpty()) packs.choose(null) }) // also lets go of a pack that is gone
        for (p in installed) {
            val v = Families.variant(p.pkg)
            val upd = v?.let { installer?.updateFor(it) }
            val sub = if (upd != null) getString(R.string.icons_update_available, listingVersion()) else null
            val pick = choiceRow(p.label, sub, current == p.pkg) { if (packs.preparing.value == null && current != p.pkg) packs.choose(p.pkg) }
            if (v == null) { content.addView(pick); continue }
            val key = MORE + p.pkg
            val more = android.widget.ImageButton(this).apply {
                setImageResource(R.drawable.ic_expand_more); imageTintList = android.content.res.ColorStateList.valueOf(t.colors.textSecondary)
                background = ThemeKit.ripple(t.colors.ripple, dp(24f).toFloat())
                rotation = if (openKey == key) 180f else 0f
                contentDescription = getString(R.string.icons_more, p.label)
                setOnClickListener { toggleSection(key) }
            }
            views.expandable(more, { openKey == key }) { toggleSection(key) }
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(pick, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(more, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { marginEnd = dp(8f) })
            content.addView(line)
            section(content, key, line) { views.panelBox().apply { addView(views.panelButtons(*appButtons(p.pkg))) } }
        }
        if (installed.isEmpty()) content.addView(note(getString(R.string.icons_none_installed)))
        if (packs.hardToSee()) packs.clearNotice(IconNotice.Kind.HARD_TO_SEE) // seen here: no message later
        if (packs.hardToSee()) content.addView(hardNote(chosen, installed.map { it.pkg }.toSet()))
    }

    private fun listingVersion(): String = (installer?.listing?.value as? ListingState.Ready)?.listing?.version ?: ""

    /** B4: the note with its ways out, each one tap. */
    private fun hardNote(pkg: String, installed: Set<String>): View {
        val box = card()
        box.addView(text(t.type.rowSp, t.colors.textPrimary, getString(R.string.icons_hard_title)).apply { ViewCompat.setAccessibilityHeading(this, true) })
        val label = IconPacks.label(this, pkg)
        val tone = packs.profile?.tone
        box.addView(text(t.type.secondarySp, t.colors.textSecondary,
            getString(if (tone == Tone.LIGHT) R.string.icons_hard_light else R.string.icons_hard_dark, label)), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) })
        val dark = ThemeManager.current.dark
        for (v in Families.switchTargets(pkg, dark, installed)) {
            box.addView(button(getString(R.string.icons_hard_switch, getString(v.nameRes))) { packs.choose(v.pkg) }, wrap())
        }
        val fam = Families.familyOf(pkg)
        val ins = installer
        if (fam != null && ins != null) {
            val best = Families.marked(fam, dark)
            if (best != null && best.pkg !in installed && ins.variants().any { it.pkg == best.pkg }) {
                box.addView(button(getString(R.string.icons_hard_get, getString(best.nameRes))) { startFlow(best) }, wrap())
            }
        }
        box.addView(button(getString(R.string.icons_hard_match)) { packs.setMatchTheme(true) }, wrap())
        return box
    }

    private fun renderGet() {
        val ins = installer
        val sec = views.sectionHeader(getString(R.string.icons_sec_get))
        content.addView(sec)
        content.addView(text(t.type.secondarySp, t.colors.textSecondary, getString(if (ins != null) R.string.icons_get_intro else R.string.icons_get_intro_fdroid)).apply {
            setPaddingRelative(dp(24f), dp(4f), dp(24f), dp(8f))
        })
        val variants = ins?.variants() ?: Families.ARCTICONS
        if (ins != null && variants.firstOrNull()?.pkg?.startsWith("dev.cleanroom.") == true) {
            content.addView(text(t.type.captionSp, t.colors.textSecondary, getString(R.string.icons_get_test)).apply { setPaddingRelative(dp(24f), 0, dp(24f), dp(8f)) })
        }
        var listing: Listing? = null
        if (ins != null) when (val l = ins.listing.value) {
            is ListingState.Loading, is ListingState.Idle -> content.addView(statusRow(getString(R.string.icons_listing_loading), null, progress = true))
            is ListingState.Failed -> {
                val box = card()
                box.addView(text(t.type.rowSp, t.colors.textPrimary, getString(R.string.icons_listing_failed)))
                box.addView(button(getString(R.string.icons_try_again)) { ins.readListing() }, wrap())
                content.addView(box)
            }
            is ListingState.Ready -> listing = l.listing
        }
        permissionOff?.let { v ->
            val box = card()
            box.addView(text(t.type.secondarySp, t.colors.textPrimary, getString(R.string.icons_permission_off)))
            box.addView(button(getString(R.string.icons_permission_allow)) { openInstallPermission(v) }, wrap())
            content.addView(box)
            stateCard = box
        }
        val dark = ThemeManager.current.dark
        val offered = Families.offered(variants)
        val marked = Families.marked(variants, dark)
        val installed = packs.packs.value.map { it.pkg }.toSet()
        for (v in offered) content.addView(variantCard(v, v == marked, v.pkg in installed || isInstalled(v.pkg), listing))
    }

    private fun isInstalled(pkg: String) = PackIndex.version(this, pkg) != null

    private fun variantCard(v: Variant, suits: Boolean, installed: Boolean, listing: Listing?): View {
        val ins = installer
        val box = card()
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(t.type.rowSp, t.colors.textPrimary, getString(v.nameRes)).apply { ViewCompat.setAccessibilityHeading(this, true) },
            LinearLayout.LayoutParams(0, -2, 1f))
        if (suits) head.addView(text(t.type.captionSp, t.colors.onAccent, getString(R.string.icons_suits)).apply {
            background = ThemeKit.rounded(t.colors.accent, ThemeKit.dp(this@IconsActivity, t.shapes.cardDp))
            setPaddingRelative(dp(8f), dp(2f), dp(8f), dp(2f))
        })
        box.addView(head)
        box.addView(text(t.type.secondarySp, t.colors.textSecondary, getString(v.descRes)))
        val asset = listing?.assets?.get(v.key)
        val parts = ArrayList<String>()
        if (asset != null) parts += Formatter.formatShortFileSize(this, asset.size)
        if (asset != null && !installed) parts += getString(R.string.icons_version, listing.version) // which one a download would bring (QA r21 p4)
        val off = installed && !IconPacks.isEnabled(this, v.pkg)
        val storeSigned = installed && ins?.storeSigned(v.pkg) == true
        val update = if (installed && ins != null && !storeSigned) ins.updateFor(v) else null
        parts += when {
            !installed -> getString(R.string.icons_not_installed)
            off -> getString(R.string.icons_turned_off)
            storeSigned -> getString(R.string.icons_installed) + " · " + getString(R.string.icons_store_updates)
            update != null -> listOfNotNull(versionName(v.pkg)?.let { getString(R.string.icons_installed_version, it) }, // from which version to which (QA r22 p3)
                getString(R.string.icons_update_available, listing?.version ?: "")).joinToString(" · ")
            else -> versionName(v.pkg)?.let { getString(R.string.icons_installed_version, it) } ?: getString(R.string.icons_installed)
        }
        box.addView(text(t.type.captionSp, if (update != null) t.colors.accent else t.colors.textSecondary, parts.joinToString(" · ")),
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6f) })
        lastFailures[v.key]?.let { f -> box.addView(text(t.type.secondarySp, t.colors.textPrimary, getString(f))) }
        if (ins != null && listing != null && asset == null && !installed) // D3 item 2: never offered without a digest to check
            box.addView(text(t.type.secondarySp, t.colors.textPrimary, getString(R.string.icons_not_offered)))
        val job = ins?.job?.value
        if (job != null && job.key == v.key && ins.variants().any { it.key == job.key }) { jobViews(box, job, v); stateCard = box; return box }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (off) {
            // Its state above says that it is turned off; App info below is the way to turn it on.
        } else if (installed) {
            if (packs.chosen == v.pkg && !packs.unavailable.value) buttons.addView(text(t.type.secondarySp, t.colors.accent, getString(R.string.icons_in_use)).apply {
                setPaddingRelative(0, dp(12f), dp(16f), dp(12f))
            })
            else buttons.addView(button(getString(R.string.icons_use)) { packs.choose(v.pkg) })
            if (update != null) buttons.addView(button(getString(R.string.icons_update)) { startFlow(v) }, wrap().apply { marginStart = dp(8f) })
        } else if (ins != null) {
            buttons.addView(button(getString(R.string.icons_download)) { startFlow(v) }.apply { isEnabled = asset != null && job == null })
        } else {
            buttons.addView(button(getString(R.string.icons_open_fdroid)) { openFdroid(v.pkg) })
        }
        if (buttons.childCount > 0) box.addView(buttons)
        if (installed) box.addView(views.panelButtons(*appButtons(v.pkg)))
        section(box, ASK + v.pkg, box) { askDownload(v) }
        section(box, ALLOW + v.pkg, box) { askPermission(v) }
        return box
    }

    private fun versionName(pkg: String): String? = try { packageManager.getPackageInfo(pkg, 0).versionName } catch (e: Exception) { null }

    private fun jobViews(box: LinearLayout, job: InstallJob, v: Variant) {
        val name = getString(v.nameRes)
        val (label, done, total) = when (job) {
            is InstallJob.Downloading -> Triple(getString(R.string.icons_downloading, name, size(job.done), size(job.total)), job.done, job.total)
            is InstallJob.Paused -> Triple(getString(R.string.icons_download_paused, size(job.done), size(job.total)), job.done, job.total)
            is InstallJob.Verifying -> Triple(getString(R.string.icons_verifying, name), -1L, -1L)
            is InstallJob.Installing -> Triple(getString(if (job.waiting) R.string.icons_waiting else R.string.icons_installing, name), -1L, -1L)
        }
        val tv = text(t.type.secondarySp, t.colors.textPrimary, label).apply {
            // Each new state is announced; the running byte count is not (it would never stop talking).
            accessibilityLiveRegion = if (job is InstallJob.Downloading) View.ACCESSIBILITY_LIVE_REGION_NONE else View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        box.addView(tv)
        val pb = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = total <= 0
            max = 1000
            if (total > 0) progress = (done * 1000 / total).toInt()
            progressTintList = android.content.res.ColorStateList.valueOf(t.colors.accent)
            indeterminateTintList = android.content.res.ColorStateList.valueOf(t.colors.accent)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        box.addView(pb, LinearLayout.LayoutParams(-1, dp(16f)))
        progressBar = pb; progressText = tv
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (job is InstallJob.Paused) buttons.addView(button(getString(R.string.icons_continue)) { installer?.resume() }, wrap().apply { marginEnd = dp(8f) })
        if (job is InstallJob.Installing && job.waiting) buttons.addView(button(getString(R.string.icons_continue)) { installer?.confirmInstall() }, wrap().apply { marginEnd = dp(8f) })
        if (job !is InstallJob.Verifying && (job as? InstallJob.Installing)?.waiting != false) buttons.addView(button(getString(R.string.icons_cancel)) { installer?.cancel() })
        box.addView(buttons)
    }

    private fun size(b: Long) = Formatter.formatShortFileSize(this, b)

    private fun jobSignature(j: InstallJob?) = j?.let { it.javaClass.simpleName + ":" + it.key + ((it as? InstallJob.Installing)?.waiting ?: "") }

    private fun onJob(j: InstallJob?) {
        val sig = jobSignature(j)
        if (sig == renderedJob && j is InstallJob.Downloading) {
            val v = installer?.variants()?.firstOrNull { it.key == j.key } ?: return
            val now = android.os.SystemClock.uptimeMillis()
            if (now - progressTextAt >= 1000) {
                progressTextAt = now
                progressText?.text = getString(R.string.icons_downloading, getString(v.nameRes), size(j.done), size(j.total))
            }
            progressBar?.let { if (j.total > 0) { it.isIndeterminate = false; it.progress = (j.done * 1000 / j.total).toInt() } }
            return
        }
        render()
    }

    private fun onEvent(e: InstallEvent) {
        when (e) {
            is InstallEvent.SafetyFailed -> lastFailures[e.key] = R.string.icons_last_safety
            is InstallEvent.Failed -> lastFailures[e.key] = R.string.icons_last_failed
            else -> Unit
        }
        when (e) {
            is InstallEvent.SafetyFailed -> showBar(getString(R.string.icons_safety_failed), getString(R.string.icons_try_again)) { retry(e.key) }
            is InstallEvent.Failed -> showBar(getString(R.string.icons_install_failed), getString(R.string.icons_try_again)) { retry(e.key) }
            InstallEvent.Declined -> showBar(getString(R.string.icons_install_declined))
            InstallEvent.Canceled -> showBar(getString(R.string.icons_canceled))
            is InstallEvent.Installed -> {
                val label = IconPacks.label(this, e.pkg)
                if (e.first) showBar(getString(R.string.icons_switched, label), getString(R.string.icons_undo)) { packs.choose(e.previous.ifEmpty { null }) }
                else showBar(getString(R.string.icons_updated, label))
            }
        }
        render()
    }

    // ------------------------------------------------------------------ download flow (D4)

    /** Try again after a failure: a fresh listing first (the release may have changed), then the same steps as before. */
    private fun retry(key: String) {
        val ins = installer ?: return
        pending = ins.variants().firstOrNull { it.key == key }; pendingConfirmed = false
        ins.readListing()
    }

    /** Starts [v], confirmed by the user; waits for the listing when it is not there yet (a new process). */
    private fun begin(v: Variant) {
        val ins = installer ?: return
        when (ins.listing.value) {
            is ListingState.Ready -> { lastFailures.remove(v.key); ins.start(v) }
            is ListingState.Failed -> Unit // the screen says so, with "Try again"
            else -> { pending = v; pendingConfirmed = true }
        }
    }

    private fun continuePending() {
        val v = pending ?: return
        val ins = installer ?: return
        when (ins.listing.value) {
            is ListingState.Ready -> { pending = null; if (pendingConfirmed) { lastFailures.remove(v.key); ins.start(v) } else startFlow(v) }
            is ListingState.Failed -> pending = null
            else -> Unit
        }
    }

    /** Confirm (size, metered, storage), then the install permission if needed, then the download. */
    private fun startFlow(v: Variant) {
        val ins = installer ?: return
        if (ins.job.value != null && ins.job.value !is InstallJob.Paused) { showBar(getString(R.string.icons_busy)); return }
        val asset = (ins.listing.value as? ListingState.Ready)?.listing?.assets?.get(v.key)
        if (asset == null) {
            if (ins.listing.value is ListingState.Ready) showBar(getString(R.string.icons_not_offered)) // no safe file for it in this release
            else { pending = v; pendingConfirmed = false; ins.readListing() }
            return
        }
        if (!ins.hasSpace(asset)) { showBar(getString(R.string.icons_no_space, size(ins.spaceNeeded(asset)))); return }
        openSection(ASK + v.pkg)
    }

    /** The question before a download, in the variant's card (task 012 C: no dialogs). */
    private fun askDownload(v: Variant): View {
        val ins = installer
        val asset = (ins?.listing?.value as? ListingState.Ready)?.listing?.assets?.get(v.key)
        if (ins == null || asset == null) return LinearLayout(this) // restored before the listing is read; drawn again with it
        val update = isInstalled(v.pkg)
        val msg = getString(if (update) R.string.icons_confirm_update_text else R.string.icons_confirm_text, size(asset.size)) + if (ins.isMetered()) "\n\n" + getString(R.string.icons_confirm_metered) else ""
        return views.question(getString(if (update) R.string.icons_confirm_update_title else R.string.icons_confirm_title, getString(v.nameRes)), msg,
            views.panelButton(getString(R.string.icons_confirm_ok)) {
                if (ins.canInstall()) closeSection { permissionOff = null; begin(v) } else openSection(ALLOW + v.pkg)
            },
            views.panelButton(getString(android.R.string.cancel)) { closeSection() }).apply { setPaddingRelative(0, dp(4f), 0, 0) }
    }

    /** Why the system will ask, before its screen opens; in the variant's card too. */
    private fun askPermission(v: Variant): View = views.question(getString(R.string.icons_permission_title), getString(R.string.icons_permission_text),
        views.panelButton(getString(R.string.icons_permission_open)) { closeSection { openInstallPermission(v) } },
        views.panelButton(getString(android.R.string.cancel)) { closeSection { permissionOff = v; render() } }).apply { setPaddingRelative(0, dp(4f), 0, 0) }

    private fun openInstallPermission(v: Variant) {
        awaitingPermission = v
        try {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
        } catch (e: ActivityNotFoundException) { awaitingPermission = null; permissionOff = v; render() }
    }

    /** D7: the variant's F-Droid page, in the F-Droid app when one handles it, else in the browser. */
    private fun openFdroid(pkg: String) {
        val uri = Uri.parse("https://f-droid.org/packages/$pkg/")
        val i = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        // An app whose filter names the f-droid.org host is an F-Droid client; browsers handle every host without naming it.
        val fdroid = packageManager.queryIntentActivities(i, android.content.pm.PackageManager.GET_RESOLVED_FILTER).firstOrNull { ri ->
            val f = ri.filter ?: return@firstOrNull false
            (0 until f.countDataAuthorities()).any { f.getDataAuthority(it).host == "f-droid.org" }
        }?.activityInfo
        try { startActivity(if (fdroid != null) Intent(i).setClassName(fdroid.packageName, fdroid.name) else i) }
        catch (e: ActivityNotFoundException) { showBar(getString(R.string.icons_fdroid_none)) }
    }

    // ------------------------------------------------------------------ small views

    private fun wrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = HomeKit.surface(this@IconsActivity, t, t.colors.surface, ThemeKit.dp(this@IconsActivity, t.shapes.cardDp), false) // with the theme's edge (none in Default)
        setPaddingRelative(dp(16f), dp(12f), dp(16f), dp(8f))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16f), dp(6f), dp(16f), dp(6f)) }
    }

    private fun note(s: CharSequence) = text(t.type.secondarySp, t.colors.textSecondary, s).apply { setPaddingRelative(dp(24f), dp(8f), dp(24f), dp(8f)) }

    private fun statusRow(title: CharSequence, sub: CharSequence?, progress: Boolean): View {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(24f), dp(12f), dp(24f), dp(12f)); minimumHeight = dp(56f)
            isFocusable = true
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        if (progress) r.addView(ProgressBar(this).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(t.colors.accent)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(16f) })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(t.type.rowSp, t.colors.textPrimary, title))
        if (sub != null) texts.addView(text(t.type.captionSp, t.colors.textSecondary, sub))
        r.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        return r
    }

    /** One value of the Icons setting: a radio row, the current one checked (A2: every value shown, the current one marked). */
    private fun choiceRow(title: CharSequence, sub: CharSequence?, checked: Boolean, onClick: () -> Unit): View {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(16f), dp(8f), dp(24f), dp(8f)); minimumHeight = dp(56f)
            background = ThemeKit.ripple(t.colors.ripple); isClickable = true
            setOnClickListener { onClick() }
        }
        val rb = RadioButton(this).apply {
            isChecked = checked; isClickable = false; isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            ThemeKit.tintCompound(this, t)
            if (t.colors.switchThumbOn == null) buttonTintList = android.content.res.ColorStateList( // the platform's mark, readable on this screen
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(t.colors.accent, t.colors.textSecondary))
        }
        r.addView(rb, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(t.type.rowSp, t.colors.textPrimary, title))
        if (sub != null) texts.addView(text(t.type.captionSp, t.colors.accent, sub))
        r.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8f) })
        ViewCompat.setAccessibilityDelegate(r, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.RadioButton"
                info.isCheckable = true; info.isChecked = checked
                if (checked) info.stateDescription = getString(R.string.icons_selected)
            }
        })
        return r
    }

    private fun buildBar() {
        bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = ThemeKit.rounded(t.colors.surface, ThemeKit.dp(this@IconsActivity, t.shapes.cardDp))
                .apply { setStroke(dp(1f), t.colors.accent) } // set off from the cards it may lie over
            elevation = ThemeKit.dp(this@IconsActivity, t.effects.elevationDp)
            setPaddingRelative(dp(16f), dp(6f), dp(8f), dp(6f))
            minimumHeight = dp(48f)
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        barText = text(t.type.secondarySp, t.colors.textPrimary)
        bar.addView(barText, LinearLayout.LayoutParams(0, -2, 1f).apply { topMargin = dp(6f); bottomMargin = dp(6f) })
        barAction = Button(this, null, android.R.attr.borderlessButtonStyle).apply { isAllCaps = false; setTextColor(t.colors.accent) }
        bar.addView(barAction, wrap())
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(16f), 0, dp(16f), dp(16f)) })
    }

    private var hideBar: Runnable? = null
    private fun showBar(msg: CharSequence, action: CharSequence? = null, onAction: (() -> Unit)? = null) {
        barText.text = msg
        if (action != null && onAction != null) {
            barAction.visibility = View.VISIBLE; barAction.text = action
            barAction.setOnClickListener { bar.visibility = View.GONE; onAction() }
        } else barAction.visibility = View.GONE
        bar.visibility = View.VISIBLE
        hideBar?.let { bar.removeCallbacks(it) }
        // A message with an action stays longer, so it can be reached (also with a screen reader).
        hideBar = Runnable { bar.visibility = View.GONE }.also { bar.postDelayed(it, if (action != null) 10_000 else 4_000) }
    }

    private fun showNotices() {
        val n = packs.takeNotices(opening = false)
        if (n.isNotEmpty()) showBar(n.joinToString("\n") { IconNoticeText.of(this, it) })
    }

    companion object {
        /**
         * The message about a failure goes after 10 s; until its next attempt a variant's card says that the last one failed (key, text).
         * For each variant, and also when the screen is opened again (QA r22 p3); gone with the process.
         */
        private val lastFailures = HashMap<String, Int>()
        private const val S_AWAITING = "awaiting_permission"
        private const val S_OFF = "permission_off"
        private const val S_KNOWN = "known_packs"
        private const val S_OPEN = "open_section"
        private const val S_SCROLL = "scroll"
        private const val ASK = "ask:"
        private const val ALLOW = "allow:"
        private const val MORE = "more:"
        private const val EXTRA_AT = "at"
        /** The switch for the Arcticons packs in the app list (settings search). */
        const val AT_LIST = "show_arcticons"
        /** The count of chosen icons with their reset. */
        const val AT_PICKS = "picks"
        private const val RESET = "reset"
        fun open(c: Context, at: String? = null) = c.startActivity(Intent(c, IconsActivity::class.java).putExtra(EXTRA_AT, at))
    }
}

/** The text of a notice of task 010 (B1, B4, D5), shown once in settings. */
object IconNoticeText {
    fun of(c: Context, n: IconNotice): String = when (n.kind) {
        IconNotice.Kind.PACK_LOST -> c.getString(R.string.icons_notice_lost, n.label)
        IconNotice.Kind.HARD_TO_SEE -> c.getString(R.string.icons_notice_hard, n.label)
        IconNotice.Kind.UPDATE -> c.getString(R.string.icons_notice_update, n.label)
    }
}
