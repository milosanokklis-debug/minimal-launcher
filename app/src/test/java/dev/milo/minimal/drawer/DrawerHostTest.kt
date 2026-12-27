package dev.milo.minimal.drawer

import android.content.Intent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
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
class DrawerHostTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var view: View

    @Before
    fun showHome() {
        val viewModel = drawerViewModel(FakeSource(sourceApp("Mail"), sourceApp("Maps")), folder)
        compose.setContent {
            view = LocalView.current
            TestTheme {
                DrawerHost(viewModel, compose.activity) { Box(Modifier.fillMaxSize().testTag("home")) }
            }
        }
    }

    /** Swipes along the middle of the screen; [from] and [to] are parts of its width. */
    private fun swipe(from: Float, to: Float, millis: Long = 200) {
        compose.onRoot().performTouchInput {
            swipe(Offset(from * (width - 1), centerY), Offset(to * (width - 1), centerY), millis)
        }
        compose.waitForIdle()
    }

    /** Drags from the center by [distance] along x, too slowly for a fling. */
    private fun dragSlowly(distance: Dp) {
        compose.onRoot().performTouchInput { swipe(center, center + Offset(distance.toPx(), 0f), 2_000) }
        compose.waitForIdle()
    }

    private fun assertOpen() {
        compose.waitForText("Maps")
        compose.onNodeWithTag(DRAWER_TAG).assertIsDisplayed()
        compose.onNodeWithTag("home").assertIsNotDisplayed()
    }

    private fun assertClosed() {
        compose.onNodeWithTag(DRAWER_TAG).assertDoesNotExist()
        compose.onNodeWithTag("home").assertIsDisplayed()
    }

    private fun drawerLeft() = compose.onNodeWithTag(DRAWER_TAG).fetchSemanticsNode().positionInRoot.x

    @Test
    fun swipingInFromTheLeftOpensAndOutCloses() {
        assertClosed()

        swipe(from = 0f, to = 0.6f)
        assertOpen()

        swipe(from = 0.8f, to = 0.2f)
        assertClosed()
    }

    @Test
    fun swipingInFromTheRightOpensAndOutCloses() {
        swipe(from = 1f, to = 0.4f)
        assertOpen()

        swipe(from = 0.2f, to = 0.8f)
        assertClosed()
    }

    @Test
    fun theDrawerFollowsTheFingerFromItsSide() {
        compose.onRoot().performTouchInput { down(Offset(0f, centerY)); moveTo(Offset(width / 2f, centerY)) }
        assertTrue("${drawerLeft()}", drawerLeft() < 0)
        compose.onRoot().performTouchInput { moveTo(Offset(0f, centerY)); up() }
        assertClosed()

        compose.onRoot().performTouchInput { down(Offset(width - 1f, centerY)); moveTo(Offset(width / 2f, centerY)) }
        assertTrue("${drawerLeft()}", drawerLeft() > 0)
    }

    @Test
    fun aSwipeToTheRightFromTheMiddleOpens() {
        swipe(from = 0.4f, to = 0.7f)

        assertOpen()
    }

    @Test
    fun aSwipeToTheLeftFromTheMiddleOpens() {
        swipe(from = 0.6f, to = 0.3f)

        assertOpen()
    }

    @Test
    fun aSlowDragOpensOnlyWhenLongEnough() {
        dragSlowly(30.dp)
        assertClosed()

        dragSlowly(60.dp)
        assertOpen()
    }

    @Test
    fun aMostlyVerticalDragOpensNothing() {
        compose.onRoot().performTouchInput { swipe(center, center + Offset(60.dp.toPx(), 90.dp.toPx())) }
        compose.waitForIdle()

        assertClosed()
    }

    @Test
    fun backAndTheHomeButtonClose() {
        swipe(from = 0f, to = 0.6f)
        assertOpen()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertClosed()

        swipe(from = 0f, to = 0.6f)
        assertOpen()
        compose.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, Intent())
        }
        compose.waitForIdle()
        assertClosed()
    }

    @Test
    fun aScreenReaderCanOpenTheDrawer() {
        compose.onAllNodesWithContentDescription("All apps").onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        assertOpen()
    }

    @Test
    fun systemBackIsExcludedFromAtMost200DpOfEachEdgeWhileClosed() {
        compose.waitForIdle()
        val rects = view.systemGestureExclusionRects.sortedBy { it.left }

        assertEquals(2, rects.size)
        assertEquals(0, rects[0].left)
        assertEquals(view.width, rects[1].right)
        rects.forEach {
            val height = it.height() / view.resources.displayMetrics.density
            assertTrue("$height dp", height > 0 && height <= 200)
        }

        swipe(from = 0f, to = 0.6f)
        assertOpen()
        assertEquals(0, view.systemGestureExclusionRects.size)
    }
}
