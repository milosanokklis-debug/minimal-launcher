package dev.milo.minimal.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.TestTheme
import dev.milo.minimal.drawer.waitForText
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
class ShadeSwipeTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var opened = 0

    /** Shows a home screen with [favorites] apps, more than fit when there are many. */
    private fun showHome(favorites: Int) {
        val apps = List(favorites) { sourceApp("App$it") }
        val home = HomeFixture(FakeSource(*apps.toTypedArray()), folder)
        home.edit { HomeLayout(apps.map { AppItem(it.key) }) }
        compose.setContent {
            TestTheme { HomeScreen(home.viewModel, compose.activity, shade = { opened++ }) }
        }
        compose.waitForText("App0")
    }

    /** Swipes vertically along the middle; [from] and [to] are parts of the screen's height. */
    private fun swipe(from: Float, to: Float) {
        compose.onRoot().performTouchInput {
            swipe(Offset(centerX, from * height), Offset(centerX, to * height), 400)
        }
        compose.waitForIdle()
    }

    @Test
    fun swipingDownOpensTheShadeOnce() {
        showHome(favorites = 1)

        swipe(0.3f, 0.9f)
        assertEquals(1, opened)

        swipe(0.3f, 0.9f)
        assertEquals(2, opened)
    }

    @Test
    fun aShortSwipeOrOneUpDoesNothing() {
        showHome(favorites = 1)

        swipe(0.5f, 0.55f)
        swipe(0.9f, 0.3f)

        assertEquals(0, opened)
    }

    @Test
    fun aSwipeThatScrollsTheListDoesNotOpenIt() {
        showHome(favorites = 60)
        swipe(0.6f, 0.5f)

        swipe(0.1f, 0.95f)
        assertEquals("came back to the top in this swipe", 0, opened)

        swipe(0.1f, 0.95f)
        assertEquals("was at the top", 1, opened)
    }

    @Test
    fun editModeDoesNotOpenIt() {
        showHome(favorites = 1)
        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.tap("Edit home")

        swipe(0.5f, 0.95f)

        assertEquals(0, opened)
    }
}
