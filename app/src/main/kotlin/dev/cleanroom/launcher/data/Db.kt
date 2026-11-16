package dev.cleanroom.launcher.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.SearchLaunch

/** All disk access for favourites and usage. Call only from the IO thread. */
class Db(context: Context) : SQLiteOpenHelper(context, "launcher.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE favourites (pos INTEGER NOT NULL, component TEXT NOT NULL, serial INTEGER NOT NULL, pkg TEXT NOT NULL, missing_since INTEGER)")
        db.execSQL("CREATE TABLE launches (component TEXT NOT NULL, serial INTEGER NOT NULL, time INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE search_launches (component TEXT NOT NULL, serial INTEGER NOT NULL, time INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun readFavourites(): List<Fav> = readableDatabase.rawQuery(
        "SELECT component, serial, pkg, missing_since FROM favourites ORDER BY pos", null,
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(Fav(EntryKey(c.getString(0), c.getLong(1)), c.getString(2), if (c.isNull(3)) null else c.getLong(3)))
        }
    }

    fun replaceFavourites(list: List<Fav>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("favourites", null, null)
            list.forEachIndexed { i, f ->
                db.insert("favourites", null, ContentValues().apply {
                    put("pos", i); put("component", f.key.component); put("serial", f.key.serial); put("pkg", f.packageName)
                    if (f.missingSince != null) put("missing_since", f.missingSince) else putNull("missing_since")
                })
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun readLaunches(table: String, since: Long): List<SearchLaunch> = readableDatabase.rawQuery(
        "SELECT component, serial, time FROM $table WHERE time >= ? ORDER BY time", arrayOf(since.toString()),
    ).use { c -> buildList { while (c.moveToNext()) add(SearchLaunch(EntryKey(c.getString(0), c.getLong(1)), c.getLong(2))) } }

    fun insertLaunch(table: String, key: EntryKey, time: Long) {
        writableDatabase.insert(table, null, ContentValues().apply {
            put("component", key.component); put("serial", key.serial); put("time", time)
        })
    }

    fun prune(before: Long) {
        writableDatabase.delete("launches", "time < ?", arrayOf(before.toString()))
        writableDatabase.delete("search_launches", "time < ?", arrayOf(before.toString()))
    }
}
