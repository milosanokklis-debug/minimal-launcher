package dev.milo.minimal.drawer

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.platform.app.InstrumentationRegistry
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.widgets.HomeWidgetView
import kotlin.math.abs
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
    private var home by mutableStateOf<@Composable () -> Unit>({ Box(Modifier.fillMaxSize().testTag("home")) })

    @Before
    fun showHome() {
        val viewModel = drawerViewModel(FakeSource(sourceApp("Alarm"), sourceApp("Mail"), sourceApp("Maps"), sourceApp("Zoo")), folder)
        compose.setContent {
            view = LocalView.current
            TestTheme {
                DrawerHost(viewModel, compose.activity) { home() }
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

    /** Drags from the center by [distance] along x at 43 dp/s: too slow for a fling, too fast for a long press. */
    private fun dragSlowly(distance: Dp) {
        val millis = (abs(distance.value) / 43 * 1_000).toLong()
        compose.onRoot().performTouchInput { swipe(center, center + Offset(distance.toPx(), 0f), millis) }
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

        swipe(from = 1f, to = 0.4f)
        assertOpen()
        val strip = view.systemGestureExclusionRects.single()
        assertEquals(view.width, strip.right)
        val height = strip.height() / view.resources.displayMetrics.density
        assertTrue("$height dp", height > 0 && height <= 200)
    }

    @Test
    fun aFingerThatDriftsOffTheLettersKeepsPickingThem() {
        swipe(from = 1f, to = 0.4f)
        assertOpen()
        val bubble = compose.onNodeWithTag(LETTER_BUBBLE_TAG)

        compose.onNodeWithTag(LETTER_STRIP_TAG).performTouchInput { down(topCenter) }
        bubble.assertTextEquals("A")
        compose.onNodeWithTag(LETTER_STRIP_TAG).performTouchInput { moveTo(topCenter + Offset(-200.dp.toPx(), 5f)) }
        compose.onNodeWithTag(LETTER_STRIP_TAG).performTouchInput { moveTo(bottomCenter + Offset(-200.dp.toPx(), 0f)) }
        bubble.assertTextEquals("Z")
        compose.onNodeWithTag(LETTER_STRIP_TAG).performTouchInput { up() }

        compose.waitForIdle()
        assertOpen()
    }

    @Test
    fun aSideSwipeFromBesideTheLettersCloses() {
        swipe(from = 0f, to = 0.6f)
        assertOpen()

        swipe(from = 40f / 320f, to = 0.5f)

        assertClosed()
    }

    @Test
    fun aShortSwipeEitherWayClosesTheOpenDrawer() {
        for ((from, to) in listOf(0.4f to 0.65f, 0.6f to 0.35f)) {
            swipe(from = 0f, to = 0.6f)
            assertOpen()

            swipe(from, to)
            assertClosed()
        }
    }

    @Test
    fun theOpenDrawerFollowsTheFingerOutEitherWay() {
        for (direction in listOf(1, -1)) {
            swipe(from = 0f, to = 0.6f)
            compose.onRoot().performTouchInput { down(center); moveBy(Offset(direction * 40.dp.toPx(), 0f)) }
            assertEquals(direction * 40f, drawerLeft() / view.resources.displayMetrics.density, 1f)

            compose.onRoot().performTouchInput { moveBy(Offset(direction * 40.dp.toPx(), 0f)); up() }
            compose.waitForIdle()
            assertClosed()
        }
    }

    @Test
    fun aShortSlowDragLeavesTheDrawerOpen() {
        swipe(from = 0f, to = 0.6f)

        dragSlowly(30.dp)
        assertOpen()
        dragSlowly((-30).dp)
        assertOpen()
    }

    @Test
    fun theLetterStripStaysOnItsSideWhileTheDrawerCloses() {
        swipe(from = 0f, to = 0.6f)
        compose.onRoot().performTouchInput { down(center); moveBy(Offset(40.dp.toPx(), 0f)) }

        assertEquals(drawerLeft(), compose.onNodeWithTag(LETTER_STRIP_TAG).fetchSemanticsNode().positionInRoot.x, 1f)
    }

    /** Fills home with a widget that shows [content]. */
    private fun showWidget(content: ViewGroup) {
        content.addView(View(content.context).apply { minimumWidth = 5_000; minimumHeight = 5_000 })
        home = {
            AndroidView({ HomeWidgetView(it).apply { addView(content) } }, Modifier.fillMaxSize().testTag("home"))
        }
        compose.waitForIdle()
    }

    @Test
    fun aSideSwipeOnAWidgetThatScrollsSidewaysScrollsIt() {
        val row = HorizontalScrollView(compose.activity)
        showWidget(row)

        swipe(from = 0.8f, to = 0.2f)

        assertTrue("${row.scrollX}", row.scrollX > 0)
        assertClosed()
    }

    @Test
    fun aSideSwipeOnAWidgetListOpens() {
        val list = ScrollView(compose.activity)
        showWidget(list)

        swipe(from = 0.8f, to = 0.2f)

        assertOpen()
        assertEquals(0, list.scrollY)
    }

    @Test
    fun test_873d0296_aVerticalDragStillScrollsAWidgetList() {
        val list = ScrollView(compose.activity)
        showWidget(list)

        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()

        assertTrue("${list.scrollY}", list.scrollY > 0)
        assertClosed()
    }
}
