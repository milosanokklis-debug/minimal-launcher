package dev.milo.minimal.settings

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.drawer.waitForNoText
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.HomeLayout
import dev.milo.minimal.home.WidgetItem
import dev.milo.minimal.home.pressHome
import dev.milo.minimal.home.tap
import dev.milo.minimal.theme.MinimalThemeProvider
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class BackupUiTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val file = Uri.parse("content://files/minimal-backup.json")
    private val question = "Restore backup?"
    private lateinit var settings: SettingsFixture

    @Before
    fun showSettings() {
        settings = SettingsFixture(folder)
        compose.setContent {
            MinimalThemeProvider(settings.registry) {
                SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = false, onClose = {})
            }
        }
    }

    private fun tapInList(text: String) {
        compose.scrollSettingsTo(hasText(text))
        compose.tap(text)
    }

    private fun backup(prefs: String = """{"theme_font_scale":1.5}""", items: String = "") =
        """{"backupVersion":1,"app":"dev.milo.minimal","prefs":$prefs,""" +
            """"homeLayout":{"layoutVersion":1,"items":[$items]},"themes":[]}"""

    private fun pick(text: String) = settings.viewModel.restoreBackup { text.byteInputStream() }

    private fun stored() = runBlocking { settings.data.data.first() }.asMap().mapKeys { it.key.name }

    @Test
    fun aRestoreAsksFirstAndCancelChangesNothing() {
        runBlocking { settings.prefs.setThemeId("minimal") }
        val before = stored()

        pick(backup())
        compose.waitForText(question)
        compose.waitForText(
            "This replaces your settings and home screen. Themes in the backup are added; " +
                "one with the same id as yours replaces it.",
        )
        assertEquals(before, stored())

        compose.tap("Cancel")
        compose.waitForNoText(question)
        assertEquals(before, stored())
    }

    @Test
    fun homeClosesTheQuestionWithoutARestore() {
        pick(backup())
        compose.waitForText(question)

        compose.pressHome()

        compose.waitForNoText(question)
        assertEquals(emptyMap<String, Any>(), stored())
    }

    @Test
    fun aRestoreSaysHowManyWidgetsWereLeftOut() {
        val clock = AppKey("clock", "Digital", 0)
        val kept = settings.widgets.allocate().also { settings.widgets.bindIfAllowed(it, clock) }
        val items = listOf(kept, 8, 9)
            .joinToString { """{"type":"widget","id":$it,"provider":"$clock","heightDp":100}""" }

        pick(backup(items = items))
        compose.waitForText(question)
        compose.tap("Restore")

        compose.waitForText("Widgets left out because this phone no longer has them: 2")
        assertEquals(1.5f, stored()["theme_font_scale"])
        assertEquals(
            HomeLayout(listOf(WidgetItem(kept, clock.toString(), 100))),
            runBlocking { settings.home.layout.first() },
        )
        compose.tap("Done")
        compose.waitForNoText("Backup restored")
    }

    @Test
    fun aRestoreWithEveryWidgetSaysSo() {
        pick(backup())
        compose.waitForText(question)
        compose.tap("Restore")

        compose.waitForText("Your settings, home screen and themes are back.")
    }

    @Test
    fun aRefusedBackupShowsTheReason() {
        pick(backup(prefs = """{"theme_font_scale":9}"""))
        compose.waitForText(question)
        compose.tap("Restore")
        compose.waitForText("prefs: theme_font_scale has a bad value")
        compose.waitForText("Backup not restored")
        assertEquals(emptyMap<String, Any>(), stored())
        compose.tap("Done")

        settings.viewModel.restoreBackup { throw SecurityException("no access") }
        compose.waitForText("cannot be read: no access")
        compose.tap("Done")

        settings.viewModel.restoreBackup { ByteArray(4 * 1024 * 1024 + 1).inputStream() }
        compose.waitForText("larger than 4096 KB")
    }

    @Test
    fun aFailedExportShowsTheReason() {
        settings.viewModel.exportBackup {
            object : OutputStream() {
                override fun write(byte: Int) = throw IOException("disk full")
            }
        }
        compose.waitForText("cannot be written: disk full")
        compose.waitForText("Backup not saved")
        compose.tap("Done")

        settings.viewModel.exportBackup { null }
        compose.waitForText("cannot be written")
    }

    @Test
    fun theExportButtonWritesTheBackupToThePickedFile() {
        runBlocking { settings.prefs.setThemeFontScale(1.5f) }
        val written = ByteArrayOutputStream()
        shadowOf(compose.activity.contentResolver).registerOutputStream(file, written)

        tapInList("Export backup")
        val asked = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, asked.action)
        assertEquals("application/json", asked.type)
        assertEquals("minimal-backup.json", asked.getStringExtra(Intent.EXTRA_TITLE))
        shadowOf(compose.activity).receiveResult(asked, RESULT_OK, Intent().setData(file))

        compose.waitUntil(10_000) {
            compose.waitForIdle()
            written.toString() == backup()
        }
    }

    @Test
    fun aFilePickedWhileTheListGrewIsNotLost() {
        shadowOf(compose.activity.contentResolver).registerInputStream(file, backup().byteInputStream())
        tapInList("Restore backup")
        val asked = shadowOf(compose.activity).nextStartedActivityForResult.intent

        settings.viewModel.importTheme { """{"id": "ink", "name": "Ink"}""".byteInputStream() }
        compose.scrollSettingsTo(hasText("Ink"))
        shadowOf(compose.activity).receiveResult(asked, RESULT_OK, Intent().setData(file))

        compose.waitForText(question)
    }

    @Test
    fun theRestoreButtonReadsThePickedFile() {
        shadowOf(compose.activity.contentResolver).registerInputStream(file, backup().byteInputStream())

        tapInList("Restore backup")
        val asked = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, asked.action)
        assertEquals("*/*", asked.type)
        shadowOf(compose.activity).receiveResult(asked, RESULT_OK, Intent().setData(file))

        compose.waitForText(question)
    }

    @Test
    fun aPhoneWithoutAFileAppSaysSo() {
        shadowOf(compose.activity.application).checkActivities(true)

        for (button in listOf("Import theme", "Export backup", "Restore backup")) {
            tapInList(button)
            compose.waitForText("This phone has no app to pick files with.")
            compose.tap("Done")
            compose.waitForNoText("No file app")
        }
        assertTrue(stored().isEmpty())
    }
}
