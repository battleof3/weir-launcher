package dev.cleanroom.a11yprobe

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Test helper (debug only). Logs every event a screen reader would get and, on request, the nodes it could reach.
 * Commands: adb shell am broadcast -a dev.cleanroom.a11yprobe.CMD --es cmd dump|focus|click|expand|collapse [--es text TEXT]
 *   dump: every visible-to-user node of the launcher windows, with focus / importance / actions (tag A11YP)
 *   focus TEXT: puts accessibility focus on the first node whose text, description or state contains TEXT
 *   perform TEXT --es label LABEL: performs the custom action (screen-reader action menu entry) with that label
 *   order: what a screen reader would stop at, in its order (traversal-after requests are followed)
 *   walk --es to next|prev --ei n COUNT: moves the focus that many steps through that order, scrolling a list on at its end
 *   forward TEXT / back TEXT: one step up or down on a slider (the scroll actions)
 *   click TEXT / expand TEXT / collapse TEXT: performs the action on that node (as a screen reader's double tap would)
 */
class ProbeService : AccessibilityService() {
    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val text = i.getStringExtra("text").orEmpty()
            when (i.getStringExtra("cmd")) {
                "dump" -> dump()
                "focus" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) }
                "click" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
                "forward" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }
                "back" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) }
                "expand" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_EXPAND) }
                "collapse" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_COLLAPSE) }
                "perform" -> act(text) { n -> // perform the custom action whose label contains --es label LABEL
                    val label = i.getStringExtra("label").orEmpty()
                    val a = n.actionList.firstOrNull { it.label?.contains(label, true) == true }
                    if (a == null) false else n.performAction(a.id)
                }
                "order" -> { stops().forEach { Log.d(TAG, "ORDER " + say(it)) }; Log.d(TAG, "ORDEREND") }
                "walk" -> walk(i.getStringExtra("to") != "prev", i.getIntExtra("n", 1))
                "focused" -> Log.d(TAG, "focused: " + (findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)?.let { describe(it) } ?: "NONE"))
            }
        }
    }

    override fun onServiceConnected() {
        registerReceiver(rx, IntentFilter("dev.cleanroom.a11yprobe.CMD"), Context.RECEIVER_EXPORTED)
        Log.d(TAG, "connected")
    }

    override fun onDestroy() { try { unregisterReceiver(rx) } catch (e: Exception) { }; super.onDestroy() }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val t = AccessibilityEvent.eventTypeToString(e.eventType)
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && e.contentChangeTypes == AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE) return
        Log.d(TAG, "EVENT $t pkg=${e.packageName} cls=${e.className} text=${e.text} desc=${e.contentDescription} change=${e.contentChangeTypes} state=${e.source?.stateDescription}")
    }

    override fun onInterrupt() = Unit

    private fun nodes(): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo?) { if (n == null) return; out.add(n); for (i in 0 until n.childCount) walk(n.getChild(i)) }
        for (w in windows) walk(w.root)
        return out
    }

    // ---- the reading order
    private class Tree(val n: AccessibilityNodeInfo, var up: Tree?, val stop: Boolean) { val kids = ArrayList<Tree>() }

    /** The places a screen reader stops at in the active window. A node that asks to come after another one follows it and everything in it. */
    private fun stops(): List<AccessibilityNodeInfo> {
        val root = rootInActiveWindow ?: return emptyList()
        val all = LinkedHashMap<AccessibilityNodeInfo, Tree>()
        fun build(n: AccessibilityNodeInfo, up: Tree?, inside: Boolean): Tree {
            val own = n.isClickable || n.isScreenReaderFocusable || n.isHeading
            val says = n.text != null || n.contentDescription != null
            val t = Tree(n, up, n.isVisibleToUser && (own || says && !inside)); all[n] = t
            for (i in 0 until n.childCount) n.getChild(i)?.let { t.kids.add(build(it, t, inside || own)) }
            return t
        }
        val top = build(root, null, false)
        for (t in all.values.toList()) {
            val after = t.n.traversalAfter?.let { all[it] } ?: continue
            if (generateSequence(after) { it.up }.any { it === t }) continue // it asks to follow something inside itself
            t.up?.kids?.remove(t); after.kids.add(t); t.up = after
        }
        val out = ArrayList<AccessibilityNodeInfo>()
        fun read(t: Tree) { if (t.stop) out.add(t.n); t.kids.forEach(::read) }
        read(top)
        return out
    }

    private fun say(n: AccessibilityNodeInfo): String {
        fun inner(k: AccessibilityNodeInfo): String = k.contentDescription?.toString() ?: k.text?.toString() ?: (0 until k.childCount).mapNotNull { k.getChild(it) }.map(::inner).filter { it.isNotEmpty() }.joinToString(" / ")
        val r = android.graphics.Rect(); n.getBoundsInScreen(r)
        return "'${inner(n)}'${if (n.isHeading) " heading" else ""}${if (n.isEnabled) "" else " disabled"}${if (n.isCheckable) (if (n.isChecked) " checked" else " unchecked") else ""}${n.stateDescription?.let { " ($it)" } ?: ""} ${r.top}..${r.bottom}"
    }

    private fun scrollable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? = generateSequence(n.parent) { it.parent }.firstOrNull { it.isScrollable }

    private fun walk(on: Boolean, left: Int, scrolled: Boolean = false) {
        if (left <= 0) { Log.d(TAG, "WALKEND"); return }
        val main = android.os.Handler(mainLooper)
        val order = stops()
        val at = order.indexOfFirst { it.isAccessibilityFocused }
        val list = order.getOrNull(at)?.let(::scrollable) ?: if (scrolled) order.firstNotNullOfOrNull(::scrollable) else null
        val inList = { n: AccessibilityNodeInfo -> list != null && scrollable(n) == list }
        val next = when {
            at >= 0 -> order.getOrNull(if (on) at + 1 else at - 1)
            scrolled -> if (on) order.firstOrNull(inList) else order.lastOrNull(inList)
            else -> order.firstOrNull()
        }
        val scroll = if (on) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (list != null && (next == null || !inList(next)) && list.actionList.any { it.id == scroll }) {
            Log.d(TAG, "WALK scrolls: ${list.performAction(scroll)}")
            main.postDelayed({ walk(on, left, true) }, 500)
            return
        }
        if (next == null) { Log.d(TAG, "WALK end of the order"); Log.d(TAG, "WALKEND"); return }
        val done = next.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        Log.d(TAG, "WALK ${say(next)}${if (done) "" else " REFUSED"}")
        main.postDelayed({ walk(on, left - 1) }, 150)
    }

    private fun describe(n: AccessibilityNodeInfo) =
        "${n.className.toString().substringAfterLast('.')} text='${n.text}' desc='${n.contentDescription}' state='${n.stateDescription}' " +
            "heading=${n.isHeading} focused=${n.isAccessibilityFocused} visible=${n.isVisibleToUser} clickable=${n.isClickable} id=${n.viewIdResourceName} " +
            "actions=${n.actionList.map { it.label ?: it.id }}"

    private fun dump() {
        for (n in nodes()) if (n.isVisibleToUser && (n.text != null || n.contentDescription != null || n.isClickable)) Log.d(TAG, "NODE " + describe(n))
        Log.d(TAG, "DUMPEND")
    }

    private fun act(text: String, f: (AccessibilityNodeInfo) -> Boolean) {
        val n = nodes().firstOrNull { it.isVisibleToUser && listOf(it.text, it.contentDescription, it.stateDescription).any { s -> s?.contains(text, true) == true } }
        if (n == null) { Log.d(TAG, "ACT not found: $text"); return }
        Log.d(TAG, "ACT on ${describe(n)} -> ${f(n)}")
    }

    companion object { const val TAG = "A11YP" }
}
