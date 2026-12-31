package dev.milo.minimal.home

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.widget.TextClock

/** How much smaller each next try is. */
private const val STEP = 0.97f

/** A clock whose text gets smaller than [largestSize] when its lines would otherwise break inside a word. */
@SuppressLint("ViewConstructor")
internal class FittingClock(context: Context) : TextClock(context) {
    /** In pixels. */
    var largestSize = textSize
        set(value) {
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var size = largestSize
        do {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            size *= STEP
        } while (size >= 1 && breaksAWord())
    }

    /** The no-break space that newer versions of Android put before AM and PM is no [Character.isWhitespace]. */
    private fun breaksAWord() = (1 until lineCount).any { !Character.isWhitespace(text[layout.getLineStart(it) - 1]) }
}
