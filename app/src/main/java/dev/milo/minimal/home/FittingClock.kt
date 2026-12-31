package dev.milo.minimal.home

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextPaint
import android.util.TypedValue
import android.widget.TextClock

private val SPACES = Regex("\\s+")

/** A clock whose text gets smaller than [largestSize] when its longest word would not fit on one line. */
@SuppressLint("ViewConstructor")
internal class FittingClock(context: Context) : TextClock(context) {
    /** In pixels. */
    var largestSize = textSize
        set(value) {
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val room = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
            val largest = TextPaint(paint).apply { textSize = largestSize }
            val longest = text.split(SPACES).maxOf(largest::measureText)
            val fits = if (longest > room) largestSize * room / longest else largestSize
            setTextSize(TypedValue.COMPLEX_UNIT_PX, fits)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
