package dev.milo.minimal.theme

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.milo.minimal.settings.UserPrefs
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeLibraryTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val themes get() = temporary.root.resolve("themes")
    private val bundled = object : ThemeSource {
        override fun files() = listOf(ThemeFile("paper.json") { theme("paper", "Bundled") })
    }
    private lateinit var registry: ThemeRegistry
    private lateinit var library: ThemeLibrary

    private fun theme(id: String, name: String) = """{"id": "$id", "name": "$name"}"""

    private fun libraryTest(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) {
        val io = UnconfinedTestDispatcher(testScheduler)
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(temporary.root, "settings.preferences_pb")
        }
        registry = ThemeRegistry(FolderThemeSource(themes), bundled, UserPrefs(store), backgroundScope, io)
        library = ThemeLibrary(themes, registry, io)
        body()
    }

    private fun files() = themes.list().orEmpty().sorted()

    private fun listed(id: String) = registry.themes.value.single { it.id == id }.let { it.name to it.source }

    @Test
    fun aValidThemeIsStoredUnderItsIdAndListed() = libraryTest {
        val text = theme("ink", "Ink")

        val result = library.import(text)

        assertEquals("Ink", (result as ThemeImport.Added).theme.name)
        assertEquals(listOf("ink.json"), files())
        assertEquals(text, themes.resolve("ink.json").readText())
        assertEquals("Ink" to ThemeInfo.Source.IMPORTED, listed("ink"))
    }

    @Test
    fun anInvalidOrTooLargeThemeWritesNothing() = libraryTest {
        val invalid = library.import("""{"id": "ink", "colors": {"text": "red"}}""")
        val pathAsId = library.import(theme("../ink", "Ink"))
        val large = library.import(theme("ink", "x".repeat(64 * 1024)))

        assertEquals(ThemeImport.Refused("colors.text: \"red\" is not #RRGGBB or #AARRGGBB"), invalid)
        assertTrue("$pathAsId", pathAsId is ThemeImport.Refused)
        assertEquals(ThemeImport.Refused("larger than 64 KB"), large)
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun aListedIdIsReplacedOnlyAfterConfirming() = libraryTest {
        library.import(theme("ink", "Old"))

        for (id in listOf("ink", "paper", "minimal")) {
            val before = files()
            val asked = library.import(theme(id, "New"))
            assertEquals("New", (asked as ThemeImport.NeedsConfirm).theme.name)
            assertEquals(before, files())
        }
        assertEquals("Old" to ThemeInfo.Source.IMPORTED, listed("ink"))

        for (id in listOf("ink", "paper", "minimal")) {
            assertTrue(library.import(theme(id, "New"), replace = true) is ThemeImport.Added)
            assertEquals("New" to ThemeInfo.Source.IMPORTED, listed(id))
        }
        assertEquals(listOf("ink.json", "minimal.json", "paper.json"), files())
    }

    @Test
    fun replacingAlsoDropsAFileOfAnotherNameWithTheId() = libraryTest {
        themes.mkdirs()
        themes.resolve("a.json").writeText(theme("ink", "Old"))

        library.import(theme("ink", "New"), replace = true)

        assertEquals("New" to ThemeInfo.Source.IMPORTED, listed("ink"))
        assertEquals(listOf("ink.json"), files())
    }

    @Test
    fun deletingRemovesEveryFileOfTheIdAndShowsTheBundledOne() = libraryTest {
        library.import(theme("ink", "Ink"))
        library.import(theme("paper", "Mine"), replace = true)
        themes.resolve("copy.json").writeText(theme("paper", "Copy"))

        library.delete("paper")

        assertEquals(listOf("ink.json"), files())
        assertEquals("Bundled" to ThemeInfo.Source.BUNDLED, listed("paper"))
    }

    @Test
    fun aThemeThatCannotBeSavedIsRefused() = libraryTest {
        themes.writeText("a file where the folder should be")

        val result = library.import(theme("ink", "Ink"))

        assertTrue("$result", result is ThemeImport.Refused)
        assertEquals(listOf("paper", "minimal"), registry.themes.value.map { it.id })
    }
}
