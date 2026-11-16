package dev.cleanroom.launcher.ui

import android.content.Context
import dev.cleanroom.launcher.notif.PreviewInfo

/** What a row shows of its app's notifications: the preview, or only an indicator when text is hidden (06 §10.4). */
data class RowPreview(val info: PreviewInfo, val hide: Boolean) {
    companion object {
        /** Height of a row in px: plain rows keep their size, previews make it taller (06 §6.3). */
        fun heightPx(ctx: Context, plainDp: Float, rp: RowPreview?): Int = when {
            rp == null -> ctx.dpi(plainDp)
            rp.hide -> ctx.dpi(52f)
            else -> ctx.dpi(72f)
        }
    }
}
