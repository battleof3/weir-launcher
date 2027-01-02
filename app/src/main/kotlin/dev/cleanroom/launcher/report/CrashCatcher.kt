package dev.cleanroom.launcher.report

import android.content.Context
import android.os.Looper
import dev.cleanroom.launcher.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Task 035 D: keeps the last crash, without its messages ([CrashText]), and hands it on to the system as if this weren't here. Set up before
 * anything else of the process; nothing is read or written until there is a crash.
 */
class CrashCatcher private constructor(private val dir: String, private val before: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
    private val once = AtomicBoolean()

    override fun uncaughtException(t: Thread, e: Throwable) {
        if (once.compareAndSet(false, true)) try {
            val at = System.currentTimeMillis()
            val main = t === Looper.getMainLooper().thread
            val left = Thread.interrupted() // a mark left on this thread would end the wait at once
            val w = Thread({ try { write(e, at, main) } catch (x: Throwable) { /* given up: the crash goes on as it would have */ } }, "crash-note")
            w.isDaemon = true
            w.start(); w.join(LONGEST_MS)
            if (left) t.interrupt()
        } catch (x: Throwable) { /* without memory, say */ }
        before?.uncaughtException(t, e)
    }

    private fun write(e: Throwable, at: Long, main: Boolean) {
        val text = CrashText.make(e, at, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(at)), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", main)
        File(dir).mkdirs()
        val part = File(dir, PART)
        part.writeText(text)
        if (!part.renameTo(File(dir, NAME))) part.delete()
    }

    companion object {
        private const val LONGEST_MS = 200L
        private const val NAME = "last-crash.txt"
        private const val PART = "last-crash.part"
        private const val TOLD = "last-crash.told"
        private fun dir(c: Context) = c.applicationInfo.dataDir + "/no_backup"

        fun start(base: Context) { Thread.setDefaultUncaughtExceptionHandler(CrashCatcher(dir(base), Thread.getDefaultUncaughtExceptionHandler())) }
        internal fun file(c: Context) = File(dir(c), NAME)
        internal fun part(c: Context) = File(dir(c), PART)
        internal fun told(c: Context) = File(dir(c), TOLD)
    }
}

/** The stored crash for About and the report page. The file is looked for when one of them opens. */
class CrashStore(private val c: Context, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    /** [told]: a report with it was opened, shared or copied, so About says nothing of it anymore. */
    class Found(val crash: Crash, val told: Boolean)
    private val _state = MutableStateFlow<Found?>(null)
    val state: StateFlow<Found?> = _state

    fun look() { scope.launch(io) { _state.value = read() } }

    private fun read(): Found? = try {
        CrashCatcher.part(c).delete()
        val f = CrashCatcher.file(c)
        val crash = if (!f.exists()) null else if (f.length() > CrashText.MAX_BYTES) null else CrashText.read(f.readText())
        if (crash == null || System.currentTimeMillis() - crash.at > CrashText.MAX_AGE_MS) { wipe(); null }
        else Found(crash, CrashCatcher.told(c).let { it.exists() && it.length() < 40 && it.readText() == "${crash.at}" })
    } catch (e: Exception) { null }

    private fun wipe() { CrashCatcher.file(c).delete(); CrashCatcher.told(c).delete() }

    fun remove() { _state.value = null; scope.launch(io) { try { wipe() } catch (e: Exception) { /* looked for again next time */ } } }

    fun told() {
        val now = _state.value ?: return
        if (now.told) return
        _state.value = Found(now.crash, true)
        scope.launch(io) { try { CrashCatcher.told(c).writeText("${now.crash.at}") } catch (e: Exception) { /* the line shows once more */ } }
    }
}
