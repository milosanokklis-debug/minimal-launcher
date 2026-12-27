package dev.milo.minimal.drawer

import android.content.Intent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.OnNewIntentProvider
import androidx.core.util.Consumer
import dev.milo.minimal.R
import dev.milo.minimal.widgets.scrollsSidewaysAt

const val DRAWER_TAG = "drawer"

/** How far the parts of the drawer at the screen's edges reach inward. */
internal val EDGE_WIDTH = 24.dp

/** Android ignores exclusion rects beyond this height per edge: https://developer.android.com/develop/ui/views/touch-and-input/gestures/gesturenav */
internal val MAX_EXCLUSION_HEIGHT = 200.dp

/** Where the thumb rests along an edge. */
internal val LOWER_MIDDLE = BiasAlignment(0f, 0.4f)

/** A slower drag has to be this long to open or close the drawer. */
private val MIN_DRAG = 48.dp

/** Shows [home], and the drawer over it after a side swipe from anywhere. A new intent, as Home sends, closes it. */
@Composable
fun DrawerHost(viewModel: DrawerViewModel, newIntents: OnNewIntentProvider, home: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val minDrag = with(LocalDensity.current) { MIN_DRAG.toPx() }
    val state = remember(minDrag) {
        DrawerState(scope, minDrag, ViewConfiguration.get(view.context).scaledMinimumFlingVelocity.toFloat())
    }
    OnNewIntent(newIntents) { state.close() }
    Box(Modifier.fillMaxSize().sideSwipe(state, view)) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = state.homeOffset(size.width) }) { home() }
        EdgeStrip(state, DrawerSide.LEFT, Modifier.align(AbsoluteAlignment.CenterLeft))
        EdgeStrip(state, DrawerSide.RIGHT, Modifier.align(AbsoluteAlignment.CenterRight))
        if (state.isVisible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = state.drawerOffset(size.width) }
                    .testTag(DRAWER_TAG),
            ) {
                DrawerScreen(viewModel, state.openedFrom, onClose = state::close)
            }
        }
    }
}

/** Calls [action] on each new intent, as the Home button sends. */
@Composable
internal fun OnNewIntent(newIntents: OnNewIntentProvider, action: () -> Unit) {
    val currentAction by rememberUpdatedState(action)
    DisposableEffect(newIntents) {
        val listener = Consumer<Intent> { currentAction() }
        newIntents.addOnNewIntentListener(listener)
        onDispose { newIntents.removeOnNewIntentListener(listener) }
    }
}

/** Lets screen readers open the drawer from [side], and keeps Android's back gesture off part of that edge. */
@Composable
private fun EdgeStrip(state: DrawerState, side: DrawerSide, modifier: Modifier) {
    val label = stringResource(R.string.drawer_open)
    Box(
        modifier
            .fillMaxHeight()
            .width(EDGE_WIDTH)
            .semantics {
                contentDescription = label
                onClick {
                    state.open(side)
                    true
                }
            },
    ) {
        if (!state.isVisible) {
            Box(
                Modifier
                    .align(LOWER_MIDDLE)
                    .fillMaxWidth()
                    .height(MAX_EXCLUSION_HEIGHT)
                    .systemGestureExclusion(),
            )
        }
    }
}

/**
 * Moves the drawer with a finger that goes sideways. A closed drawer sees each touch before the home screen in [view]
 * does, because a widget keeps what it gets; an open one leaves what the list and the letters take.
 */
private fun Modifier.sideSwipe(state: DrawerState, view: View) = pointerInput(state, view) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        val pass = if (state.isVisible) PointerEventPass.Main else PointerEventPass.Initial
        if (!state.isVisible && view.scrollsSidewaysAt(down.position.x, down.position.y)) return@awaitEachGesture
        val start = awaitDrag(down, pass) ?: return@awaitEachGesture
        val moved = start.position - down.position
        if (!moved.isSideways()) return@awaitEachGesture

        start.consume()
        val velocity = VelocityTracker()
        velocity.addPointerInputChange(down)
        velocity.addPointerInputChange(start)
        state.grab(moved.x)
        state.drag(moved.x, size.width)
        var x = start.position.x
        followFinger(down, pass) {
            velocity.addPointerInputChange(it)
            state.drag(it.position.x - x, size.width)
            x = it.position.x
        }
        state.release(x - down.position.x, velocity.calculateVelocity().x, size.width)
    }
}
