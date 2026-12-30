package dev.cleanroom.launcher.dot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.view.ViewGroup
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.ui.ScrubberView

/**
 * Task 027 C, debug builds only (tools/dot_icons.py). Answers go to logcat under "WeirDot".
 *
 *   --es op set --es gesture tap|double_tap|long_press|swipe_up|... --es to open_search            an action of the launcher's own
 *   --es op set --es gesture tap --es to app:pkg/class        --es to shortcut:pkg/id         an app, a shortcut (of the own profile; app:serial:pkg/class of another)
 *   --es op clear                  nothing on any gesture
 *   --es op symbol --es to star    the button's symbol; "none" follows the tap action
 *   --es op hold --es gesture swipe_up     the preview of that gesture stays, on the pressed button ("rest": the icon at rest on the button at rest)
 *   --es op blank                  the button without an icon, as pressed or not as before; "hold" ends it
 *   --es op own_art                writes the measured shapes of the launcher's own drawings to cache/own_art.txt, as OwnArt has them
 *   --es op own_check              how far OwnArt's lines are from the drawings, at most
 */
class DotDebugReceiver : BroadcastReceiver() {
    private fun say(s: String) { Log.i("WeirDot", s) }

    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        val gesture = i.getStringExtra("gesture")?.let { n -> Gesture.entries.firstOrNull { it.name.equals(n, true) } }
        val to = i.getStringExtra("to").orEmpty()
        when (i.getStringExtra("op")) {
            "set" -> {
                val p = to.split(':')
                val serial = if (p.size == 3) p[1].toLong() else 0L
                app.dot.assign(gesture ?: return say("which gesture?"), when (p[0]) {
                    "app" -> DotAction.App(p.last(), serial)
                    "shortcut" -> DotAction.Shortcut(p.last().substringBefore('/'), p.last().substringAfter('/'), serial)
                    else -> DotAction.Builtin(to)
                })
                say("set")
            }
            "clear" -> { Gesture.entries.forEach { app.dot.clear(it) }; say("cleared") }
            "symbol" -> { app.dot.setIcon(to.takeIf { it != "none" }); say("symbol") }
            "hold" -> say(button()?.hold(gesture)?.let { if (it) "held" else "no icon" } ?: "no button")
            "blank" -> say(button()?.blank()?.let { "blank" } ?: "no button")
            "own_art" -> Thread {
                java.io.File(app.cacheDir, "own_art.txt").writeText(names(app).mapNotNull { (id, name) -> measured(app, id)?.let { "        R.drawable.$name to s(${it.left}f, ${it.top}f, ${it.right}f, ${it.bottom}f)," } }.joinToString("\n"))
                say("done")
            }.start()
            "own_check" -> Thread {
                val far = names(app).keys.maxOf { id -> val a = OwnArt.shape(id); val b = measured(app, id)
                    if (a == null || b == null) 1f else maxOf(maxOf(kotlin.math.abs(a.left - b.left), kotlin.math.abs(a.top - b.top)), maxOf(kotlin.math.abs(a.right - b.right), kotlin.math.abs(a.bottom - b.bottom))) }
                say("own_check ${NAMES.size} drawings, farthest $far of the box")
            }.start()
        }
    }

    private fun names(app: LauncherApp) = NAMES.associateBy { app.resources.getIdentifier(it, "drawable", app.packageName) }

    private fun measured(app: LauncherApp, id: Int): IconShape? {
        val n = 1200
        val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        app.getDrawable(id)!!.apply { setBounds(0, 0, n, n); draw(android.graphics.Canvas(b)) }
        val p = IntArray(n * n); b.getPixels(p, 0, n, 0, 0, n, n)
        return IconShape.measure(IntArray(p.size) { p[it] ushr 24 }, n)
    }

    private fun button(): DotButton? {
        fun of(v: View): DotButton? = if (v is DotButton) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { of(g.getChildAt(it)) } }
        return ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView?.let { of(it) }
    }

    private companion object {
        /** The drawings the button, its menu and its picker show. */
        val NAMES = ("ic_sym_dot ic_sym_ring ic_sym_plus ic_sym_star ic_sym_heart ic_sym_bolt ic_sym_diamond ic_sym_moon ic_sym_sun " +
            "ic_sym_drop ic_dot_unset ic_dot_search ic_dot_agenda ic_dot_apps ic_dot_shade ic_dot_camera ic_dot_quick " +
            "ic_dot_flashlight ic_dot_flip ic_dot_lock ic_dot_work ic_settings ic_role_phone ic_role_message ic_role_browser " +
            "ic_role_map ic_role_mail ic_role_music ic_role_photo ic_appcat_general").split(' ')
    }
}
