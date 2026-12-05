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
                "expand" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_EXPAND) }
                "collapse" -> act(text) { it.performAction(AccessibilityNodeInfo.ACTION_COLLAPSE) }
                "perform" -> act(text) { n -> // perform the custom action whose label contains --es label LABEL
                    val label = i.getStringExtra("label").orEmpty()
                    val a = n.actionList.firstOrNull { it.label?.contains(label, true) == true }
                    if (a == null) false else n.performAction(a.id)
                }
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
