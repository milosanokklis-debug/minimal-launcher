package dev.milo.minimal.drawer

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The screen edge the drawer comes from; [inward] is the direction from it to the middle, as a sign for x. */
enum class DrawerSide(val inward: Int) { LEFT(1), RIGHT(-1) }

/**
 * Where the drawer is while it is dragged or slides. A drag moves it for good when it ends as a fling, faster than
 * [minFling], or goes [minDrag] pixels. [scope] must have a frame clock.
 */
@Stable
class DrawerState(private val scope: CoroutineScope, private val minDrag: Float, private val minFling: Float) {
    /** The edge the drawer moves to and from; not always the one it was opened from. */
    private var side by mutableStateOf(DrawerSide.LEFT)
    var openedFrom by mutableStateOf(DrawerSide.LEFT)
        private set

    /** The part of the drawer that is on screen: 0 closed, 1 open. */
    private var position by mutableFloatStateOf(0f)
    val isVisible by derivedStateOf { position > 0f }
    private var staysOpen = false
    private var sliding: Job? = null

    /** How far a drawer as wide as [width] is from its open place. */
    fun drawerOffset(width: Float) = (position - 1f) * width * side.inward

    /** How far the home screen is pushed out by the drawer. */
    fun homeOffset(width: Float) = position * width * side.inward

    /** Starts a drag along x with the sign of [direction]: a closed drawer follows behind it, an open one goes ahead. */
    fun grab(direction: Float) {
        sliding?.cancel()
        val behind = if (direction > 0) DrawerSide.LEFT else DrawerSide.RIGHT
        when (position) {
            0f -> enterFrom(behind)
            1f -> side = if (direction > 0) DrawerSide.RIGHT else DrawerSide.LEFT
        }
    }

    /** Moves the grabbed drawer by [delta], both in pixels along x. */
    fun drag(delta: Float, width: Int) {
        position = (position + delta * side.inward / width).coerceIn(0f, 1f)
    }

    /** Ends a drag that went [dragged] pixels along x in all. */
    fun release(dragged: Float, velocity: Float, width: Int) {
        val inward = velocity * side.inward
        val open = when {
            abs(velocity) >= minFling -> inward > 0
            abs(dragged) >= minDrag -> dragged * side.inward > 0
            else -> staysOpen
        }
        slide(open, inward / width)
    }

    fun open(side: DrawerSide) {
        enterFrom(side)
        slide(open = true)
    }

    private fun enterFrom(side: DrawerSide) {
        this.side = side
        openedFrom = side
    }

    fun close() = slide(open = false)

    private fun slide(open: Boolean, velocity: Float = 0f) {
        staysOpen = open
        sliding?.cancel()
        sliding = scope.launch {
            animate(position, if (open) 1f else 0f, velocity) { value, _ -> position = value.coerceIn(0f, 1f) }
        }
    }
}
