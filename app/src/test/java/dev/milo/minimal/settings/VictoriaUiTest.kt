package dev.milo.minimal.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.milo.minimal.drawer.waitForNoText
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.tap
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.victoria.VictoriaResult
import dev.milo.minimal.victoria.convertVictoriaExport
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val EXPORT =
    """{"format":1,"app":"Victoria Launcher","values":{"favorites":{"type":"string","value":"a\nb"}}}"""
private const val SAVED = "Victoria file saved"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VictoriaUiTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var settings: SettingsFixture

    @Before
    fun showThemes() {
        settings = SettingsFixture(folder)
        compose.setContent {
            MinimalThemeProvider(settings.registry) {
                SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = true, onClose = {})
            }
        }
    }

    private fun pick(export: String) = settings.viewModel.makeVictoriaFile { export.byteInputStream() }

    private fun waitForPart(part: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(part, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun startedPicker() = shadowOf(compose.activity).nextStartedActivityForResult.intent

    private fun tapSave(): Intent {
        pick(EXPORT)
        compose.tap("Save")
        return startedPicker()
    }

    private fun expected(theme: MinimalTheme) =
        (convertVictoriaExport(EXPORT, theme) as VictoriaResult.Converted).text.encodeToByteArray()

    @Test
    fun theButtonAsksForTheExport() {
        compose.scrollSettingsTo(hasText("Make Victoria file"))
        compose.tap("Make Victoria file")

        assertEquals(Intent.ACTION_OPEN_DOCUMENT, startedPicker().action)
    }

    @Test
    fun theSavedFileIsTheConvertedExportAndTheRestIsListed() {
        runBlocking { settings.prefs.setThemeTextColor("#FF8800") }
        compose.waitUntil(10_000) { settings.registry.active.value.colors.text == "#FF8800" }
        val active = settings.registry.active.value

        pick(EXPORT)
        waitForPart("Theme “Minimal” goes into a copy of your export.")
        compose.tap("Save")
        val create = startedPicker()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, create.action)
        assertEquals("victoria-minimal.json", create.getStringExtra(Intent.EXTRA_TITLE))

        val written = ByteArrayOutputStream()
        settings.viewModel.saveVictoriaFile { written }

        compose.waitForText(SAVED)
        assertArrayEquals(expected(active), written.toByteArray())
        waitForPart("In Victoria: Settings, Import settings.")
        waitForPart("raise Home dim")
        waitForPart("Accent color")
    }

    @Test
    fun aFileFromAnotherAppIsRefused() {
        pick(EXPORT.replace("Victoria Launcher", "Other"))

        compose.waitForText("Victoria file not made")
        compose.waitForText("app is not \"Victoria Launcher\"")
        compose.waitForNoText("Save")
        assertEquals(null, shadowOf(compose.activity).nextStartedActivityForResult)
    }

    @Test
    fun aCancelledSaveShowsNoSuccess() {
        val create = tapSave()

        shadowOf(compose.activity).receiveResult(create, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()

        compose.waitForNoText(SAVED)
    }

    @Test
    fun aFailedWriteShowsWhyAndNoSuccess() {
        tapSave()

        settings.viewModel.saveVictoriaFile { throw IOException("disk full") }

        compose.waitForText("Victoria file not saved")
        compose.waitForText("cannot be written: disk full")
        compose.waitForNoText(SAVED)
    }

    @Test
    fun aSaveWithNothingToWriteSaysSo() {
        settings.viewModel.saveVictoriaFile { ByteArrayOutputStream() }

        compose.waitForText("Victoria file not saved")
        compose.waitForNoText(SAVED)
    }
}
