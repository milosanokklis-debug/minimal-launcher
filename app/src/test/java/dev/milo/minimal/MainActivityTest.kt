package dev.milo.minimal

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextClock
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.WindowCompat
import androidx.core.view.children
import dev.milo.minimal.home.CLOCK_TAG
import dev.milo.minimal.home.HOME_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun backKeepsTheHomeScreenOpen() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

        activity.onBackPressedDispatcher.onBackPressed()

        assertFalse(activity.isFinishing)
    }

    @Test
    fun clockAndBarsAreDrawnFromTheTheme() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.window.decorView

        val clock = root.descendants().filterIsInstance<TextClock>().single { it.tag == CLOCK_TAG }

        assertEquals(Color.WHITE, clock.currentTextColor)
        assertEquals(64f * activity.resources.displayMetrics.scaledDensity, clock.textSize)
        assertFalse(WindowCompat.getInsetsController(activity.window, root).isAppearanceLightStatusBars)
    }

    @Test
    fun aLongPressOffersToAddAWidget() {
        Robolectric.buildActivity(MainActivity::class.java).setup()

        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }

        compose.onNodeWithText("Add widget").assertIsEnabled()
    }

    private fun View.descendants(): Sequence<View> =
        sequenceOf(this) + (this as? ViewGroup)?.children.orEmpty().flatMap { it.descendants() }
}
