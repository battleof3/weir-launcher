package dev.cleanroom.launcher.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.ui.ScrubberView

/**
 * Task 018 I, debug builds only (tools/companion.sh). Any number of extras at once, in this order; answers go to logcat under
 * "WeirCompanion". Positions are dp from the screen's top left.
 *
 *   --es set off|own|bee|pencil|bubble|needle|paw|sun|cat|moon|kite|spark   --es animate on|off   --es follow on|off
 *   --es at 200,600          puts it down there, detached
 *   --es act react|idle|yawn|scratch|edge|sit      a reaction or idle act (the cat's states) now
 *   --es random on|off       random idle acts
 *   --ei seed 7              a fixed random sequence from now
 *   --el quiet 20000         instead of D2's 2 minutes, in ms (the last touch counts from the process's last one)
 *   --ei hold 300            freezes the next movement after 300 ms of it (-1: run again); give it with or before the act
 *   --es op drag [--es to 100,500] [--ef speed 400]    a finger goes down on the companion and, with "to", drags it there and holds
 *                            (then: tools/touch.sh --es op move|up)
 *   --es op state            what it is doing, and the frames it has caused
 *   --es op spot             an empty part of Home (or of the app list) to hold a test finger on
 *   --es sheet all|<theme>/<light|dark>            every companion and cat picture, into files/companion/
 */
class CompanionDebugReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        val st = app.settings
        fun say(s: String) { Log.i("WeirCompanion", s) }
        i.getStringExtra("set")?.let { v -> st.update { it.copy(companion = if (v == "off") "" else v) } }
        i.getStringExtra("animate")?.let { v -> st.update { it.copy(companionAnimate = v == "on") } }
        i.getStringExtra("follow")?.let { v -> st.update { it.copy(companionFollow = v == "on") } }
        i.getStringExtra("sheet")?.let { CompanionSheet.write(app, it, ::say) }
        // Read after the settings above: they may have removed the one there was.
        val live = CompanionController.live
        if (live == null) {
            if (i.getStringExtra("op") == "state") say("off: nothing is prepared, no timer, no frames")
            return
        }
        i.getStringExtra("at")?.let { v -> v.split(',').map { it.toFloat() }.let { live.debugDetach(it[0], it[1]) } }
        i.getStringExtra("trace")?.let { live.trace = it == "on" } // tools/companion_path.py
        i.getStringExtra("random")?.let { live.randomActs = it == "on" }
        live.debugRandom(if (i.hasExtra("seed")) i.getIntExtra("seed", 0).toLong() else null, if (i.hasExtra("quiet")) i.getLongExtra("quiet", 0) else null)
        if (i.hasExtra("hold") && i.getIntExtra("hold", 0) < 0) live.debugHold(-1)
        i.getStringExtra("act")?.let { live.debugAct(it) }
        if (i.hasExtra("hold") && i.getIntExtra("hold", 0) >= 0) live.debugHold(i.getIntExtra("hold", 0))
        when (i.getStringExtra("op")) {
            "drag" -> drag(c, live, i)
            "state" -> say(live.debugState())
            "spot" -> say(spot(c))
        }
    }

    private fun touch(c: Context, i: Intent) = dev.cleanroom.launcher.ui.TouchDebugReceiver().onReceive(c, i)

    private fun drag(c: Context, live: CompanionController, i: Intent) {
        val (x, y) = live.debugCenter()
        touch(c, Intent().putExtra("op", "down").putExtra("at", "$x,$y"))
        i.getStringExtra("to")?.let { to -> touch(c, Intent().putExtra("op", "move").putExtra("path", to).putExtra("speed", i.getFloatExtra("speed", 800f))) }
    }

    /** The first point of a grid, from the lower middle up, where nothing takes a touch (B1). */
    private fun spot(c: Context): String {
        val d = c.resources.displayMetrics.density
        val root = ScrubberView.live.lastOrNull { !it.warmTwin && it.isAttachedToWindow }?.rootView ?: return "Home is not there"
        val w = root.width / d; val h = root.height / d
        val live = CompanionController.live ?: return "no companion"
        var y = h * 0.75f
        while (y > 80f) {
            for (share in floatArrayOf(0.5f, 0.35f, 0.65f, 0.2f)) if ((-1..1).all { a -> (-1..1).all { b -> live.debugEmpty((w * share + a * 30) * d, (y + b * 30) * d) } })
                return "empty ${(w * share).toInt()},${y.toInt()}"
            y -= 20f
        }
        return "no empty spot"
    }
}
