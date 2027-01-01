package dev.cleanroom.launcher.lock

import android.content.Context
import android.provider.Settings.Global
import android.provider.Settings.Secure
import android.provider.Settings.System as SystemTable
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.dot.LockService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Task 032: whether and how a lock plays. Not touched while the style is None. */
object LockAnimation {
    private val dice = LockDice()

    /** E: this phone plays something of its own when its screen goes off. null: nobody has looked yet, which counts as no. */
    private val _own = MutableStateFlow<Boolean?>(null)
    val own: StateFlow<Boolean?> = _own

    /** E: the launcher's rests beside the phone's own until the user turns it on. */
    fun rests(s: Settings, own: Boolean? = _own.value) = own == true && !s.lockAnyway

    fun scale(c: Context) = Global.getFloat(c.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f)

    /** What plays now with [s], with Random's choice made, and for how long; null: nothing. [preview]: the phone's own animation doesn't matter. */
    fun now(c: Context, s: Settings, preview: Boolean = false): Pair<LockStyle, Long>? {
        val style = LockStyle.fromId(s.lockStyle)
        if (style == LockStyle.NONE || !preview && rests(s)) return null
        val ms = LockMath.plays(s.lockMs, scale(c))
        return if (ms <= 0) null else dice.resolve(style) to ms
    }

    /** The request itself, from any thread. */
    fun request(c: Context): Boolean = when (DebugAids.lockFails) { "refused" -> false; "silent" -> true; else -> LockService.lock(c) }

    // ------------------------------------------------------------------ the phone's own animation

    private const val KEY = "screen_off_animation"
    private const val ADD_ON = "com.zst.xposed.screenoffanimation"

    /** A number other than 0 in any of [tables] means yes; no number, nothing, or a table that can't be read says nothing. */
    fun says(tables: List<() -> String?>): Boolean = tables.any { read ->
        val v = try { read() } catch (e: Exception) { null }
        v?.trim()?.toDoubleOrNull()?.let { !it.isNaN() && it != 0.0 } == true
    }

    suspend fun look(c: Context) {
        val r = c.contentResolver
        _own.value = withContext(Dispatchers.IO) {
            fun table(name: String, read: () -> String?): () -> String? = { if (DebugAids.lockTableThrows == name) throw SecurityException(); read() }
            says(listOf(table("system") { SystemTable.getString(r, KEY) }, table("secure") { Secure.getString(r, KEY) }, table("global") { Global.getString(r, KEY) })) ||
                try { c.packageManager.getPackageInfo(ADD_ON, 0); true } catch (e: Exception) { false }
        }
        DebugAids.log(LockPlayer.TAG) { "own animation ${_own.value}" }
    }

    // ------------------------------------------------------------------ a process that ends meanwhile

    /** A lock is under way. Should the process end before its request, the service asks for it when the system has started it again. */
    private fun mark(c: Context) = File(c.noBackupFilesDir, "lock-under-way")
    private const val FRESH_MS = 15_000L
    fun begun(c: Context) { try { mark(c).createNewFile(); mark(c).setLastModified(System.currentTimeMillis()) } catch (e: Exception) { } }
    fun done(c: Context) { try { mark(c).delete() } catch (e: Exception) { } }
    /** Whether a lock was left undone a moment ago. Not on the main thread. */
    fun leftUndone(c: Context): Boolean {
        val f = mark(c)
        if (!f.exists()) return false
        val age = System.currentTimeMillis() - f.lastModified()
        f.delete()
        return age in 0..FRESH_MS
    }
}
