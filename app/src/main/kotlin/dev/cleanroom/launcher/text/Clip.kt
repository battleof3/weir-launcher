package dev.cleanroom.launcher.text

/**
 * Task 011 B4: texts from outside (labels, notifications, calendars, contacts) are cut to a length that can be laid out and
 * normalized at once, however long they come. Never splits a surrogate pair; only the kept part is copied.
 */
object Clip {
    const val LABEL = 200
    const val TITLE = 500
    const val TEXT = 2000
    const val LONG_TEXT = 5000

    fun of(s: CharSequence, max: Int): String {
        if (s.length <= max) return s.toString()
        val end = if (Character.isHighSurrogate(s[max - 1])) max - 1 else max
        return s.subSequence(0, end).toString()
    }
}

fun CharSequence.clipped(max: Int): String = Clip.of(this, max)
