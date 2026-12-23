package dev.milo.minimal.drawer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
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
class LetterStripTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = mutableListOf<HapticFeedbackType>()

    private fun showDrawer(side: DrawerSide = DrawerSide.LEFT) {
        val apps = (10..39).map { sourceApp("Alarm $it") } + sourceApp("Mail") + (10..39).map { sourceApp("Zebra $it") }
        val viewModel = drawerViewModel(FakeSource(*apps.toTypedArray()), folder)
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
}
