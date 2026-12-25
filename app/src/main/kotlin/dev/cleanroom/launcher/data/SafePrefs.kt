package dev.cleanroom.launcher.data

import android.content.SharedPreferences

/*
 * Task 011 B4: a stored value of the wrong kind (damage, a hand edit, a later build) reads as that one value's default; the
 * others stay. (A file that is damaged as a whole reads as empty, which the platform sees to.)
 */
fun SharedPreferences.boolOr(k: String, d: Boolean): Boolean = try { getBoolean(k, d) } catch (e: ClassCastException) { d }
fun SharedPreferences.intOr(k: String, d: Int): Int = try { getInt(k, d) } catch (e: ClassCastException) { d }
fun SharedPreferences.longOr(k: String, d: Long): Long = try { getLong(k, d) } catch (e: ClassCastException) { d }
fun SharedPreferences.stringOr(k: String, d: String?): String? = try { getString(k, d) } catch (e: ClassCastException) { d }
fun SharedPreferences.stringsOr(k: String): Set<String> = try { getStringSet(k, null) ?: emptySet() } catch (e: ClassCastException) { emptySet() }

/** A place on the globe; not a number and infinities are not. */
fun validPlace(lat: Double, lon: Double) = lat in -90.0..90.0 && lon in -180.0..180.0
