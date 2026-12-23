package dev.milo.minimal.drawer

import android.content.Intent
import android.view.ViewConfiguration
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.OnNewIntentProvider
import androidx.core.util.Consumer
import dev.milo.minimal.R

const val DRAWER_TAG = "drawer"

internal val MIN_TOUCH_WIDTH = 24.dp

/** Android ignores exclusion rects beyond this height per edge: https://developer.android.com/develop/ui/views/touch-and-input/gestures/gesturenav */
private val MAX_EXCLUSION_HEIGHT = 200.dp

private val LOWER_MIDDLE = BiasAlignment(0f, 0.4f)

/** Shows [home], and the drawer over it when swiped in from an edge. A new intent, as Home sends, closes it. */
@Composable
fun DrawerHost(viewModel: DrawerViewModel, newIntents: OnNewIntentProvider, home: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val state = remember { DrawerState(scope) }
    var width by remember { mutableIntStateOf(0) }
    OnNewIntent(newIntents) { state.close() }
    Box(Modifier.fillMaxSize().onSizeChanged { width = it.width }) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = state.homeOffset(size.width) }) { home() }
        EdgeStrip(state, DrawerSide.LEFT, width, Modifier.align(AbsoluteAlignment.CenterLeft))
        EdgeStrip(state, DrawerSide.RIGHT, width, Modifier.align(AbsoluteAlignment.CenterRight))
        if (state.isVisible) {
            Box(Modifier.fillMaxSize().drawerSwipe(state, state.side, width)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = state.drawerOffset(size.width) }
                        .testTag(DRAWER_TAG),
                ) {
                    DrawerScreen(viewModel, state.side, onClose = state::close)
                }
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
private fun EdgeStrip(state: DrawerState, side: DrawerSide, screenWidth: Int, modifier: Modifier) {
    val label = stringResource(R.string.drawer_open)
    Box(
        modifier
            .fillMaxHeight()
            .width(MIN_TOUCH_WIDTH)
            .drawerSwipe(state, side, screenWidth)
            .semantics {
                contentDescription = label
                onClick {
                    state.open(side)
                    true
                }
            },
    ) {
        if (!state.isOpen) {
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

@Composable
private fun Modifier.drawerSwipe(state: DrawerState, side: DrawerSide, screenWidth: Int): Modifier {
    val minFling = ViewConfiguration.get(LocalContext.current).scaledMinimumFlingVelocity
    return draggable(
        rememberDraggableState { state.drag(side, it, screenWidth) },
        Orientation.Horizontal,
        onDragStopped = { state.release(it, minFling, screenWidth) },
    )
}
