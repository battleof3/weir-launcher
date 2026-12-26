package dev.cleanroom.launcher.icons

import android.content.Context

/** Task 011 C4: release builds have no stand-in for the release listing and no other icon-pack test aids. */
@Suppress("UNUSED_PARAMETER")
object IconDebug {
    fun standIn(): String? = null
    fun standInNote(): Int? = null
    fun checkIntervalOverride(): Long = 0L
    fun meteredOverride(): Boolean? = null
    fun allowedStandIn(url: String, standIn: String): Boolean = false
    fun init(c: Context) {}
}
