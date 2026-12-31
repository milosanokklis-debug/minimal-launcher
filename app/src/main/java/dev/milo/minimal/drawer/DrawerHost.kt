package dev.milo.minimal.drawer

import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import dev.milo.minimal.apps.Swipe
import dev.milo.minimal.apps.SwipeApp
import dev.milo.minimal.widgets.scrollsSidewaysAt

const val DRAWER_TAG = "drawer"

/** How far the parts of the drawer at the screen's edges reach inward. */
internal val EDGE_WIDTH = 24.dp

/** Android ignores exclusion rects beyond this height per edge: https://developer.android.com/develop/ui/views/touch-and-input/gestures/gesturenav */
internal val MAX_EXCLUSION_HEIGHT = 200.dp

/** The least that Android asks for something to touch. */
private val SWIPE_ACTION_HEIGHT = 48.dp

/** Where the thumb rests along an edge. */
internal val LOWER_MIDDLE = BiasAlignment(0f, 0.4f)

/** A slower drag has to be this long to open or close the drawer. */
private val MIN_DRAG = 48.dp

/**
 * Shows [home]. From anywhere on it, a swipe to the left brings the drawer in from the right, and one to the right opens
 * the app chosen for that. A new intent, as Home sends, closes the drawer. Swipes up and down are left to [home], but
 * screen readers find the apps chosen for them here.
 */
@Composable
fun DrawerHost(viewModel: DrawerViewModel, newIntents: OnNewIntentProvider, home: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val minDrag = with(LocalDensity.current) { MIN_DRAG.toPx() }
    val state = remember(minDrag) {
        DrawerState(scope, minDrag, ViewConfiguration.get(view.context).scaledMinimumFlingVelocity.toFloat())
    }
    val swipeApps = viewModel.swipeApps.mapValues { (_, app) -> app.collectAsState().value }
    val openRight = { viewModel.openSwipeApp(Swipe.RIGHT, view.context::tell) }
    OnNewIntent(newIntents) { state.close() }
    Box(Modifier.fillMaxSize().sideSwipe(state, view, openRight)) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = state.homeOffset(size.width) }) { home() }
        EdgeStrip(
            openLabel(Swipe.RIGHT, swipeApps.getValue(Swipe.RIGHT)),
            !state.isVisible,
            openRight,
            Modifier.align(AbsoluteAlignment.CenterLeft),
        )
        // In the margin at the ends of the strip at the left, where they cover no row of home.
        for ((swipe, place) in listOf(Swipe.DOWN to AbsoluteAlignment.TopLeft, Swipe.UP to AbsoluteAlignment.BottomLeft)) {
            val app = swipeApps.getValue(swipe)
            if (app != SwipeApp.Default && !state.isVisible) {
                Box(
                    Modifier
                        .align(place)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .size(EDGE_WIDTH, SWIPE_ACTION_HEIGHT)
                        .screenReaderButton(openLabel(swipe, app)) { viewModel.openSwipeApp(swipe, view.context::tell) },
                )
            }
        }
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
internal fun SwipeApp.displayName(swipe: Swipe) = when (this) {
    SwipeApp.Default -> stringResource(swipe.defaultName)
    is SwipeApp.Chosen -> app.displayName
    SwipeApp.Missing -> stringResource(R.string.swipe_missing)
}

@Composable
private fun openLabel(swipe: Swipe, app: SwipeApp): String {
    val name = app.displayName(swipe)
    return if (app == SwipeApp.Missing) name else stringResource(R.string.swipe_open, name)
}

/** Says on screen why the app for a swipe did not open. */
internal fun Context.tell(@StringRes message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

/** A place without a drawing that only screen readers can use; it leaves touches alone. */
private fun Modifier.screenReaderButton(label: String, action: () -> Unit) = semantics {
    contentDescription = label
    onClick {
        action()
        true
    }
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
            .screenReaderButton(label, onClick),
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
