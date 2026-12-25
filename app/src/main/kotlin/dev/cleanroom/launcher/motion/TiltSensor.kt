package dev.cleanroom.launcher.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import dev.cleanroom.launcher.BuildConfig

/**
 * Task 017 C: the pose sensor, read about 20 times a second while registered. Readings are turned into r and q against the
 * pose of the first one and dropped at once. Main thread.
 */
class TiltSensor(private val context: Context, private val onPose: (r: Float, q: Float, still: Boolean) -> Unit) : SensorEventListener {
    private val manager by lazy { context.getSystemService(SensorManager::class.java) }
    private var neutral: FloatArray? = null
    private var last = 0L
    private val stillness = Tilt.Stillness()
    var registered = false
        private set

    fun register(reason: String) {
        if (registered) return
        val s = sensor(context) ?: return
        neutral = null; last = 0L; stillness.reset()
        registered = try { manager.registerListener(this, s, PERIOD_US, 0) } catch (e: RuntimeException) { false }
        if (BuildConfig.DEBUG) Log.i(TAG, "sensor registered at ${SystemClock.uptimeMillis()}: $reason")
        if (registered) fake?.let { startFake() }
    }

    fun unregister(reason: String) {
        if (!registered) return
        manager.unregisterListener(this)
        registered = false
        handler.removeCallbacks(tick)
        neutral = null
        if (BuildConfig.DEBUG) Log.i(TAG, "sensor unregistered at ${SystemClock.uptimeMillis()}: $reason")
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (fake != null) return // the debug build's scripted poses take their place
        if (!registered) return
        // The platform may deliver faster than asked: the extra readings are dropped.
        val now = e.timestamp
        if (last != 0L && now - last < MIN_GAP_NS) return
        last = now
        val v = Tilt.quaternion(e.values) ?: return
        reading(Tilt.matrix(v[0], v[1], v[2], v[3]), now / 1e9f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun reading(pose: FloatArray, time: Float) {
        val from = neutral ?: pose.copyOf().also { neutral = it }
        @Suppress("DEPRECATION")
        val rotation = (context as? android.app.Activity)?.windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        val (r, q) = Tilt.rollPitch(Tilt.turn(from, pose), rotation)
        onPose(r, q, stillness.still(pose, time))
    }

    // Debug builds: poses from a script, through the same path (017 E). The real sensor stays registered and is not looked at.
    private var fake: ((Float) -> FloatArray)? = null
    private val handler = Handler(Looper.getMainLooper())
    private var fakeStart = 0L
    private val tick = object : Runnable {
        override fun run() {
            val f = fake ?: return
            if (!registered) return
            val t = (SystemClock.uptimeMillis() - fakeStart) / 1000f
            reading(f(t), t)
            handler.postDelayed(this, 50)
        }
    }

    /** [poses] gives the pose [t] seconds after its start; null: the real readings again. A new neutral pose is taken. */
    fun script(neutralPose: FloatArray?, poses: ((Float) -> FloatArray)?) {
        fake = poses
        handler.removeCallbacks(tick)
        neutral = neutralPose?.copyOf(); stillness.reset()
        if (poses != null && registered) startFake()
    }

    private fun startFake() {
        fakeStart = SystemClock.uptimeMillis()
        handler.removeCallbacks(tick); handler.post(tick)
    }

    companion object {
        const val TAG = "WeirTilt"
        private const val PERIOD_US = 50_000
        private const val MIN_GAP_NS = 40_000_000L

        /** A sensor that needs no permission and gives the whole pose; null when the device has none. */
        fun sensor(c: Context): Sensor? = try {
            c.getSystemService(SensorManager::class.java)?.let { it.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: it.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
        } catch (e: RuntimeException) { null }
    }
}
