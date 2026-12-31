package dev.milo.minimal.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

/**
 * Calls [onDown] or [onUp] once for each drag that goes [distance] pixels down past the top of the list or up past its
 * end without scrolling it.
 */
internal class VerticalSwipe(
    private val distance: Float,
    private val onDown: () -> Unit,
    private val onUp: () -> Unit,
) : NestedScrollConnection {
    private var pulled = 0f
    private var isSpent = false

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f) isSpent = true
        pulled += available.y
        if (!isSpent && abs(pulled) >= distance) {
            isSpent = true
            if (pulled > 0) onDown() else onUp()
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        pulled = 0f
        isSpent = false
        return Velocity.Zero
    }
}
