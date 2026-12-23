package dev.milo.minimal.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun folderHasItsJsonFiles() {
        folder.newFile("ink.json").writeText("ink")
        folder.newFile("notes.txt")
        folder.newFolder("old.json")

        val files = FolderThemeSource(folder.root).files()

        assertEquals(listOf("ink.json" to "ink"), files.map { it.name to it.read() })
    }

    @Test
    fun missingFolderIsEmpty() {
        assertEquals(emptyList<ThemeFile>(), FolderThemeSource(folder.root.resolve("themes")).files())
    }

    @Test
    fun assetsHaveTheBundledThemes() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val minimal = AssetThemeSource(context.assets).files().single { it.name == "minimal.json" }

        assertEquals(ParsedTheme.Valid(MinimalTheme.BuiltIn), ThemeParser.parse(minimal.read()))
    }
}
