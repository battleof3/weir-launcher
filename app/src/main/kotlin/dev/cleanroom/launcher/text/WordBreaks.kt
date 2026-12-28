package dev.cleanroom.launcher.text

import java.text.BreakIterator

/** Where a line of text may end. A text view also breaks a word that is longer than its line, in the middle. */
object WordBreaks {
    /** Whether a line that ends before [at] cuts a word in two. A script without spaces has its own places to break. */
    fun insideWord(text: CharSequence, at: Int): Boolean {
        if (at <= 0 || at >= text.length) return false
        return !BreakIterator.getLineInstance().apply { setText(text.toString()) }.isBoundary(at)
    }
}
