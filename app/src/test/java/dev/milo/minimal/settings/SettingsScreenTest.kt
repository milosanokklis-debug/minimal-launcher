package dev.milo.minimal.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import dev.milo.minimal.home.pressBack
import dev.milo.minimal.home.pressHome
import dev.milo.minimal.home.tap
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class SettingsScreenTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val paper = """{"id": "paper", "name": "Paper", "colors": {"background": "#FAF0E6", "text": "#112233"}}"""
    private var closed = 0
    private var drawn = MinimalTheme.BuiltIn

    private fun show(settings: SettingsFixture, startAtThemes: Boolean = false) = compose.setContent {
        MinimalThemeProvider(settings.registry) {
            drawn = LocalMinimalTheme.current
            SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes, onClose = { closed++ })
        }
    }

    @Test
    fun everyThemeIsListedWithAPreviewInItsOwnColors() {
        show(SettingsFixture(folder, paper), startAtThemes = true)

        compose.onNodeWithText("Minimal").assertIsDisplayed()
        compose.onNodeWithText("Paper").assertIsDisplayed()
        val previews = compose.onAllNodesWithTag(THEME_PREVIEW_TAG, useUnmergedTree = true)
        assertEquals(2, previews.fetchSemanticsNodes().size)

        val root = compose.activity.window.decorView
        val screen = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(screen)) }
        val corners = previews.fetchSemanticsNodes().map {
            val bounds = it.boundsInRoot
            screen.getPixel(bounds.right.roundToInt() - 6, bounds.bottom.roundToInt() - 6)
        }
        assertEquals(listOf(Color.parseColor("#FAF0E6"), Color.BLACK), corners)
    }

    @Test
    fun tappingAThemeAppliesItAtOnce() {
        val settings = SettingsFixture(folder, paper)
        show(settings, startAtThemes = true)
        compose.onNodeWithText("Minimal").assertIsSelected()

        compose.tap("Paper")

        compose.waitUntil(10_000) {
            compose.waitForIdle()
            drawn.id == "paper"
        }
        compose.onNodeWithText("Paper").assertIsSelected()
        compose.onNodeWithText("Minimal").assertIsNotSelected()
        assertEquals("paper", runBlocking { settings.prefs.theme.first { it.id != null } }.id)
    }

    @Test
    fun itStartsAtTheTopOrAtTheThemes() {
        val many = Array(20) { """{"id": "t$it", "name": "Theme $it"}""" }
        show(SettingsFixture(folder, *many))
        compose.onNodeWithText("Settings").assertIsDisplayed()

        compose.onNodeWithTag(SETTINGS_TAG).performScrollToNode(hasText("Theme 19"))
        compose.onNodeWithText("Theme 19").assertIsDisplayed()
    }

    @Test
    fun themesOpensAtTheThemeList() {
        val many = Array(20) { """{"id": "t$it", "name": "Theme $it"}""" }
        show(SettingsFixture(folder, *many), startAtThemes = true)

        compose.onNodeWithText("Themes").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertIsNotDisplayed()
    }

    @Test
    fun backAndHomeCloseIt() {
        show(SettingsFixture(folder))

        compose.pressBack()
        assertEquals(1, closed)

        compose.pressHome()
        assertEquals(2, closed)
    }
}
