package dev.milo.minimal.drawer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.ThemeIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
class DrawerScreenTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val source = FakeSource(sourceApp("Alarm"), mail, sourceApp("Maps"))
    private var closes = 0
    private var shown by mutableStateOf(true)
    private lateinit var view: View

    private fun showDrawer(theme: MinimalTheme = MinimalTheme.BuiltIn) {
        val viewModel = drawerViewModel(source, folder)
        compose.setContent {
            view = LocalView.current
            TestTheme(theme) {
                if (shown) DrawerScreen(viewModel, DrawerSide.LEFT, onClose = { closes++ })
            }
        }
        compose.waitForText("Maps")
    }

    private fun search(text: String) = compose.onNode(hasSetTextAction()).performTextInput(text)

    @Test
    fun typingListsOnlyTheMatches() {
        showDrawer()

        search("mai")

        compose.waitForNoText("Maps")
        compose.waitForNoText("Alarm")
        compose.onNodeWithText("Mail").assertIsDisplayed()
    }

    @Test
    fun enterLaunchesTheSingleMatchAndCloses() {
        showDrawer()

        search("ma")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(emptyList<String>(), source.actions)
        assertEquals(0, closes)

        search("i")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("launch ${mail.key}"), source.actions)
        assertEquals(1, closes)
    }

    @Test
    fun tappingAnAppLaunchesItAndCloses() {
        showDrawer()

        compose.onNodeWithText("Mail").performClick()

        assertEquals(listOf("launch ${mail.key}"), source.actions)
        assertEquals(1, closes)
    }

    @Test
    fun backCloses() {
        showDrawer()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(1, closes)
    }

    @Test
    fun theSearchIsEmptyWhenShownAgain() {
        showDrawer()
        search("mai")
        compose.waitForNoText("Maps")

        shown = false
        compose.waitForIdle()
        shown = true

        compose.waitForText("Maps")
    }

    @Test
    fun aThemeWithoutIconsIsTextOnly() {
        showDrawer()

        assertEquals(0, icons().size)
    }

    @Test
    fun originalIconsKeepTheirColor() {
        assertEquals(Color.RED, firstIconColor(ThemeIcons.ORIGINAL))
    }

    @Test
    fun monoIconsAreGray() {
        val color = firstIconColor(ThemeIcons.MONO)

        assertEquals(Color.red(color), Color.green(color))
        assertEquals(Color.red(color), Color.blue(color))
        assertNotEquals(Color.BLACK, color)
    }

    private fun icons() = compose.onAllNodesWithTag(ICON_TAG, useUnmergedTree = true).fetchSemanticsNodes()

    /** The color in the middle of the first icon, once it is loaded over the black background. */
    private fun firstIconColor(icons: ThemeIcons): Int {
        showDrawer(MinimalTheme.BuiltIn.copy(icons = icons))
        val center = icons().first().boundsInRoot.center
        var color = Color.BLACK
        compose.waitUntil(10_000) {
            val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { view.draw(Canvas(screen)) }
            color = screen.getPixel(center.x.toInt(), center.y.toInt())
            color != Color.BLACK
        }
        return color
    }
}
