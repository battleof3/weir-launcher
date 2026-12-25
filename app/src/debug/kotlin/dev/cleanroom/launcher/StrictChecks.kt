package dev.cleanroom.launcher

import android.os.Build
import android.os.StrictMode

/** Task 011 B3, debug builds only: the platform's strict checks. Violations are written to the log (tag StrictMode), nothing stops. */
object StrictChecks {
    fun start() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().detectCustomSlowCalls().penaltyLog().build())
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectActivityLeaks().detectLeakedClosableObjects().detectLeakedRegistrationObjects()
            .detectLeakedSqlLiteObjects().detectFileUriExposure()
            .apply { if (Build.VERSION.SDK_INT >= 31) detectUnsafeIntentLaunch().detectIncorrectContextUse() }
            .penaltyLog().build())
    }
}
