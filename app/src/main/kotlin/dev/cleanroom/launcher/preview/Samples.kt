package dev.cleanroom.launcher.preview

import android.content.Context
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.GroupPreview
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.NotifData
import dev.cleanroom.launcher.notif.NotifEngine
import dev.cleanroom.launcher.notif.PreviewInfo
import dev.cleanroom.launcher.search.ContactHit
import dev.cleanroom.launcher.search.MessageHit

/** Task 025 F3: invented contents that stand in for real ones behind the settings. They are drawn and nothing else: never posted, stored or read out. */
object Samples {
    /** Sample notifications of one app: a group of three messages, or a call's progress. */
    class Notice(private val c: Context, private val progress: Boolean) {
        /** By the launcher's own rules, so that the preview is what the setting makes of them. */
        fun previews(group: GroupPreview, callProgress: Boolean, apps: List<AppEntry>): Map<AppId, PreviewInfo> {
            val e = NotifEngine().apply { groupPreview = group; showCallProgress = callProgress }
            val now = System.currentTimeMillis()
            for (a in apps) {
                val app = AppId(a.packageName, a.key.serial)
                if (progress) {
                    e.post(NotifData("sample", app, ongoing = true, progress = true, progressMax = 100, progressValue = 45, title = c.getString(R.string.sample_download), text = c.getString(R.string.sample_download_text),
                        whenMs = now - MINUTE, postTime = now - MINUTE))
                    continue
                }
                fun one(key: String, name: Int, text: Int, ago: Long) = NotifData(key, app, groupKey = "sample", conversation = true, title = c.getString(name), text = c.getString(text),
                    whenMs = now - ago * MINUTE, showWhen = true, postTime = now - ago * MINUTE, hasContentIntent = true)
                e.post(one("sample1", R.string.sample_name_1, R.string.sample_text_1, 25))
                e.post(one("sample2", R.string.sample_name_2, R.string.sample_text_2, 9))
                e.post(one("sample3", R.string.sample_name_3, R.string.sample_text_3, 2))
                e.post(NotifData("sample0", app, groupKey = "sample", summaryFlag = true, title = c.getString(R.string.sample_summary), text = c.getString(R.string.sample_summary_text),
                    whenMs = now - 2 * MINUTE, showWhen = true, postTime = now - 2 * MINUTE, hasContentIntent = true))
            }
            return e.previews()
        }
    }

    fun query(c: Context): String = c.getString(R.string.sample_query)
    fun contacts(c: Context) = listOf(R.string.sample_contact_1, R.string.sample_contact_2, R.string.sample_contact_3, R.string.sample_contact_4, R.string.sample_contact_5, R.string.sample_contact_6, R.string.sample_contact_7, R.string.sample_contact_8)
        .mapIndexed { i, n -> ContactHit(-1L - i, "", c.getString(n), null, isWork = false, hasNumber = true) }
    fun messages(c: Context) = System.currentTimeMillis().let { now -> listOf(R.string.sample_name_1 to R.string.sample_message_1, R.string.sample_name_2 to R.string.sample_message_2, R.string.sample_name_3 to R.string.sample_message_3,
        R.string.sample_contact_1 to R.string.sample_message_4, R.string.sample_contact_2 to R.string.sample_message_5, R.string.sample_contact_3 to R.string.sample_message_6)
        .mapIndexed { i, (who, what) -> MessageHit(-1L - i, -1, c.getString(who), c.getString(what), now - (i + 1) * 7 * 60 * MINUTE, sent = false) } }

    private const val MINUTE = 60_000L
}
