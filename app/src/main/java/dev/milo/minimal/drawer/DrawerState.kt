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

/** Where the drawer is while it is dragged or slides. [scope] must have a frame clock. */
@Stable
class DrawerState(private val scope: CoroutineScope) {
    var side by mutableStateOf(DrawerSide.LEFT)
        private set

    /** The part of the drawer that is on screen: 0 closed, 1 open. */
    private var position by mutableFloatStateOf(0f)
    val isVisible by derivedStateOf { position > 0f }
    val isOpen by derivedStateOf { position == 1f }
    private var sliding: Job? = null

    /** How far a drawer as wide as [width] is from its open place. */
    fun drawerOffset(width: Float) = (position - 1f) * width * side.inward

    /** How far the home screen is pushed out by the drawer. */
    fun homeOffset(width: Float) = position * width * side.inward

    /** Moves the drawer of [side] by [delta], both in pixels along x. */
    fun drag(side: DrawerSide, delta: Float, width: Int) {
        sliding?.cancel()
        this.side = side
        position = (position + delta * side.inward / width).coerceIn(0f, 1f)
        android.util.Log.i("DrawerDiag", "t=${android.os.SystemClock.uptimeMillis()} drag $side $delta -> $position")
    }

    /** Ends a drag: a fling decides by its direction, anything slower than [minFling] by the nearest end. */
    fun release(velocity: Float, minFling: Int, width: Int) {
        val inward = velocity * side.inward
        android.util.Log.i("DrawerDiag", "t=${android.os.SystemClock.uptimeMillis()} release v=$inward min=$minFling at $position")
        slide(open = if (abs(inward) >= minFling) inward > 0 else position > 0.5f, inward / width)
    }

    fun open(side: DrawerSide) {
        this.side = side
        slide(open = true)
    }

    fun close() = slide(open = false)

    private fun slide(open: Boolean, velocity: Float = 0f) {
        android.util.Log.i("DrawerDiag", "t=${android.os.SystemClock.uptimeMillis()} slide open=$open $side from $position")
        sliding?.cancel()
        sliding = scope.launch {
            animate(position, if (open) 1f else 0f, velocity) { value, _ -> position = value.coerceIn(0f, 1f) }
        }
    }
}
