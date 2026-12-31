package dev.milo.minimal.home

import android.app.Activity
import android.graphics.Typeface
import android.view.View.MeasureSpec
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import dev.milo.minimal.theme.AppFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The room for the clock on a phone 360 dp wide, at 160 pixels per inch. */
private const val ROOM = 312

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FittingClockTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun clock(font: AppFont, size: Float, format: String) = FittingClock(activity).apply {
        // Android 8 gives a clock its text only once it is on screen.
        activity.setContentView(this)
        val weight = FontWeight.Bold
        typeface = createFontFamilyResolver(activity).resolve(font.family(weight), weight).value as Typeface
        largestSize = size
        format12Hour = format
        format24Hour = format
        measure(MeasureSpec.makeMeasureSpec(ROOM, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun noFontOrSizeCutsTheTime() {
        for (font in AppFont.entries) for (size in listOf(32f, 64f, 128f, 256f)) {
            val clock = clock(font, size, "'23:58'")
            assertEquals("$font $size", 1, clock.lineCount)
            assertTrue("$font $size", clock.layout.getLineWidth(0) <= clock.width + 1)
        }
    }

    @Test
    fun aLongDateWrapsBetweenItsWordsOnly() {
        val clock = clock(AppFont.ORBITRON, 72f, "'Wednesday, September 30'")

        val lines = (0 until clock.lineCount).map { clock.text.substring(clock.layout.getLineStart(it), clock.layout.getLineEnd(it)).trim() }
        assertEquals("Wednesday, September 30", lines.joinToString(" "))
        assertTrue("$lines", lines.size > 1)
    }

    @Test
    fun aTextThatFitsKeepsItsSize() {
        assertEquals(64f, clock(AppFont.SANS, 64f, "'1:23'").textSize)
    }
}
