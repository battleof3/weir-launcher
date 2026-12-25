package dev.cleanroom.launcher.data

/**
 * Task 011 C3: the device's last rounded location, the one stored copy of it (settings "device_place"), used by the weather
 * requests and by sunrise and sunset. "latitude;longitude".
 */
object DevicePlace {
    fun encode(p: Pair<Double, Double>): String = "${p.first};${p.second}"

    /** Null for anything that is not two numbers in range. */
    fun decode(s: String?): Pair<Double, Double>? {
        val p = s?.split(';') ?: return null
        if (p.size != 2) return null
        return of(p[0].toDoubleOrNull() ?: return null, p[1].toDoubleOrNull() ?: return null)
    }

    /** The pair when both are numbers in range (not NaN, not infinite). */
    fun of(lat: Double, lon: Double): Pair<Double, Double>? = if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
}
