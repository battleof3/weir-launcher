package dev.cleanroom.notifier

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Log
import java.util.Random

/** Task 008 C: plain white, black, red and blue wallpapers and a busy, many-colored one (original, drawn here, always the same). */
object TestWallpapers {
    fun set(c: Context, kind: String) {
        val bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        when (kind) {
            "white" -> cv.drawColor(0xFFFFFFFF.toInt())
            "black" -> cv.drawColor(0xFF000000.toInt())
            "red" -> cv.drawColor(0xFFC62828.toInt())
            "blue" -> cv.drawColor(0xFF1E4FC2.toInt())
            else -> busy(cv)
        }
        WallpaperManager.getInstance(c).setBitmap(bmp)
    }

    /** Overlapping shapes in many colors from near-white to near-black, with fine detail, like a crowded photo. */
    private fun busy(cv: Canvas) {
        val r = Random(8)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cols = intArrayOf(0xFFF7F3E3.toInt(), 0xFFFFD23F.toInt(), 0xFFEE4266.toInt(), 0xFF3BCEAC.toInt(), 0xFF0EAD69.toInt(), 0xFF540D6E.toInt(), 0xFF101820.toInt(), 0xFF2D7DD2.toInt(), 0xFFF45D01.toInt(), 0xFFFFFFFF.toInt())
        cv.drawColor(0xFF8FB8DE.toInt())
        for (n in 0 until 900) {
            p.color = cols[r.nextInt(cols.size)]; p.alpha = 150 + r.nextInt(106)
            val x = r.nextFloat() * cv.width; val y = r.nextFloat() * cv.height
            val s = (if (n < 200) 60f else 12f) + r.nextFloat() * (if (n < 200) 200f else 60f)
            if (n % 2 == 0) cv.drawCircle(x, y, s / 2, p) else { cv.save(); cv.rotate(r.nextFloat() * 90, x, y); cv.drawRect(x, y, x + s, y + s * 0.4f, p); cv.restore() }
        }
    }
}

/** Task 008 C: sets and clears an alarm clock entry, which the platform reports as the next alarm. */
object AlarmFixture {
    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 8, Intent(c, ActionReceiver::class.java).setAction("alarm"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun set(c: Context, minutes: Int) {
        val at = (System.currentTimeMillis() / 60_000 + minutes) * 60_000
        c.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, null), pi(c))
        Log.i("NotifierAlarm", "alarm at $at")
    }

    fun clear(c: Context) { c.getSystemService(AlarmManager::class.java).cancel(pi(c)); Log.i("NotifierAlarm", "alarm cleared") }
}
