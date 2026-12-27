package dev.milo.minimal.drawer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlin.math.abs

/**
 * Waits in [pass] until the finger of [down] is dragged past the touch slop. Null when it lifts first, rests for a long
 * press, or something else already took the drag.
 */
internal suspend fun AwaitPointerEventScope.awaitDrag(
    down: PointerInputChange,
    pass: PointerEventPass,
): PointerInputChange? {
    while (true) {
        val finger = awaitPointerEvent(pass).changes.find { it.id == down.id }
        if (finger == null || !finger.pressed) return null
        val moved = finger.position - down.position
        if (maxOf(abs(moved.x), abs(moved.y)) > viewConfiguration.touchSlop) return finger.takeUnless { it.isConsumed }
        if (finger.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) return null
    }
}

/** Whether a drag that starts with this move goes sideways rather than up or down. */
internal fun Offset.isSideways() = abs(x) > abs(y)

/** Keeps every touch from the rest of the screen until the finger of [down] lifts; [onMove] gets each of its events. */
internal suspend fun AwaitPointerEventScope.followFinger(
    down: PointerInputChange,
    pass: PointerEventPass,
    onMove: (PointerInputChange) -> Unit,
) {
    do {
        val event = awaitPointerEvent(pass)
        val finger = event.changes.find { it.id == down.id }
        finger?.let(onMove)
        event.changes.forEach { it.consume() }
    } while (finger != null && finger.pressed)
}
