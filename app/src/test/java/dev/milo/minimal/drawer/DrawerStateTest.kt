package dev.milo.minimal.drawer

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WIDTH = 1000
private const val MIN_DRAG = 100f
private const val MIN_FLING = 50f

@OptIn(ExperimentalCoroutinesApi::class)
class DrawerStateTest {
    private fun TestScope.closedDrawer(): DrawerState {
        val frames = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
                delay(16)
                return onFrame(currentTime * 1_000_000)
            }
        }
        return DrawerState(CoroutineScope(coroutineContext + frames), MIN_DRAG, MIN_FLING)
    }

    /** Drags [state] by [dragged] and lets go at [velocity]; returns how far the drawer then is from its open place. */
    private fun TestScope.dragAndLetGo(state: DrawerState, dragged: Float, velocity: Float = 0f): Float {
        state.grab()
        state.drag(dragged, WIDTH)
        state.release(dragged, velocity, WIDTH)
        advanceUntilIdle()
        return state.drawerOffset(WIDTH.toFloat())
    }

    @Test
    fun aSlowDragNeedsTheMinimumDistance() = runTest {
        val state = closedDrawer()

        assertEquals(1000f, dragAndLetGo(state, -99f), 0f)
        assertEquals(0f, dragAndLetGo(state, -100f), 0f)
        assertEquals(0f, dragAndLetGo(state, 99f), 0f)
        assertEquals(1000f, dragAndLetGo(state, 100f), 0f)
    }

    @Test
    fun aFlingDecidesByItsDirection() = runTest {
        val state = closedDrawer()

        assertEquals("back out", 1000f, dragAndLetGo(state, -600f, velocity = 50f), 0f)
        assertEquals("light and short", 0f, dragAndLetGo(state, -10f, velocity = -50f), 0f)
        assertEquals("back in", 0f, dragAndLetGo(state, 600f, velocity = -50f), 0f)
        assertEquals("further in", 0f, dragAndLetGo(state, -600f, velocity = -5_000f), 0f)
        assertEquals("out", 1000f, dragAndLetGo(state, 10f, velocity = 50f), 0f)
    }

    @Test
    fun aSwipeToTheRightIsAFlingOrALongDragThatWay() = runTest {
        val state = closedDrawer()

        assertTrue("long", state.isSwipeToTheRight(100f, velocity = 0f))
        assertTrue("fling", state.isSwipeToTheRight(10f, velocity = 50f))
        assertFalse("short and slow", state.isSwipeToTheRight(99f, velocity = 49f))
        assertFalse("flung back", state.isSwipeToTheRight(600f, velocity = -50f))
        assertFalse("to the left", state.isSwipeToTheRight(-600f, velocity = 0f))
    }

    @Test
    fun aDrawerCaughtWhileItSlidesGoesBack() = runTest {
        val state = closedDrawer()
        state.open()
        testScheduler.advanceTimeBy(100)
        testScheduler.runCurrent()

        assertEquals(1000f, dragAndLetGo(state, 100f), 0f)
    }
}
