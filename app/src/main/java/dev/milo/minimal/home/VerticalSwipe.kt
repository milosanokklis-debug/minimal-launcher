package dev.milo.minimal.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

/** A swipe down that starts in this part of home's height, from the top, is always for the notifications. */
private const val TOP_ZONE = 0.25f

/**
 * Calls [onDown] or [onUp] once for each drag that goes [distance] pixels down past the top of the list or up past its
 * end without scrolling it. [onDown] gets whether the finger was put down in the top zone. Needs [verticalSwipeStart].
 */
internal class VerticalSwipe(
    private val distance: Float,
    private val onDown: (fromTop: Boolean) -> Unit,
    private val onUp: () -> Unit,
) : NestedScrollConnection {
    private var pulled = 0f
    private var isSpent = false
    private var isFromTop = false

    fun start(y: Float, height: Int) {
        pulled = 0f
        isSpent = false
        isFromTop = y < height * TOP_ZONE
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f) isSpent = true
        pulled += available.y
        if (!isSpent && abs(pulled) >= distance) {
            isSpent = true
            if (pulled > 0) onDown(isFromTop) else onUp()
        }
        return Offset.Zero
    }
}

/**
 * Tells [swipe] where on the screen each touch on the list starts, and takes nothing from it. The screen is the list with
 * [insets] around it. A full-screen parent cannot do this: it would take the touches just outside the list, which
 * Compose otherwise gives to the nearest row.
 */
@Composable
internal fun Modifier.verticalSwipeStart(swipe: VerticalSwipe, insets: WindowInsets): Modifier {
    val density = LocalDensity.current
    val above = insets.getTop(density)
    val around = above + insets.getBottom(density)
    return pointerInput(swipe, above, around) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            swipe.start(down.position.y + above, size.height + around)
        }
    }
}
