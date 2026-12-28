package dev.cleanroom.launcher.ui

import android.content.Context
import dev.cleanroom.launcher.notif.PreviewInfo

/** What a row shows of its app's notifications: the preview, or only an indicator when text is hidden (06 §10.4). */
data class RowPreview(
    val info: PreviewInfo,
    /** Hide notification text (06 §10.4): indicator only, and the spoken description carries no text either. */
    val hide: Boolean,
    /** Task 003 B06.2: app-list preview style "indicator only" (spoken text stays). */
    val indicatorOnly: Boolean = false,
    /** Task 003 B06.1: swipe right opens the panel, swipe left dismisses, no expand control. */
    val split: Boolean = false,
    /**
     * The keyguard is up (06 §10.2): nothing of the notification is drawn or spoken, but the row keeps the height it will
     * have, so that nothing jumps when the keyguard ends (QA r5, plain-then-jump after unlock).
     */
    val masked: Boolean = false,
) {
    val indicator get() = hide || indicatorOnly

    companion object {
        /** Height of a row [plainPx] high: a preview's text makes it taller (06 §6.3, 020 A1), the indicator alone doesn't. */
        fun heightPx(ctx: Context, plainPx: Int, compact: Boolean, rp: RowPreview?): Int =
            if (rp == null || rp.indicator) plainPx else HomeRows.previewPx(ctx, plainPx, compact)
    }
}
