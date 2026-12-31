package dev.milo.minimal.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.milo.minimal.theme.LocalMinimalTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import dev.milo.minimal.theme.LocalPlate
import dev.milo.minimal.theme.plate

const val LETTER_STRIP_TAG = "letterStrip"
const val LETTER_BUBBLE_TAG = "letterBubble"

/** How far from the screen's edge a finger can slide along the letters, which are drawn much narrower. */
private val TOUCH_WIDTH = 56.dp

private fun touchWidth(lettersWidth: Dp) = maxOf(TOUCH_WIDTH, lettersWidth)

/** The space between the touch area and the letter bubble, so that the finger does not hide it. */
private val BUBBLE_GAP = 72.dp

private const val NO_APPS_ALPHA = 0.35f

/** A letter being touched, with the finger at [y] in the letters' own height. */
internal data class LetterTouch(val letter: String, val y: Float)

/** The letter at [y] on a strip as high as [height] that shares it evenly between [letters]. */
internal fun letterAt(y: Float, height: Int, letters: List<String>) =
    letters[(y / height * letters.size).toInt().coerceIn(letters.indices)]

/** The one of [withApps] closest to [letter] in [letters]; the earlier one of two that are as close. */
internal fun nearestWithApps(letter: String, letters: List<String>, withApps: Set<String>): String {
    val index = letters.indexOf(letter)
    return letters.filter { it in withApps }.minBy { abs(letters.indexOf(it) - index) }
}

/**
 * Lets a finger slide along [letters] at the [side] of this list. On the letters, [lettersWidth] wide, a touch acts at
 * once; beside them only a drag up or down does, so that taps reach the rows. [onTouch] gets the nearest letter
 * [withApps] at each move, wherever the finger goes, and null when it lifts.
 */
@Composable
internal fun Modifier.letterTouches(
    letters: List<String>,
    withApps: Set<String>,
    side: DrawerSide,
    lettersWidth: Dp,
    onTouch: (LetterTouch?) -> Unit,
): Modifier {
    val currentOnTouch by rememberUpdatedState(onTouch)
    return pointerInput(letters, withApps, side, lettersWidth) {
        fun touch(position: Offset) {
            val letter = nearestWithApps(letterAt(position.y, size.height, letters), letters, withApps)
            currentOnTouch(LetterTouch(letter, position.y))
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            val fromEdge = if (side == DrawerSide.LEFT) down.position.x else size.width - down.position.x
            if (fromEdge > touchWidth(lettersWidth).toPx()) return@awaitEachGesture
            val start = if (fromEdge <= lettersWidth.toPx()) {
                down
            } else {
                awaitDrag(down, PointerEventPass.Initial)
                    ?.takeUnless { (it.position - down.position).isSideways() }
                    ?: return@awaitEachGesture
            }
            start.consume()
            try {
                touch(start.position)
                followFinger(down, PointerEventPass.Initial) { touch(it.position) }
            } finally {
                currentOnTouch(null)
            }
        }
    }
}

/**
 * The [letters] from top to bottom at the [side] of the list, faint for those not [withApps]. Screen readers skip
 * them: they have the list and the search.
 */
@Composable
internal fun BoxScope.LetterStrip(
    letters: List<String>,
    withApps: Set<String>,
    touched: String?,
    side: DrawerSide,
    lettersWidth: Dp,
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelSmall
    // Faint letters would be unreadable over a backdrop, so there those with apps stand out instead.
    val onPlate = LocalPlate.current != null
    val edge = if (side == DrawerSide.LEFT) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
    Box(Modifier.align(edge).fillMaxHeight()) {
        Box(
            Modifier
                .align(LOWER_MIDDLE)
                .width(touchWidth(lettersWidth))
                .height(MAX_EXCLUSION_HEIGHT)
                .systemGestureExclusion(),
        )
    }
    BoxWithConstraints(
        Modifier
            .align(edge)
            .width(lettersWidth)
            .fillMaxHeight()
            .plate(outset = DpSize.Zero)
            .clearAndSetSemantics { testTag = LETTER_STRIP_TAG },
    ) {
        val room = with(LocalDensity.current) { minOf(maxHeight / letters.size, maxWidth).toSp() }
        val fontSize = if (room < style.fontSize) room else style.fontSize
        Column(Modifier.fillMaxSize()) {
            letters.forEach { letter ->
                Text(
                    letter,
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .wrapContentSize(unbounded = true)
                        .alpha(if (letter in withApps || onPlate) 1f else NO_APPS_ALPHA),
                    color = when {
                        letter == touched -> colors.primary
                        onPlate && letter in withApps -> colors.onBackground
                        else -> colors.onSurfaceVariant
                    },
                    fontSize = fontSize,
                    style = style,
                )
            }
        }
    }
}

/** The touched letter at the height of the finger, inward from the letters at [side]. */
@Composable
internal fun LetterBubble(touch: LetterTouch, side: DrawerSide, lettersWidth: Dp) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .besideFinger(touch.y, side, touchWidth(lettersWidth) + BUBBLE_GAP)
            .background(colors.primary, CircleShape)
            .padding(LocalMinimalTheme.current.spacing.edgeDp.dp),
    ) {
        Text(
            touch.letter,
            Modifier.testTag(LETTER_BUBBLE_TAG),
            color = colors.background.copy(alpha = 1f),
            style = MaterialTheme.typography.displayLarge.copy(shadow = null),
        )
    }
}

private fun Modifier.besideFinger(y: Float, side: DrawerSide, fromEdge: Dp) = layout { measurable, constraints ->
    val bubble = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val roomX = constraints.maxWidth - bubble.width
    val roomY = constraints.maxHeight - bubble.height
    layout(constraints.maxWidth, constraints.maxHeight) {
        val inward = fromEdge.roundToPx().coerceAtMost(roomX)
        bubble.place(
            x = if (side == DrawerSide.LEFT) inward else roomX - inward,
            y = (y - bubble.height / 2f).roundToInt().coerceIn(0, roomY),
        )
    }
}
