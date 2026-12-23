package dev.milo.minimal.settings

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dev.milo.minimal.drawer.waitForNoText
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.pressHome
import dev.milo.minimal.home.tap
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.ThemeInfo
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeImportUiTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var settings: SettingsFixture
    private val ink get() = settings.themesFolder.resolve("ink.json")

    private fun theme(name: String) = """{"id": "ink", "name": "$name"}"""

    @Before
    fun showThemes() {
        settings = SettingsFixture(folder)
        compose.setContent {
            MinimalThemeProvider(settings.registry) {
                SettingsScreen(settings.viewModel, compose.activity, startAtThemes = true, onClose = {})
            }
        }
    }

    private fun pick(text: String) = settings.viewModel.importTheme { text.byteInputStream() }

    private fun import(name: String) {
        pick(theme(name))
        waitForTheme(name)
    }

    private fun waitForTheme(name: String) {
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            settings.registry.themes.value.any { it.name == name }
        }
        compose.onNodeWithTag(SETTINGS_TAG).performScrollToNode(hasText(name))
    }

    @Test
    fun theButtonOpensTheFilePickerForAnyFile() {
        compose.tap("Import theme")

        val started = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, started.action)
        assertEquals("*/*", started.type)
        assertArrayEquals(arrayOf("*/*"), started.getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
    }

    @Test
    fun anInvalidFileShowsTheReason() {
        pick("""{"id": "ink", "colors": {"text": "red"}}""")

        compose.waitForText("colors.text: \"red\" is not #RRGGBB or #AARRGGBB")
        assertFalse(ink.exists())

        compose.tap("Done")
        compose.waitForNoText("Theme not imported")
    }

    @Test
    fun aFileThatIsTooLargeOrUnreadableShowsTheReason() {
        settings.viewModel.importTheme { endless() }
        compose.waitForText("larger than 64 KB")

        settings.viewModel.importTheme { throw SecurityException("no access") }
        compose.waitForText("cannot be read: no access")

        settings.viewModel.importTheme { null }
        compose.waitForText("cannot be read")
    }

    @Test
    fun aListedIdIsReplacedOnlyAfterYes() {
        import("Old")

        pick(theme("New"))
        compose.waitForText("Replace theme?")
        assertEquals(theme("Old"), ink.readText())
        compose.tap("Cancel")
        compose.waitForNoText("Replace theme?")
        assertEquals(theme("Old"), ink.readText())

        pick(theme("New"))
        compose.tap("Replace")
        waitForTheme("New")
        assertEquals(theme("New"), ink.readText())
    }

    @Test
    fun onlyAnImportedThemeCanBeDeletedAndItAsksFirst() {
        import("Ink")
        compose.onNodeWithContentDescription("Delete Minimal").assertDoesNotExist()

        compose.onNodeWithTag(SETTINGS_TAG).performScrollToNode(hasText("Delete"))
        compose.onNodeWithContentDescription("Delete Ink").performClick()
        compose.waitForText("Delete theme?")
        compose.tap("Cancel")
        compose.waitForNoText("Delete theme?")
        assertTrue(ink.exists())

        compose.onNodeWithContentDescription("Delete Ink").performClick()
        compose.waitForText("Delete theme?")
        compose.tap("Delete it")
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            settings.registry.themes.value.all { it.source == ThemeInfo.Source.BUILTIN }
        }
        assertFalse(ink.exists())
    }

    @Test
    fun homeClosesAnOpenQuestion() {
        import("Old")
        pick(theme("New"))
        compose.waitForText("Replace theme?")

        compose.pressHome()

        compose.waitForNoText("Replace theme?")
        assertEquals(theme("Old"), ink.readText())
    }

    private fun endless() = object : InputStream() {
        override fun read() = 'x'.code
    }
}
