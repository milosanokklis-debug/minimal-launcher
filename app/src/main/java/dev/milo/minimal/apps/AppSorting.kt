package dev.milo.minimal.apps

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

private const val OTHER = "#"

/** A-Z by display name as [locale] orders it; apps with the same name keep a stable order by key. */
fun List<AppEntry>.sortedByName(locale: Locale): List<AppEntry> {
    val collator = Collator.getInstance(locale)
    return sortedWith(
        Comparator<AppEntry> { a, b -> collator.compare(a.displayName, b.displayName) }
            .thenBy { it.key.toString() },
    )
}

/** The index letter of [name]: its first letter without accents for A-Z, `#` when it does not start with a letter. */
fun letterOf(name: String, locale: Locale): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return OTHER
    val first = trimmed.codePointAt(0)
    val initial = String(Character.toChars(first))
    val base = Normalizer.normalize(initial, Normalizer.Form.NFD).first().uppercaseChar()
    return when {
        base in 'A'..'Z' -> base.toString()
        Character.isLetter(first) -> initial.uppercase(locale)
        else -> OTHER
    }
}

/** [apps] by index letter, `#` first and then the letters in [locale] order; each group keeps the order of [apps]. */
fun groupByLetter(apps: List<AppEntry>, locale: Locale): Map<String, List<AppEntry>> {
    val collator = Collator.getInstance(locale)
    return apps.groupBy { letterOf(it.displayName, locale) }.toSortedMap(
        compareBy<String> { it != OTHER }
            .thenComparator { a, b -> collator.compare(a, b) }
            // Letters the collator ranks as equal must not merge into one group.
            .thenBy { it },
    )
}
