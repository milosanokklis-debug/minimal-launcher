package dev.milo.minimal.drawer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
class LetterStripTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = mutableListOf<HapticFeedbackType>()

    private lateinit var source: FakeSource

    private fun showDrawer(side: DrawerSide = DrawerSide.LEFT) {
        val apps = (10..39).map { sourceApp("Alarm $it") } + sourceApp("Mail") + (10..39).map { sourceApp("Zebra $it") }
        source = FakeSource(*apps.toTypedArray())
        val viewModel = drawerViewModel(source, folder)
        val haptic = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                haptics += hapticFeedbackType
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptic) {
                TestTheme { DrawerScreen(viewModel, side, onClose = {}) }
            }
        }
        compose.waitForText("Alarm 10")
    }

    private fun strip() = compose.onNodeWithTag(LETTER_STRIP_TAG)

    private fun bubble() = compose.onNodeWithTag(LETTER_BUBBLE_TAG)

    @Test
    fun aPositionOnTheStripIsALetterAndOutsideClampsToTheEnds() {
        val letters = listOf("A", "M", "Z")

        assertEquals(
            listOf("A", "A", "M", "M", "Z", "Z", "Z"),
            listOf(-50f, 99f, 100f, 199f, 200f, 300f, 900f).map { letterAt(it, 300, letters) },
        )
    }

    @Test
    fun everyPlaceOnTheStripGivesTheNearestLetterWithApps() {
        val letters = listOf("#") + ('A'..'Z').map { it.toString() }
        val withApps = setOf("A", "M", "Z")

        val picked = (0..270).map { nearestWithApps(letterAt(it.toFloat(), 270, letters), letters, withApps) }

        assertEquals(List(80) { "A" } + List(120) { "M" } + List(71) { "Z" }, picked)
    }

    @Test
    fun draggingJumpsToEachLetterWithABubbleAndOneHaptic() {
        showDrawer()

        strip().performTouchInput { down(topCenter) }
        bubble().assertTextEquals("A")
        strip().performTouchInput {
            moveTo(center)
            moveBy(Offset(0f, 2f))
            moveTo(bottomCenter)
            moveBy(Offset(0f, 50f))
        }
        bubble().assertTextEquals("Z")
        compose.onNodeWithText("Zebra 10").assertIsDisplayed()
        compose.onNodeWithText("Mail").assertDoesNotExist()
        assertEquals(List(3) { HapticFeedbackType.TextHandleMove }, haptics)

        strip().performTouchInput { up() }
        bubble().assertDoesNotExist()
    }

    @Test
    fun theStripIsOnTheLeftWhenTheDrawerCameFromThere() {
        showDrawer(DrawerSide.LEFT)

        assertEquals(0.dp, strip().getUnclippedBoundsInRoot().left)
    }

    @Test
    fun theStripIsOnTheRightWhenTheDrawerCameFromThere() {
        showDrawer(DrawerSide.RIGHT)

        assertEquals(compose.onRoot().getUnclippedBoundsInRoot().right, strip().getUnclippedBoundsInRoot().right)
    }

    @Test
    fun theStripIsGoneWhenNothingMatches() {
        showDrawer()

        compose.onNode(hasSetTextAction()).performTextInput("xyz")
        compose.waitForNoText("Alarm 10")

        strip().assertDoesNotExist()
    }

    /** The preview while a finger rests on the place of [letter] among `#` and A to Z. */
    private fun previewAt(letter: Char): String {
        val index = if (letter == '#') 0 else letter - 'A' + 1
        strip().performTouchInput { down(Offset(centerX, (index + 0.5f) / 27 * height)) }
        val text = bubble().fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        strip().performTouchInput { up() }
        return text
    }

    @Test
    fun aLetterWithoutAppsPicksTheNearestOneWithApps() {
        showDrawer()

        assertEquals(
            mapOf('#' to "A", 'C' to "A", 'G' to "A", 'H' to "M", 'K' to "M", 'M' to "M", 'T' to "Z", 'Z' to "Z"),
            listOf('#', 'C', 'G', 'H', 'K', 'M', 'T', 'Z').associateWith { previewAt(it) },
        )
    }

    @Test
    fun aTapOrLongPressBesideTheLettersReachesTheRow() {
        showDrawer()
        val row = compose.onNodeWithText("Alarm 12").getUnclippedBoundsInRoot()
        val place = DpOffset(40.dp, (row.top + row.bottom) / 2)

        compose.onRoot().performTouchInput { click(Offset(place.x.toPx(), place.y.toPx())) }
        assertEquals(listOf("launch ${sourceApp("Alarm 12").key}"), source.actions)

        compose.onRoot().performTouchInput { longClick(Offset(place.x.toPx(), place.y.toPx())) }
        compose.onNodeWithText("App info").assertIsDisplayed()
        bubble().assertDoesNotExist()
    }

    @Test
    fun aVerticalDragBesideTheLettersPicksThem() {
        showDrawer(DrawerSide.RIGHT)

        compose.onRoot().performTouchInput {
            val x = width - 50.dp.toPx()
            down(Offset(x, centerY))
            moveTo(Offset(x, centerY + 40.dp.toPx()))
            moveTo(Offset(x, height - 1f))
        }

        bubble().assertTextEquals("Z")
        compose.onNodeWithText("Zebra 10").assertIsDisplayed()
    }

    @Test
    fun thePreviewIsBesideTheFingerAndStaysOnScreen() {
        val touchAreaAndGap = 128.dp
        showDrawer(DrawerSide.LEFT)
        val screen = compose.onRoot().getUnclippedBoundsInRoot()

        strip().performTouchInput { down(center) }
        val middle = bubble().getUnclippedBoundsInRoot()
        assertTrue("$middle", middle.left >= touchAreaAndGap && middle.right <= screen.right)
        val finger = strip().getUnclippedBoundsInRoot().let { (it.top + it.bottom) / 2 }
        assertEquals(finger.value, ((middle.top + middle.bottom) / 2).value, 1f)

        strip().performTouchInput { moveTo(topCenter) }
        val top = bubble().getUnclippedBoundsInRoot()
        assertTrue("$top", top.top >= strip().getUnclippedBoundsInRoot().top && top.top < middle.top)
        strip().performTouchInput { moveTo(bottomCenter) }
        assertTrue(bubble().getUnclippedBoundsInRoot().bottom <= screen.bottom)
    }
}
