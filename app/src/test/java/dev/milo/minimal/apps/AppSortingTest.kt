package dev.milo.minimal.apps

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSortingTest {
    private fun app(label: String, customLabel: String? = null, packageName: String = label) =
        AppEntry(AppKey(packageName, "Main", 0), label, customLabel, hidden = false, isWorkProfile = false)

    private fun names(apps: List<AppEntry>) = apps.map { it.displayName }

    @Test
    fun sortsByTheLocaleNotByCodePoint() {
        val sorted = listOf("Zoo", "éclair", "apple", "Ecke").map { app(it) }.sortedByName(Locale.US)

        assertEquals(listOf("apple", "Ecke", "éclair", "Zoo"), names(sorted))
    }

    @Test
    fun sortsByTheCustomLabelAndBreaksTiesByKey() {
        val apps = listOf(app("Zoo", customLabel = "Ant"), app("Bee", packageName = "b"), app("Bee", packageName = "a"))

        val sorted = apps.sortedByName(Locale.US)

        assertEquals(listOf("Zoo", "a", "b"), sorted.map { it.key.packageName })
    }

    @Test
    fun letterIsTheUnaccentedInitialOrHash() {
        val letters = listOf("éclair", "  zoo", "ängel", "Ωmega", "1Password", "🎵 Music", "+1", "", "   ")
            .map { letterOf(it, Locale.US) }

        assertEquals(listOf("E", "Z", "A", "Ω", "#", "#", "#", "#", "#"), letters)
    }

    @Test
    fun groupsByLetterWithHashFirst() {
        val sorted = listOf("éclair", "Ecke", "Zoo", "1Password", "🎵 Music", "apple")
            .map { app(it) }
            .sortedByName(Locale.US)

        val groups = groupByLetter(sorted, Locale.US)

        assertEquals(listOf("#", "A", "E", "Z"), groups.keys.toList())
        assertEquals(listOf("Ecke", "éclair"), names(groups.getValue("E")))
        assertEquals(names(sorted).filter { it in setOf("1Password", "🎵 Music") }, names(groups.getValue("#")))
    }

    @Test
    fun theFullIndexHasHashAndEveryLetterInOrder() {
        val index = fullIndex(setOf("E", "Ω"), Locale.US)

        assertEquals("#ABCDEFGHIJKLMNOPQRSTUVWXYZΩ", index.joinToString(""))
    }
}
