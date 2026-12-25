package dev.cleanroom.launcher.search

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped

/** SMS search (spec 07 §4). Only active in builds with the SMS permission (BuildConfig.SMS_SEARCH). */
class MessagesSource(private val context: Context) {

    /** Sender names looked up during the current search only (§4.4). */
    private val names = HashMap<String, String?>()
    fun newSearch() = synchronized(names) { names.clear() }

    private companion object {
        /** Far beyond any text message; a row's snippet is searched in this much. */
        const val MAX_BODY = 20_000
    }

    fun hasPermission() = BuildConfig.SMS_SEARCH &&
        context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Blocking; run off the main thread. Newest first, at most 4. */
    fun search(query: String, limit: Int = SearchLayout.MESSAGES_MAX): List<MessageHit> {
        val q = query.trim()
        if (q.isEmpty() || !hasPermission()) return emptyList()
        val out = ArrayList<MessageHit>()
        try {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf("_id", "thread_id", "address", "body", "date", "type"),
                SmsText.SELECTION, arrayOf(SmsText.selectionArg(q)), "date DESC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val body = c.getString(3)?.clipped(MAX_BODY) ?: continue
                    out.add(MessageHit(c.getLong(0), c.getLong(1), c.getString(2).orEmpty().clipped(Clip.LABEL), body, c.getLong(4),
                        sent = c.getInt(5) != Telephony.Sms.MESSAGE_TYPE_INBOX))
                }
            }
        } catch (e: Exception) { return emptyList() }
        return out
    }

    /** The contact name for an address, or the raw address (§4.4). Needs the contacts permission. */
    fun senderName(address: String): String {
        if (address.isEmpty()) return address
        synchronized(names) { if (names.containsKey(address)) return names[address] ?: address }
        var name: String? = null
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try {
                val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
                context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) name = it.getString(0)?.clipped(Clip.LABEL)
                }
            } catch (e: Exception) { /* raw address */ }
        }
        synchronized(names) { names[address] = name }
        return name ?: address
    }

    /** §4.5: the conversation in the default SMS app, else a new conversation with the sender. */
    fun open(hit: MessageHit): Boolean {
        val pkg = try { Telephony.Sms.getDefaultSmsPackage(context) } catch (e: Exception) { null }
        if (pkg != null && hit.threadId > 0) {
            try {
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://mms-sms/conversations/${hit.threadId}"),
                    "vnd.android-dir/mms-sms").setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                return true
            } catch (e: Exception) { /* fall through */ }
        }
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:" + Uri.encode(hit.address)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) { false }
    }
}
