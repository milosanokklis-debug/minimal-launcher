package dev.milo.minimal.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.saveName
import dev.milo.minimal.home.tap
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsOptionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val notes = sourceApp("Notes")
    private val base = MinimalTheme.BuiltIn
    private val source = FakeSource(mail, notes)
    private lateinit var settings: SettingsFixture

    @Before
    fun showSettings() {
        settings = SettingsFixture(folder, source = source)
        compose.setContent {
            MinimalThemeProvider(settings.registry) {
                SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = false, onClose = {})
            }
        }
    }

    private fun choose(description: String) {
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun waitForTheme(done: (MinimalTheme) -> Boolean) = compose.waitUntil(10_000) {
        compose.waitForIdle()
        done(settings.registry.active.value)
    }

    private fun waitForSelected(description: String) = compose.waitUntil(10_000) {
        compose.waitForIdle()
        compose.onAllNodes(hasContentDescription(description) and isSelected()).fetchSemanticsNodes().isNotEmpty()
    }

    private fun storedNames() = runBlocking { settings.data.data.first() }.asMap().keys.map { it.name }.toSet()

    private fun waitForStored(vararg names: String) = compose.waitUntil(10_000) {
        compose.waitForIdle()
        storedNames() == names.toSet()
    }

    private fun stored(name: String) = runBlocking { settings.data.data.first() }[stringPreferencesKey(name)]

    @Test
    fun theLookStartsWithTheBackgroundWhichIsPhoneWallpaperUntilChosen() {
        waitForSelected("Background: Phone wallpaper")
        val top = compose.onNodeWithText("Background").fetchSemanticsNode().positionInRoot.y
        assertTrue(top < compose.onNodeWithText("Font size").fetchSemanticsNode().positionInRoot.y)

        choose("Background: Theme colour")
        waitForSelected("Background: Theme colour")
        assertEquals("theme", stored("background"))

        settings.viewModel.pickTheme("other")
        waitForStored("background", "theme_id")
        waitForSelected("Background: Theme colour")

        choose("Background: Phone wallpaper")
        waitForSelected("Background: Phone wallpaper")
        assertEquals("wallpaper", stored("background"))
    }

    @Test
    fun aFontIsPickedFromAListAndTheThemesOwnComesBack() {
        choose("Font: Theme default")
        for (name in listOf("Phone serif", "Figtree")) compose.waitForText(name)
        compose.tap("Figtree")
        waitForTheme { it.font == base.font.copy(family = "figtree") }
        waitForStored("theme_font")
        assertEquals("figtree", stored("theme_font"))

        choose("Font: Figtree")
        compose.tap("Phone serif")
        waitForTheme { it.font.family == "serif" }

        choose("Font: Phone serif")
        compose.onNode(hasText("Theme default") and hasAnyAncestor(isDialog())).performClick()
        waitForTheme { it == base }
        waitForStored()
    }

    @Test
    fun theLicencesOfTheFontsCanBeRead() {
        val show = hasText("Show font licences")
        compose.scrollSettingsTo(show)
        compose.onNode(show).performClick()
        compose.waitForText("Done")
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            compose.onAllNodes(hasText("Copyright", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.tap("Done")
    }

    @Test
    fun theLicencesStayOpenWhenTheListAboveThemGrows() {
        val show = hasText("Show font licences")
        compose.scrollSettingsTo(show)
        compose.onNode(show).performClick()
        compose.waitForText("Done")

        val many = (1..40).map { sourceApp("App $it") }
        source.installed = many
        runBlocking { many.forEach { settings.prefs.setHidden(it.key, true) } }
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            settings.viewModel.hiddenApps.value.size == many.size
        }
        compose.waitForIdle()

        compose.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    fun fontSizeGoesInStepsUpToItsLimits() {
        choose("Larger font")
        waitForTheme { it.font.labelSp == base.font.labelSp * 1.1f }
        compose.waitForText("110 %")
        waitForStored("theme_font_scale")

        choose("Smaller font")
        waitForTheme { it.font == base.font }

        settings.viewModel.setFontScale(2f)
        compose.waitForText("200 %")
        compose.onNodeWithContentDescription("Larger font").assertIsNotEnabled()
        settings.viewModel.setFontScale(0.5f)
        compose.waitForText("50 %")
        compose.onNodeWithContentDescription("Smaller font").assertIsNotEnabled()

        choose("Font size: Theme default")
        waitForTheme { it.font == base.font }
        waitForStored()
    }

    @Test
    fun textColorComesFromASwatchOrTheField() {
        choose("Text color: Amber")
        waitForTheme { it.colors.text == "#FFB300" }
        waitForSelected("Text color: Amber")
        waitForStored("theme_text_color")

        choose("Text color: Other")
        compose.saveName("#12ab34")
        waitForTheme { it.colors.text == "#12ab34" }
        waitForSelected("Text color: Other")

        choose("Text color: Theme default")
        waitForTheme { it == base }
        waitForStored()
    }

    @Test
    fun aTextThatIsNotAColorIsRefused() {
        for (text in listOf("red", "#12", "#00112233")) {
            choose("Text color: Other")
            compose.saveName(text)
            compose.waitForText("“$text” is not a color like #FF8800")
            compose.tap("Done")
        }

        assertEquals(base, settings.registry.active.value)
        assertEquals(emptySet<String>(), storedNames())
    }

    @Test
    fun theSwipeOpensTheCameraUntilAnotherAppIsChosen() {
        fun waitForSwipeApp(name: String) = compose.scrollSettingsTo(hasContentDescription("Swipe right opens: $name"))
        runBlocking { settings.prefs.setHidden(notes.key, true) }
        waitForSwipeApp("Camera")

        choose("Swipe right opens: Camera")
        compose.waitForText("Notes")
        compose.tap("Notes")
        waitForSwipeApp("Notes")
        assertEquals(notes.key.toString(), stored("swipe_app"))

        source.installed = listOf(mail)
        waitForSwipeApp("App not installed")

        choose("Swipe right opens: App not installed")
        compose.tap("Camera (default)")
        waitForSwipeApp("Camera")
        waitForStored("hidden_apps")
    }

    @Test
    fun theSwipesDownAndUpOpenNoAppUntilOneIsChosenAndAgainOnceCleared() {
        fun waitForRow(text: String) = compose.scrollSettingsTo(hasContentDescription(text))
        val note = "Starting at the top of the screen: still notifications"
        for ((row, default, name) in listOf(
            Triple("Swipe down opens", "Notifications", "swipe_down_app"),
            Triple("Swipe up opens", "Nothing", "swipe_up_app"),
        )) {
            waitForRow("$row: $default")
            compose.onNodeWithText(note).assertDoesNotExist()

            choose("$row: $default")
            compose.tap("Notes")
            waitForRow("$row: Notes")
            assertEquals(notes.key.toString(), stored(name))
            waitForStored(name)
            if (name == "swipe_down_app") compose.scrollSettingsTo(hasText(note))

            source.installed = listOf(mail)
            waitForRow("$row: App not installed")
            source.installed = listOf(mail, notes)
            waitForRow("$row: Notes")

            choose("$row: Notes")
            compose.tap("$default (default)")
            waitForRow("$row: $default")
            waitForStored()
        }
    }

    @Test
    fun theWallpaperThemeOffersItsTextColorRightWhereItIsPicked() {
        val folder = settings.themesFolder.apply { mkdirs() }
        folder.resolve("bare.json").writeText("""{"id": "bare", "name": "Bare", "backdrop": "wallpaper"}""")
        runBlocking { settings.registry.reload() }
        val amber = hasContentDescription("Text color: Amber")
        compose.scrollSettingsTo(hasText("Bare"))
        compose.onNodeWithText("Bare").performClick()
        waitForTheme { it.id == "bare" }

        compose.scrollSettingsTo(hasText("Bare"))
        val row = compose.onNodeWithText("Bare").fetchSemanticsNode().positionInRoot.y
        val swatches = compose.onAllNodes(amber).fetchSemanticsNodes().map { it.positionInRoot.y }
        assertTrue("$swatches not below $row", swatches.any { it > row })
        compose.onAllNodes(amber)[swatches.indexOfFirst { it > row }].performScrollTo().performClick()

        waitForTheme { it.colors.text == "#FFB300" }
        waitForStored("theme_id", "wallpaper_text_color")
        settings.viewModel.pickTheme("minimal")
        waitForTheme { it.id == "minimal" && it.colors.text == base.colors.text }
    }

    @Test
    fun aHiddenAppCanBeShownAgain() {
        runBlocking {
            settings.prefs.setHidden(mail.key, true)
            settings.prefs.setHidden(notes.key, true)
        }

        val unhide = hasContentDescription("Unhide Mail")
        compose.scrollSettingsTo(unhide)
        compose.onNodeWithText("Mail").assertExists()
        compose.onNode(unhide).performClick()

        compose.waitUntil(10_000) {
            compose.waitForIdle()
            compose.onAllNodes(unhide).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(setOf(notes.key.toString()), runBlocking { settings.prefs.apps.first { it.hidden.size == 1 } }.hidden)
        compose.scrollSettingsTo(hasContentDescription("Unhide Notes"))
    }

    @Test
    fun withoutHiddenAppsTheListSaysSo() {
        compose.scrollSettingsTo(hasText("No hidden apps"))
    }
}
