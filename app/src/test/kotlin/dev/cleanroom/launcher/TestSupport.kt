package dev.cleanroom.launcher

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.text.LabelNormalizer
import dev.cleanroom.launcher.text.Transliterator

/** Tiny stand-in for ICU: only what the tests need. */
val fakeTranslit = Transliterator { s ->
    val m = mapOf('Я' to "Ya", 'н' to "n", 'д' to "d", 'е' to "e", 'к' to "k", 'с' to "s", 'я' to "ya")
    s.map { m[it] ?: it.toString() }.joinToString("")
}
val normalizer = LabelNormalizer(fakeTranslit)

fun entry(
    label: String,
    comp: String = "pkg.${label.filter { it.isLetterOrDigit() }.lowercase()}/.Main",
    work: Boolean = false,
    installed: Long = 0,
    serial: Long = if (work) 10 else 0,
) = AppEntry(
    EntryKey(comp, serial), comp.substringBefore('/'), label, work, installed,
    dimmed = false, canUninstall = true, norm = normalizer.normalize(label),
)
