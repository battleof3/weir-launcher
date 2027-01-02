package dev.cleanroom.launcher.report

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import dev.cleanroom.launcher.DebugAids
import java.io.File

/**
 * Task 035 F, debug builds only. `--es message <text>` and `--ei causes 0..9` go with every crash.
 *
 *   --es op crash         on the main thread, now
 *   --es op thread        in another thread
 *   --es op start         at the very beginning of the next start of the process
 *   --es op memory        runs out of memory
 *   --es op deep          runs out of stack
 *   --es op address --ez on true|false   the report's address goes into files/report-address.txt instead of a browser
 *   --es op words         files/report-words.txt into the field of the open page
 *   --es op press --es name <text>   the button or switch of that name on the open page, as a screen reader presses it
 *   --es op text          what the page shows into files/report-shown.txt, what it says won't fit into files/report-notice.txt, the clipboard into files/report-clip.txt
 */
class ReportDebugReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val message = i.getStringExtra("message") ?: "no message"
        val causes = i.getIntExtra("causes", 0)
        fun error(n: Int): Throwable = if (n == 0) IllegalArgumentException("cause $message") else IllegalStateException("$message $n", error(n - 1))
        when (i.getStringExtra("op")) {
            "crash" -> Handler(Looper.getMainLooper()).post { throw error(causes) }
            "thread" -> Thread({ throw error(causes) }, message).start()
            "start" -> File(c.filesDir, "debug-crash-at-start").writeText(message)
            "memory" -> Handler(Looper.getMainLooper()).post { val all = ArrayList<LongArray>(); while (true) all += LongArray(200_000) }
            "deep" -> Handler(Looper.getMainLooper()).post { deep(1) }
            "words" -> DebugAids.report?.put(File(c.filesDir, "report-words.txt").readText())
            "press" -> DebugAids.report?.let { a ->
                val name = i.getStringExtra("name")
                fun press(v: android.view.View): Boolean {
                    if (v.visibility != android.view.View.VISIBLE) return false
                    if (v is android.view.ViewGroup) for (n in 0 until v.childCount) if (press(v.getChildAt(n))) return true
                    if ((v as? android.widget.TextView)?.text?.toString() != name) return false
                    var b: android.view.View? = v; while (b != null && !b.hasOnClickListeners()) b = b.parent as? android.view.View
                    return b != null && b.isEnabled && b.performClick()
                }
                Log.i("WeirReport", "press ${press(a.window.decorView)}")
            }
            "text" -> DebugAids.report?.let { a ->
                val (s, n) = a.shown()
                File(c.filesDir, "report-shown.txt").writeText(s); File(c.filesDir, "report-notice.txt").writeText(n)
                File(c.filesDir, "report-clip.txt").writeText(a.getSystemService(android.content.ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString().orEmpty())
            }
            "address" -> { DebugAids.reportToFile = i.getBooleanExtra("on", true); Log.i("WeirReport", "address to a file: ${DebugAids.reportToFile}") }
        }
    }
    private fun deep(n: Int): Int = deep(n + 1) + 1
}
