package dev.cleanroom.launcher.theme

import java.lang.reflect.Modifier
import java.security.MessageDigest

/** Every value of a resolved theme, down to the plain ones, as text: two themes that draw the same have the same. */
object ThemeValues {
    fun digest(t: Theme): String {
        return MessageDigest.getInstance("SHA-256").digest(text(t).toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }

    fun text(t: Theme) = StringBuilder().also { write(t, it, 0) }.toString()

    private fun write(v: Any?, out: StringBuilder, depth: Int) {
        check(depth < 40) { "too deep" }
        when (v) {
            null, is Number, is Boolean, is Char, is String, is Enum<*> -> out.append(v).append(';')
            is IntArray -> out.append(v.joinToString()).append(';')
            is FloatArray -> out.append(v.joinToString()).append(';')
            is Array<*> -> v.forEach { write(it, out, depth + 1) }
            is Collection<*> -> v.forEach { write(it, out, depth + 1) }
            is Map<*, *> -> v.entries.sortedBy { it.key.toString() }.forEach { write(it.key, out, depth + 1); write(it.value, out, depth + 1) }
            is Function<*>, is Lazy<*> -> out.append("fun;") // code, and what is worked out from the other values
            else -> if (!v.javaClass.name.startsWith("dev.cleanroom")) out.append(v.javaClass.name).append(';') else {
                out.append(v.javaClass.simpleName).append('(')
                var c: Class<*>? = v.javaClass
                while (c != null && c != Any::class.java) {
                    for (f in c.declaredFields.sortedBy { it.name }) if (!Modifier.isStatic(f.modifiers) && !f.isSynthetic) { f.isAccessible = true; out.append(f.name).append('='); write(f.get(v), out, depth + 1) }
                    c = c.superclass
                }
                out.append(')')
            }
        }
    }
}
