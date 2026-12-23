package dev.milo.minimal

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextClock
import androidx.core.view.WindowCompat
import androidx.core.view.children
import dev.milo.minimal.home.CLOCK_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityTest {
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

    private fun View.descendants(): Sequence<View> =
        sequenceOf(this) + (this as? ViewGroup)?.children.orEmpty().flatMap { it.descendants() }
}
