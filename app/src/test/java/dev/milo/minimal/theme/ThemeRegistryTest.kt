package dev.milo.minimal.theme

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.milo.minimal.settings.ThemePrefs
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.settings.settingsStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeRegistryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeSource(vararg initial: ThemeFile) : ThemeSource {
        var files = initial.toList()
        override fun files() = files
    }

    private fun file(name: String, text: String) = ThemeFile(name) { text }

    private fun theme(id: String, name: String) = file("$id.json", """{"id": "$id", "name": "$name"}""")

    private fun TestScope.store(): DataStore<Preferences> =
        settingsStore(backgroundScope) { File(folder.root, "settings.preferences_pb") }

    private fun TestScope.registry(
        imported: ThemeSource = FakeSource(),
        bundled: ThemeSource = FakeSource(),
        prefs: UserPrefs = UserPrefs(store()),
    ) = ThemeRegistry(imported, bundled, prefs, backgroundScope, UnconfinedTestDispatcher(testScheduler))

    private fun ThemeRegistry.summary() = themes.value.map { Triple(it.id, it.name, it.source) }

    @Test
    fun startsWithTheBuiltInTheme() = runTest(UnconfinedTestDispatcher()) {
        val registry = registry(bundled = FakeSource(theme("paper", "Paper")))

        assertEquals(
            listOf(ThemeInfo("minimal", "Minimal", ThemeInfo.Source.BUILTIN, MinimalTheme.BuiltIn)),
            registry.themes.value,
        )
        assertEquals(MinimalTheme.BuiltIn, registry.active.value)
    }

    @Test
    fun aColorForTheWallpaperThemeStaysOffOtherThemes() = runTest(UnconfinedTestDispatcher()) {
        val prefs = UserPrefs(store())
        val bare = file("bare.json", """{"id": "bare", "backdrop": "wallpaper", "colors": {"text": "#FFFFFF"}}""")
        val registry = registry(bundled = FakeSource(bare, theme("ink", "Ink")), prefs = prefs)
        registry.reload()
        suspend fun textOf(id: String): String {
            prefs.setThemeId(id)
            return registry.active.first { it.id == id }.colors.text
        }

        prefs.setThemeTextColor("#FFB300")
        assertEquals("a color chosen before counts for all", listOf("#FFB300", "#FFB300"), listOf("bare", "ink").map { textOf(it) })

        prefs.setWallpaperTextColor("#000000")
        assertEquals(listOf("#000000", "#FFB300"), listOf("bare", "ink").map { textOf(it) })

        prefs.setWallpaperTextColor(null)
        assertEquals(listOf("#FFFFFF", "#FFB300"), listOf("bare", "ink").map { textOf(it) })
    }

    @Test
    fun importedBeatsBundledBeatsBuiltIn() = runTest(UnconfinedTestDispatcher()) {
        val imported = FakeSource(theme("minimal", "Imported"))
        val bundled = FakeSource(theme("minimal", "Bundled"))
        val registry = registry(imported, bundled)

        registry.reload()
        assertEquals(listOf(Triple("minimal", "Imported", ThemeInfo.Source.IMPORTED)), registry.summary())
        assertEquals("Imported", registry.active.first { it.name != "Minimal" }.name)

        imported.files = emptyList()
        registry.reload()
        assertEquals(listOf(Triple("minimal", "Bundled", ThemeInfo.Source.BUNDLED)), registry.summary())

        bundled.files = emptyList()
        registry.reload()
        assertEquals(listOf(Triple("minimal", "Minimal", ThemeInfo.Source.BUILTIN)), registry.summary())
    }

    @Test
    fun listsEachIdOnceAndTheFirstFileNameWins() = runTest(UnconfinedTestDispatcher()) {
        val registry = registry(
            imported = FakeSource(
                file("b.json", """{"id": "ink", "name": "Second"}"""),
                file("a.json", """{"id": "ink", "name": "First"}"""),
            ),
            bundled = FakeSource(theme("paper", "Paper")),
        )

        registry.reload()

        assertEquals(
            listOf(
                Triple("ink", "First", ThemeInfo.Source.IMPORTED),
                Triple("paper", "Paper", ThemeInfo.Source.BUNDLED),
                Triple("minimal", "Minimal", ThemeInfo.Source.BUILTIN),
            ),
            registry.summary(),
        )
    }

    @Test
    fun missingFieldsComeFromTheHardCodedTheme() = runTest(UnconfinedTestDispatcher()) {
        val registry = registry(
            imported = FakeSource(
                file("minimal.json", """{"id": "minimal", "icons": "mono"}"""),
                file("paper.json", """{"id": "paper"}"""),
            ),
        )

        registry.reload()

        assertEquals(ThemeIcons.NONE, registry.themes.value.single { it.id == "paper" }.theme.icons)
    }

    @Test
    fun brokenAndUnreadableFilesAreListedAndTheOthersLoad() = runTest(UnconfinedTestDispatcher()) {
        val imported = FakeSource(
            file("bad.json", """{"id": "bad", "colors": {"text": "#12"}}"""),
            ThemeFile("gone.json") { throw IOException("no such file") },
            theme("ink", "Ink"),
        )
        val registry = registry(imported, FakeSource(file("empty.json", "{}")))

        registry.reload()

        assertEquals(
            listOf(
                ThemeProblem("bad.json", "colors.text: \"#12\" is not #RRGGBB or #AARRGGBB"),
                ThemeProblem("gone.json", "cannot be read: no such file"),
                ThemeProblem("empty.json", "id is missing"),
            ),
            registry.problems.value,
        )
        assertEquals(listOf("ink", "minimal"), registry.themes.value.map { it.id })

        imported.files = emptyList()
        registry.reload()
        assertEquals(listOf(ThemeProblem("empty.json", "id is missing")), registry.problems.value)
    }

    @Test
    fun activeFollowsTheStoredIdAndReloads() = runTest(UnconfinedTestDispatcher()) {
        val prefs = UserPrefs(store())
        val imported = FakeSource(theme("ink", "Ink"), theme("minimal", "My minimal"))
        val registry = registry(imported, FakeSource(theme("paper", "Paper")), prefs)
        registry.reload()

        prefs.setThemeId("ink")
        assertEquals("Ink", registry.active.first { it.id == "ink" }.name)

        prefs.setThemeId("paper")
        assertEquals("Paper", registry.active.first { it.id == "paper" }.name)

        prefs.setThemeId("ink")
        registry.active.first { it.id == "ink" }
        imported.files = listOf(theme("minimal", "My minimal"))
        registry.reload()
        assertEquals("My minimal", registry.active.first { it.id == "minimal" }.name)
    }

    @Test
    fun overridesGoOnTopOfTheActiveTheme() = runTest(UnconfinedTestDispatcher()) {
        val prefs = UserPrefs(store())
        val registry = registry(prefs = prefs)
        val base = MinimalTheme.BuiltIn

        prefs.setThemeFontScale(1.5f)
        prefs.setThemeTextColor("#80FF0000")
        val active = registry.active.first { it.font != base.font && it.colors != base.colors }

        assertEquals(
            base.copy(
                colors = base.colors.copy(text = "#80FF0000"),
                font = base.font.copy(labelSp = 30f, headerSp = 36f, clockSp = 96f, dateSp = 27f),
            ),
            active,
        )
        assertEquals(base, registry.themes.value.single().theme)

        prefs.setThemeFontScale(1f)
        prefs.setThemeTextColor(null)
        assertEquals(base, registry.active.first { it == base })
    }

    @Test
    fun settingsAreStoredUnderTheirKeys() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val prefs = UserPrefs(store)
        assertEquals(ThemePrefs(id = null, fontScale = 1f, textColor = null), prefs.theme.first())

        prefs.setThemeId("ink")
        prefs.setThemeFontScale(1.25f)
        prefs.setThemeTextColor("#123456")

        assertEquals(
            mapOf("theme_id" to "ink", "theme_font_scale" to 1.25f, "theme_text_color" to "#123456"),
            store.data.first().asMap().mapKeys { it.key.name },
        )

        store.edit {
            it[stringPreferencesKey("theme_id")] = "paper"
            it[floatPreferencesKey("theme_font_scale")] = 0.75f
            it[stringPreferencesKey("theme_text_color")] = "#654321"
        }
        assertEquals(ThemePrefs("paper", 0.75f, "#654321"), prefs.theme.first())
    }

    @Test
    fun badOverridesAreNotStored() = runTest(UnconfinedTestDispatcher()) {
        val prefs = UserPrefs(store())

        prefs.setThemeFontScale(9f)
        assertEquals(2f, prefs.theme.first().fontScale)
        prefs.setThemeFontScale(0.1f)
        assertEquals(0.5f, prefs.theme.first().fontScale)

        val errors = listOf(
            runCatching { prefs.setThemeFontScale(Float.NaN) },
            runCatching { prefs.setThemeTextColor("red") },
        ).map { it.exceptionOrNull() }
        assertTrue(errors.toString(), errors.all { it is IllegalArgumentException })
        assertEquals(ThemePrefs(id = null, fontScale = 0.5f, textColor = null), prefs.theme.first())
    }

    @Test
    fun alignmentOverrideIsStoredAndGoesOnTopOfTheTheme() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val prefs = UserPrefs(store)
        val registry = registry(prefs = prefs)
        val key = stringPreferencesKey("theme_alignment")

        prefs.setThemeAlignment(ThemeAlignment.END)
        assertEquals(ThemeAlignment.END, registry.active.first { it != MinimalTheme.BuiltIn }.alignment)
        assertEquals("end", store.data.first()[key])

        prefs.setThemeAlignment(null)
        assertEquals(MinimalTheme.BuiltIn, registry.active.first { it == MinimalTheme.BuiltIn })
        assertEquals(null, store.data.first()[key])

        store.edit { it[key] = "sideways" }
        assertEquals(null, prefs.theme.first().alignment)
    }
}
