package dev.cleanroom.launcher.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.SearchLaunch

/** All disk access for favorites and usage. Call only from the IO thread. */
class Db(private val context: Context) : SQLiteOpenHelper(context, FILE, null, 2) {

    override fun onCreate(db: SQLiteDatabase) = TABLES.forEach { db.execSQL(it.create) }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { if (oldVersion < 2) db.execSQL(WAYS.create) }

    /** Going back from a later build: what it left is kept as far as this build can use it (see [safely]). */
    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun <T> safe(fallback: T, op: () -> T): T = safely(context, FILE, TABLES, fallback, op)

    fun readFavorites(): List<Fav> = safe(emptyList()) {
        readableDatabase.rawQuery("SELECT f.component, f.serial, pkg, missing_since, chosen, since, not_to FROM $FAVORITES f " +
            "LEFT JOIN favorite_ways w ON w.component = f.component AND w.serial = f.serial ORDER BY pos", null).use { c ->
            buildList {
                c.eachRow { add(Fav(EntryKey(it.getString(0), it.getLong(1)), it.getString(2), if (it.isNull(3)) null else it.getLong(3),
                    if (it.isNull(4) || it.isNull(5)) null else WayBack(it.getString(4), it.getLong(5)), it.getString(6))) }
            }
        }
    }

    fun replaceFavorites(list: List<Fav>) = safe(Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(FAVORITES, null, null); db.delete("favorite_ways", null, null)
            list.forEachIndexed { i, f ->
                db.insert(FAVORITES, null, ContentValues().apply {
                    put("pos", i); put("component", f.key.component); put("serial", f.key.serial); put("pkg", f.packageName)
                    if (f.missingSince != null) put("missing_since", f.missingSince) else putNull("missing_since")
                })
                if (f.way != null || f.notTo != null) db.insert("favorite_ways", null, ContentValues().apply {
                    put("component", f.key.component); put("serial", f.key.serial); put("chosen", f.way?.chose); put("since", f.way?.since); put("not_to", f.notTo)
                })
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun readLaunches(table: String, since: Long): List<SearchLaunch> = safe(emptyList()) {
        readableDatabase.rawQuery("SELECT component, serial, time FROM $table WHERE time >= ? ORDER BY time", arrayOf(since.toString())).use { c ->
            buildList { c.eachRow { add(SearchLaunch(EntryKey(it.getString(0), it.getLong(1)), it.getLong(2))) } }
        }
    }

    fun insertLaunch(table: String, key: EntryKey, time: Long) = safe(Unit) {
        writableDatabase.insert(table, null, ContentValues().apply {
            put("component", key.component); put("serial", key.serial); put("time", time)
        })
        Unit
    }

    fun prune(before: Long) = safe(Unit) {
        writableDatabase.delete("launches", "time < ?", arrayOf(before.toString()))
        writableDatabase.delete("search_launches", "time < ?", arrayOf(before.toString()))
        Unit
    }

    internal companion object {
        const val FILE = "launcher.db"
        /** The table's name on every device since the first version: it stays as it is, whatever the names in the code are. */
        private const val FAVORITES = "favourites"
        private fun launchTable(name: String) = TableSpec(name,
            "CREATE TABLE $name (component TEXT NOT NULL, serial INTEGER NOT NULL, time INTEGER NOT NULL)", listOf("component", "serial", "time"))
        /** Answer 021: a favorite's way back and the entry it stays away from ([Fav]), in a table of their own, so that builds from before read and write the favorites as they always did. */
        private val WAYS = TableSpec("favorite_ways", "CREATE TABLE IF NOT EXISTS favorite_ways (component TEXT NOT NULL, serial INTEGER NOT NULL, chosen TEXT, since INTEGER, not_to TEXT, PRIMARY KEY (component, serial))",
            listOf("component", "serial", "chosen", "since", "not_to"), listOf("component", "serial"))
        val TABLES = listOf(
            TableSpec(FAVORITES, "CREATE TABLE $FAVORITES (pos INTEGER NOT NULL, component TEXT NOT NULL, serial INTEGER NOT NULL, pkg TEXT NOT NULL, missing_since INTEGER)",
                listOf("pos", "component", "serial", "pkg", "missing_since")),
            launchTable("launches"), launchTable("search_launches"), WAYS,
        )
    }
}
