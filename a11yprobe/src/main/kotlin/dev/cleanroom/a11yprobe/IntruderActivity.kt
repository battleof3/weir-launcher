package dev.cleanroom.a11yprobe

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/**
 * Task 011 C2 (T14, T14a): what an ordinary app without any permission can do to the launcher. Each try and its outcome go to the
 * log (tag INTRUDER). `am start -n dev.cleanroom.a11yprobe/.IntruderActivity`, with `--ez home true` for the intents to Home.
 */
class IntruderActivity : Activity() {
    private val pkg = "dev.cleanroom.launcher"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("home", false)) home() else closed()
    }

    private fun attempt(what: String, f: () -> Any?) {
        val r = try { "went through: ${f()}" } catch (e: Exception) { "refused: ${e.javaClass.simpleName}: ${e.message?.take(160)}" }
        Log.i("INTRUDER", "$what: $r")
    }

    private fun closed() {
        for (c in listOf("SettingsActivity", "icons.IconsActivity", "wallpaper.WallpaperActivity"))
            attempt("open $c") { startActivity(Intent().setClassName(pkg, "$pkg.$c")) }
        for (c in listOf("tile.FlipTileService", "dot.LockService", "notif.LauncherNotificationListener")) {
            attempt("bind $c") {
                bindService(Intent().setClassName(pkg, "$pkg.$c"), object : ServiceConnection {
                    override fun onServiceConnected(n: ComponentName, b: IBinder?) { Log.i("INTRUDER", "CONNECTED to $c") }
                    override fun onServiceDisconnected(n: ComponentName) = Unit
                }, Context.BIND_AUTO_CREATE)
            }
            attempt("start $c") { startService(Intent().setClassName(pkg, "$pkg.$c")) }
        }
        for (a in listOf("STRIP", "LOOK", "TOUCH", "PARALLAX", "COMPANION", "ICONS", "WEATHER"))
            sendOrderedBroadcast(Intent("$pkg.DEBUG_$a").setPackage(pkg).putExtra("theme", "night").putExtra("mode", "dark").putExtra("cmd", "status"), null)
        for (a in listOf("androidx.profileinstaller.action.INSTALL_PROFILE", "androidx.profileinstaller.action.BENCHMARK_OPERATION"))
            sendBroadcast(Intent(a).setClassName(pkg, "androidx.profileinstaller.ProfileInstallReceiver"))
        for (a in listOf(Intent.ACTION_PACKAGE_REMOVED, Intent.ACTION_USER_PRESENT)) attempt("send $a") { sendBroadcast(Intent(a, Uri.parse("package:$pkg")).setPackage(pkg)) }
        Log.i("INTRUDER", "done")
    }

    /** Home is open to every app: nothing in the intent may change more than what the Home button does. */
    private fun home() {
        val c = ComponentName(pkg, "$pkg.HomeActivity")
        val n = Intent.FLAG_ACTIVITY_NEW_TASK
        val tries = listOf(
            "empty" to Intent(),
            "view" to Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/x")),
            "extras" to Intent(Intent.ACTION_MAIN).putExtra("theme", "night").putExtra("open_search", true).putExtra("mode", 99).putExtra("dot_menu", true),
            "wrong types" to Intent(Intent.ACTION_MAIN).putExtra("mode", "text").putExtra("dot_menu", intArrayOf(1, 2)).putExtra("theme", Bundle()),
            "delete" to Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")),
            "long action" to Intent("x".repeat(20_000)),
            "bad data" to Intent(Intent.ACTION_MAIN, Uri.parse("::://%%%")),
            "large extra" to Intent(Intent.ACTION_MAIN).putExtra("blob", ByteArray(200_000)),
            "unknown class inside" to Intent(Intent.ACTION_MAIN).putExtra("p", Odd()),
        )
        val h = Handler(Looper.getMainLooper())
        tries.forEachIndexed { i, (name, it) -> h.postDelayed({ attempt("home, $name") { startActivity(it.setComponent(c).addFlags(n)) } }, 900L * i) }
        h.postDelayed({ Log.i("INTRUDER", "done"); finish() }, 900L * tries.size)
    }

    /** A class the launcher does not have: reading any extra of its intent throws there. */
    class Odd() : android.os.Parcelable {
        override fun describeContents() = 0
        override fun writeToParcel(d: android.os.Parcel, f: Int) = d.writeInt(1)
        companion object CREATOR : android.os.Parcelable.Creator<Odd> {
            override fun createFromParcel(s: android.os.Parcel) = Odd()
            override fun newArray(n: Int) = arrayOfNulls<Odd>(n)
        }
    }
}
