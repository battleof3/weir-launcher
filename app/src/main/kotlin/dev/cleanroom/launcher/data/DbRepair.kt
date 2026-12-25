package dev.cleanroom.launcher.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

/** One table as this build knows it. */
class TableSpec(val name: String, val create: String, val columns: List<String>, val key: List<String> = emptyList())

/** A column as a database reports it (PRAGMA table_info). */
data class ColumnInfo(val name: String, val notNull: Boolean, val hasDefault: Boolean, val inKey: Boolean)

/** Whether this build can read and write a table with the columns [have]: a later build may have added ones that need no value. */
fun tableFits(have: List<ColumnInfo>, spec: TableSpec): Boolean =
    have.map { it.name }.containsAll(spec.columns) &&
        have.filter { it.name !in spec.columns }.all { !it.notNull || it.hasDefault } &&
        have.filter { it.inKey }.map { it.name }.toSet() == spec.key.toSet()

/**
 * Task 011 B4: runs [op]; when the database fails it (damaged, a table missing or changed by a later build), the tables are put
 * right, keeping the rows that can still be read, and it is tried once more. A corrupt file is started afresh. Never throws:
 * [fallback] when nothing helps. Costs nothing while the database is sound.
 */
internal fun <T> SQLiteOpenHelper.safely(context: Context, file: String, tables: List<TableSpec>, fallback: T, op: () -> T): T {
    try { return op() } catch (e: Exception) { Log.w(TAG, "$file: ${e.javaClass.simpleName}") }
    try {
        repair(writableDatabase, tables)
        return op()
    } catch (e: SQLiteDatabaseCorruptException) {
        try { close(); context.deleteDatabase(file); return op() } catch (again: Exception) { Log.w(TAG, "$file: ${again.javaClass.simpleName}") }
    } catch (e: Exception) { Log.w(TAG, "$file: ${e.javaClass.simpleName}") }
    return fallback
}

private const val TAG = "LauncherDb"

private fun columns(db: SQLiteDatabase, table: String): List<ColumnInfo> = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
    buildList { while (c.moveToNext()) add(ColumnInfo(c.getString(1), c.getInt(3) != 0, !c.isNull(4), c.getInt(5) != 0)) }
}

private fun repair(db: SQLiteDatabase, tables: List<TableSpec>) {
    db.beginTransaction()
    try {
        for (t in tables) {
            val have = columns(db, t.name)
            if (have.isNotEmpty() && tableFits(have, t)) continue
            val kept = if (have.isEmpty()) emptyList() else salvage(db, t, have.map { it.name })
            db.execSQL("DROP TABLE IF EXISTS ${t.name}")
            db.execSQL(t.create)
            for (row in kept) db.insert(t.name, null, row) // a row that no longer fits is refused and left out
        }
        db.setTransactionSuccessful()
    } finally { db.endTransaction() }
}

private fun salvage(db: SQLiteDatabase, t: TableSpec, have: List<String>): List<ContentValues> {
    val cols = t.columns.filter { it in have }
    val out = ArrayList<ContentValues>()
    if (cols.isEmpty()) return out
    try {
        db.query(t.name, cols.toTypedArray(), null, null, null, null, null).use { c ->
            while (c.moveToNext()) try {
                out.add(ContentValues().apply {
                    cols.forEachIndexed { i, name ->
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> putNull(name)
                            Cursor.FIELD_TYPE_INTEGER -> put(name, c.getLong(i))
                            Cursor.FIELD_TYPE_BLOB -> put(name, c.getBlob(i))
                            else -> put(name, c.getString(i))
                        }
                    }
                })
            } catch (e: Exception) { /* this row can't be read */ }
        }
    } catch (e: Exception) { /* what was read so far */ }
    return out
}

/** Each row through [read]; one that can't be read (a null or a value of the wrong kind) is left out. */
internal inline fun Cursor.eachRow(read: (Cursor) -> Unit) {
    while (moveToNext()) try { read(this) } catch (e: RuntimeException) {
        if (e is android.database.sqlite.SQLiteException) throw e // the database itself fails: for [safely]
    }
}
