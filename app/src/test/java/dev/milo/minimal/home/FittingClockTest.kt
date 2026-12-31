package dev.milo.minimal.home

import android.app.Activity
import android.graphics.Typeface
import android.view.View.MeasureSpec
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import dev.milo.minimal.theme.AppFont
import org.junit.Assert.assertEquals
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

    private fun linesOf(clock: FittingClock) =
        (0 until clock.lineCount).map { clock.text.substring(clock.layout.getLineStart(it), clock.layout.getLineEnd(it)).trimEnd() }

    /** Which of [allowed] line breaks each font and size does not keep to. */
    private fun wrongBreaks(text: String, vararg allowed: List<String>) =
        AppFont.entries.flatMap { font ->
            listOf(32f, 64f, 77f, 96f, 128f, 256f).mapNotNull { size ->
                val clock = clock(font, size, "'$text'")
                val fits = (0 until clock.lineCount).all { clock.layout.getLineMax(it) <= clock.width + 1 }
                "$font at $size px: ${linesOf(clock)}, fits: $fits".takeUnless { fits && linesOf(clock) in allowed }
            }
        }

    @Test
    fun noFontOrSizeBreaksTheTime() {
        assertEquals(emptyList<String>(), wrongBreaks("23:58", listOf("23:58")))
        assertEquals(emptyList<String>(), wrongBreaks("12:56 PM", listOf("12:56 PM"), listOf("12:56", "PM")))
    }

    /** Newer versions of Android put a narrow no-break space before AM and PM. */
    @Test
    fun noFontOrSizeBreaksATimeWithANoBreakSpace() {
        assertEquals(emptyList<String>(), wrongBreaks("12:56\u202FPM", listOf("12:56\u202FPM")))
    }

    @Test
    fun aLongDateWrapsBetweenItsWordsOnly() {
        for (font in AppFont.entries) for (size in listOf(18f, 36f, 72f, 144f)) {
            val lines = linesOf(clock(font, size, "'Wednesday, September 30'"))
            assertEquals("$font at $size px", "Wednesday, September 30", lines.joinToString(" "))
        }
    }

    @Test
    fun aTextThatFitsKeepsItsSize() {
        assertEquals(64f, clock(AppFont.SANS, 64f, "'1:23'").textSize)
    }
}
