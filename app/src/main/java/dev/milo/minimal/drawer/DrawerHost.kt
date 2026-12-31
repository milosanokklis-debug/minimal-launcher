package dev.milo.minimal.drawer

import android.content.Intent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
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
import dev.milo.minimal.apps.SwipeApp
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

/**
 * Shows [home]. From anywhere on it, a swipe to the left brings the drawer in from the right, and one to the right opens
 * the app chosen for that. A new intent, as Home sends, closes the drawer.
 */
@Composable
fun DrawerHost(viewModel: DrawerViewModel, newIntents: OnNewIntentProvider, home: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val minDrag = with(LocalDensity.current) { MIN_DRAG.toPx() }
    val state = remember(minDrag) {
        DrawerState(scope, minDrag, ViewConfiguration.get(view.context).scaledMinimumFlingVelocity.toFloat())
    }
    val swipeApp by viewModel.swipeApp.collectAsState()
    val openSwipeApp = {
        viewModel.openSwipeApp { Toast.makeText(view.context, it, Toast.LENGTH_LONG).show() }
    }
    OnNewIntent(newIntents) { state.close() }
    Box(Modifier.fillMaxSize().sideSwipe(state, view, openSwipeApp)) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = state.homeOffset(size.width) }) { home() }
        EdgeStrip(
            swipeApp.displayName().let { if (swipeApp == SwipeApp.Missing) it else stringResource(R.string.swipe_open, it) },
            !state.isVisible,
            openSwipeApp,
            Modifier.align(AbsoluteAlignment.CenterLeft),
        )
        EdgeStrip(
            stringResource(R.string.drawer_open),
            !state.isVisible,
            state::open,
            Modifier.align(AbsoluteAlignment.CenterRight),
        )
        if (state.isVisible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = state.drawerOffset(size.width) }
                    .testTag(DRAWER_TAG),
            ) {
                DrawerScreen(viewModel, onClose = state::close)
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

@Composable
internal fun SwipeApp.displayName() = when (this) {
    SwipeApp.Camera -> stringResource(R.string.swipe_camera)
    is SwipeApp.Chosen -> app.displayName
    SwipeApp.Missing -> stringResource(R.string.swipe_missing)
}

/**
 * Lets screen readers do what a swipe from this edge does, and keeps Android's back gesture off part of the edge when
 * [takesSwipes]. It is beside a navigation bar at this edge, which would cover it.
 */
@Composable
private fun EdgeStrip(label: String, takesSwipes: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .fillMaxHeight()
            .width(EDGE_WIDTH)
            .semantics {
                contentDescription = label
                onClick {
                    onClick()
                    true
                }
            },
    ) {
        if (takesSwipes) {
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
 * Moves the drawer with a finger that goes sideways; to the right on a closed one is [onSwipeRight] instead. A closed
 * drawer sees each touch before the home screen in [view] does, because a widget keeps what it gets; an open one leaves
 * what the list and the letters take. A finger put down before the drawer is gone only moves the drawer.
 */
private fun Modifier.sideSwipe(state: DrawerState, view: View, onSwipeRight: () -> Unit) = pointerInput(state, view) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        val isOnDrawer = state.isVisible
        val pass = if (isOnDrawer) PointerEventPass.Main else PointerEventPass.Initial
        if (!isOnDrawer && view.scrollsSidewaysAt(down.position.x, down.position.y)) return@awaitEachGesture
        val start = awaitDrag(down, pass) ?: return@awaitEachGesture
        val moved = start.position - down.position
        if (!moved.isSideways()) return@awaitEachGesture

        start.consume()
        val velocity = VelocityTracker()
        velocity.addPointerInputChange(down)
        velocity.addPointerInputChange(start)
        if (!isOnDrawer && moved.x > 0) {
            var dragged = moved.x
            var isCancelled = false
            followFinger(down, pass) {
                velocity.addPointerInputChange(it)
                dragged = it.position.x - down.position.x
                // Compose ends a cancelled gesture with a consumed change; nothing else can consume one before this node.
                isCancelled = it.isConsumed
            }
            if (!isCancelled && state.isSwipeToTheRight(dragged, velocity.calculateVelocity().x)) onSwipeRight()
            return@awaitEachGesture
        }
        state.grab()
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
