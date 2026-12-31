package dev.milo.minimal.drawer

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Where the drawer is while it is dragged or slides. It comes from the right edge and leaves there. A drag moves it
 * for good when it ends as a fling, faster than [minFling], or goes [minDrag] pixels. [scope] must have a frame clock.
 */
@Stable
class DrawerState(private val scope: CoroutineScope, private val minDrag: Float, private val minFling: Float) {
    /** The part of the drawer that is on screen: 0 closed, 1 open. */
    private var position by mutableFloatStateOf(0f)
    val isVisible by derivedStateOf { position > 0f }
    private var staysOpen = false
    private var sliding: Job? = null

    /** How far a drawer as wide as [width] is from its open place. */
    fun drawerOffset(width: Float) = (1f - position) * width

    /** How far the home screen is pushed out by the drawer. */
    fun homeOffset(width: Float) = -position * width

    /** Starts a drag: a drawer that slides stops where it is. */
    fun grab() {
        sliding?.cancel()
    }

    /** Moves the grabbed drawer by [delta], both in pixels along x. */
    fun drag(delta: Float, width: Int) {
        position = (position - delta / width).coerceIn(0f, 1f)
    }

    /** Ends a drag that went [dragged] pixels along x in all. */
    fun release(dragged: Float, velocity: Float, width: Int) {
        val direction = directionOf(dragged, velocity)
        slide(open = if (direction == 0f) staysOpen else direction < 0, -velocity / width)
    }

    /** Whether a drag that ends as [release] says is a swipe to the right. */
    fun isSwipeToTheRight(dragged: Float, velocity: Float) = directionOf(dragged, velocity) > 0

    /** The direction of a drag, as a sign for x; 0 when it is too short and slow to count. */
    private fun directionOf(dragged: Float, velocity: Float) = when {
        abs(velocity) >= minFling -> sign(velocity)
        abs(dragged) >= minDrag -> sign(dragged)
        else -> 0f
    }

    fun open() = slide(open = true)

    fun close() = slide(open = false)

    private fun slide(open: Boolean, velocity: Float = 0f) {
        staysOpen = open
        sliding?.cancel()
        sliding = scope.launch {
            animate(position, if (open) 1f else 0f, velocity) { value, _ -> position = value.coerceIn(0f, 1f) }
        }
    }
}
