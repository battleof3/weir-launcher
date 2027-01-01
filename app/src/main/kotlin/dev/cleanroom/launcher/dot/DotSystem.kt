package dev.cleanroom.launcher.dot

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/** Torch state as the camera service reports it (003 A05.5). Pure, so that the toggle rules are unit-testable. */
class TorchState {
    /** null until the platform has reported a state. */
    var on: Boolean? = null
        private set
    var available = true
        private set

    fun onChanged(enabled: Boolean) { on = enabled; available = true }
    fun onUnavailable() { available = false }

    /** What a gesture should set: the opposite of the reported state; null when the torch cannot be used right now. */
    fun target(): Boolean? = if (!available) null else !(on ?: false)
}

/** The flashlight action: the camera service's torch mode (no permission). Main thread only. */
class DotTorch(private val context: Context) {
    private val cm = context.getSystemService(CameraManager::class.java)
    private val state = TorchState()
    private var started = false

    /** Id of the camera that has a flash unit (a back camera when several do), or null. */
    val flashCameraId: String? by lazy {
        try {
            val ids = cm.cameraIdList.filter { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ids.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
                ?: ids.firstOrNull()
        } catch (e: Exception) { null }
    }
    val hasFlash get() = flashCameraId != null

    /** Starts listening to torch status (the callback reports the current state at once). */
    fun start() {
        val id = flashCameraId ?: return
        if (started) return
        started = true
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) state.onChanged(enabled) }
            override fun onTorchModeUnavailable(cameraId: String) { if (cameraId == id) state.onUnavailable() }
        }, Handler(Looper.getMainLooper()))
    }

    enum class Result { DONE, UNAVAILABLE }

    fun toggle(): Result {
        val id = flashCameraId ?: return Result.UNAVAILABLE
        start()
        val target = state.target() ?: return Result.UNAVAILABLE
        return try { cm.setTorchMode(id, target); Result.DONE } catch (e: CameraAccessException) { Result.UNAVAILABLE } catch (e: IllegalArgumentException) { Result.UNAVAILABLE }
    }
}

/** Pause or resume work apps: the user manager's quiet-mode request (003 A05.6). */
object DotWork {
    /** The request works for the default home app without extra permission from Android 10 (answer: DECISIONS). */
    val platformSupported get() = Build.VERSION.SDK_INT >= 29

    /** The device's managed profiles (user type "managed" where the platform tells, else every other profile). */
    fun profiles(context: Context): List<UserHandle> {
        val um = context.getSystemService(UserManager::class.java)
        val la = context.getSystemService(LauncherApps::class.java)
        return um.userProfiles.filter { it != Process.myUserHandle() }.filter { u ->
            if (Build.VERSION.SDK_INT >= 35) try { la.getLauncherUserInfo(u)?.userType == UserManager.USER_TYPE_PROFILE_MANAGED } catch (e: Throwable) { true }
            else true
        }
    }

    fun offered(context: Context) = platformSupported && profiles(context).isNotEmpty()

    enum class Result { NONE, PAUSED, RESUMING, REFUSED }

    /** Pauses every running work profile, or resumes them all when all are paused. */
    fun toggle(context: Context): Result {
        if (!platformSupported) return Result.REFUSED
        val um = context.getSystemService(UserManager::class.java)
        val ps = profiles(context)
        if (ps.isEmpty()) return Result.NONE
        val running = ps.filter { !um.isQuietModeEnabled(it) }
        val pause = running.isNotEmpty()
        return try {
            for (u in if (pause) running else ps) um.requestQuietModeEnabled(pause, u)
            if (pause) Result.PAUSED else Result.RESUMING
        } catch (e: SecurityException) { Result.REFUSED } catch (e: Exception) { Result.REFUSED }
    }
}

/**
 * The lock action's route (DECISIONS): an accessibility service that performs the platform's global lock-screen action
 * and does nothing else. It reads no window content and receives no events.
 */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
        // Task 032: the process ended while a lock was under way: it is still locked.
        kotlin.concurrent.thread(name = "lock-undone") { if (dev.cleanroom.launcher.lock.LockAnimation.leftUndone(this)) lock(this) }
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: android.content.Intent?): Boolean { if (instance === this) instance = null; return super.onUnbind(intent) }

    companion object {
        @Volatile var instance: LockService? = null

        val supported get() = Build.VERSION.SDK_INT >= 28

        fun component(context: Context) = ComponentName(context, LockService::class.java)

        /** True when the user has the service switched on (it may take a moment to connect). */
        fun enabled(context: Context): Boolean {
            if (instance != null) return true
            val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = component(context)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        /** Task 024 B2: opens the quick settings where the status-bar service's way doesn't; false when the access is missing. */
        fun quickSettings(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) == true

        /** Locks the screen; false when the access is missing. */
        fun lock(context: Context): Boolean {
            val s = instance ?: return false
            if (Build.VERSION.SDK_INT < 28) return false
            return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }
}
