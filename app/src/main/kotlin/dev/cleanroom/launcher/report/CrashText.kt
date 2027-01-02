package dev.cleanroom.launcher.report

/** A stored crash: when it was, and its lines as a report shows them. */
class Crash(val at: Long, val lines: List<String>)

/**
 * Task 035 D: what is kept of a crash, and how. An error's message can hold a name, a text or an address, so none is ever taken: only the names of
 * the types and the places in the code. The first line names the form and the time, the last one says that all of it was written.
 */
object CrashText {
    const val MAX_BYTES = 8 * 1024
    const val MAX_CAUSES = 4
    const val MAX_PLACES = 20
    const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
    private const val HEAD = "weir-crash 1 "
    private const val END = "end"
    private const val MAX_NAME = 200

    /** [date], [version]: as the report shows them. */
    fun make(error: Throwable, at: Long, date: String, version: String, main: Boolean): String {
        val blocks = ArrayList<MutableList<String>>()
        val seen = ArrayList<Throwable>()
        var e: Throwable? = error
        while (e != null && blocks.size <= MAX_CAUSES && seen.none { it === e }) {
            seen += e
            val block = mutableListOf((if (blocks.isEmpty()) "" else "Caused by: ") + clean(e.javaClass.name))
            for (p in e.stackTrace.take(MAX_PLACES)) block += "  at ${clean(p.className)}.${clean(p.methodName)}(${file(p)})"
            blocks += block
            e = e.cause
        }
        val head = "$HEAD$at\n${clean(date, " ")}, Weir ${clean(version, " ()")}, ${if (main) "main thread" else "another thread"}\n"
        fun size() = head.length + END.length + 1 + blocks.sumOf { b -> b.sumOf { it.length + 1 } } // ASCII only: a character is a byte
        while (size() > MAX_BYTES && blocks.size > 1) blocks.removeAt(blocks.lastIndex)
        while (size() > MAX_BYTES && blocks[0].size > 1) blocks[0].removeAt(blocks[0].lastIndex)
        return head + blocks.joinToString("") { b -> b.joinToString("") { "$it\n" } } + END + "\n"
    }

    private fun file(p: StackTraceElement): String {
        val f = p.fileName ?: return if (p.isNativeMethod) "native" else "unknown"
        return clean(f) + if (p.lineNumber >= 0) ":${p.lineNumber}" else ""
    }

    /** Letters, digits and the signs of names in code; anything else becomes "?". */
    private fun clean(s: String, also: String = ""): String = buildString {
        for (c in s.take(MAX_NAME)) append(if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".$-_<>" || c in also) c else '?')
    }

    /** The crash in [text], or null where the file wasn't written to its end. */
    fun read(text: String): Crash? {
        if (text.length > MAX_BYTES || !text.endsWith("\n$END\n") || !text.startsWith(HEAD)) return null
        val lines = text.trimEnd('\n').split('\n')
        val at = lines[0].removePrefix(HEAD).toLongOrNull() ?: return null
        return if (lines.size < 4) null else Crash(at, lines.subList(1, lines.size - 1))
    }
}
