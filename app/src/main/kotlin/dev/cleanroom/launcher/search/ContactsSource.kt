package dev.cleanroom.launcher.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.UserManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.util.LruCache
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped

/** Contact search through the contacts provider's own name filter (spec 07 §2). */
class ContactsSource(private val context: Context) {

    fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private val hasWorkProfile: Boolean
        get() = try { context.getSystemService(UserManager::class.java).userProfiles.size > 1 } catch (e: Exception) { false }

    /** Blocking; run off the main thread. Personal and work rows merged and ordered by display name. */
    fun search(query: String): List<ContactHit> {
        val q = query.trim()
        if (q.isEmpty() || !hasPermission()) return emptyList()
        val personal = try { query(ContactsContract.Contacts.CONTENT_FILTER_URI, q, work = false) } catch (e: Exception) { emptyList() }
        val work = if (hasWorkProfile) try { query(ContactsContract.Contacts.ENTERPRISE_CONTENT_FILTER_URI, q, work = true) } catch (e: Exception) { emptyList() } else emptyList()
        return (personal + work).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.sortName })
    }

    private val ContactHit.sortName get() = name

    private fun query(base: Uri, q: String, work: Boolean): List<ContactHit> {
        var uri = Uri.withAppendedPath(base, Uri.encode(q))
        if (work) uri = uri.buildUpon().appendQueryParameter(ContactsContract.DIRECTORY_PARAM_KEY,
            ContactsContract.Directory.ENTERPRISE_DEFAULT.toString()).build()
        val proj = arrayOf(
            ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
        )
        val out = ArrayList<ContactHit>()
        context.contentResolver.query(uri, proj, null, null, ContactsContract.Contacts.SORT_KEY_PRIMARY)?.use { c ->
            while (c.moveToNext() && out.size < MAX) {
                val id = c.getLong(0)
                val isEnterprise = ContactsContract.Contacts.isEnterpriseContactId(id)
                if (work != isEnterprise) continue // the enterprise filter may echo personal rows
                val lookup = c.getString(1)
                if (lookup.isNullOrEmpty()) continue // §2.3: no lookup key, no row
                var name = c.getString(2).orEmpty()
                val hasNumber = c.getInt(4) > 0
                if (name.isBlank()) name = fallbackName(id, work) ?: ""
                out.add(ContactHit(id, lookup, name.clipped(Clip.LABEL), c.getString(3), work, hasNumber))
            }
        }
        return out
    }

    /** An empty display name is kept; show its first number or email instead (design choice, §2.3). */
    private fun fallbackName(id: Long, work: Boolean): String? {
        numbers(id, work).firstOrNull()?.let { return it.number }
        return try {
            context.contentResolver.query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                ContactsContract.CommonDataKinds.Email.CONTACT_ID + "=?", arrayOf(id.toString()), null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (e: Exception) { null }
    }

    /** The phone numbers of a contact, super-primary flagged. Blocking. */
    fun numbers(id: Long, work: Boolean): List<PhoneNumber> {
        val base = if (work) {
            if (Build.VERSION.SDK_INT >= 34) Phone.ENTERPRISE_CONTENT_URI else return emptyList()
        } else Phone.CONTENT_URI
        val proj = arrayOf(Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY)
        val out = ArrayList<PhoneNumber>()
        try {
            context.contentResolver.query(base, proj, Phone.CONTACT_ID + "=?", arrayOf(id.toString()), null)?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0)?.clipped(Clip.LABEL) ?: continue
                    val label = Phone.getTypeLabel(context.resources, c.getInt(1), c.getString(2)).clipped(Clip.LABEL)
                    out.add(PhoneNumber(n, label, c.getInt(3) > 0))
                }
            }
        } catch (e: Exception) { /* no numbers */ }
        return out
    }

    fun lookupUri(h: ContactHit): Uri = ContactsContract.Contacts.getLookupUri(h.id, h.lookupKey)

    private companion object { const val MAX = 50 }
}

/** Small LRU of decoded contact photos so retyping a query does not reload them (spec 07 §2.4). */
class ContactPhotos(private val context: Context) {
    private val cache = LruCache<String, Bitmap>(120)
    private val missing = HashSet<String>()

    fun cached(uri: String?): Bitmap? = uri?.let { cache.get(it) }
    fun isMissing(uri: String) = synchronized(missing) { uri in missing }

    /** Blocking; run off the main thread. */
    fun load(uri: String): Bitmap? {
        cache.get(uri)?.let { return it }
        val bmp = if (!ProviderAddress.isContentOf(uri, ContactsContract.AUTHORITY)) null else try {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) { null }
        if (bmp != null) cache.put(uri, bmp) else synchronized(missing) { missing.add(uri) }
        return bmp
    }
}
