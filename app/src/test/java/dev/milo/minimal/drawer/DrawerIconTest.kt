package dev.milo.minimal.drawer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.ThemeIcons
import kotlinx.coroutines.test.StandardTestDispatcher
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
class DrawerIconTest {
    @get:Rule
    val folder = TemporaryFolder()

    /**
     * Effects go on in the main thread, as in the app. By default they go on in the thread that loaded the icon, and an
     * icon set there is sometimes never drawn.
     */
    @OptIn(ExperimentalTestApi::class)
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>(StandardTestDispatcher())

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

    /** The color in the middle of the first icon, once it is loaded over the black background. */
    private fun firstIconColor(icons: ThemeIcons): Int {
        lateinit var view: View
        val viewModel = drawerViewModel(FakeSource(sourceApp("Mail")), folder)
        compose.setContent {
            view = LocalView.current
            TestTheme(MinimalTheme.BuiltIn.copy(icons = icons)) { DrawerScreen(viewModel, DrawerSide.LEFT, onClose = {}) }
        }
        compose.waitForText("Mail")
        val center = compose.onAllNodesWithTag(ICON_TAG, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.center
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
