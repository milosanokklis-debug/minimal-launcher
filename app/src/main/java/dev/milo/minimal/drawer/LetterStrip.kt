package dev.milo.minimal.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import dev.milo.minimal.theme.LocalMinimalTheme

const val LETTER_STRIP_TAG = "letterStrip"
const val LETTER_BUBBLE_TAG = "letterBubble"

/** The letter at [y] on a strip as high as [height] that shares it evenly between [letters]. */
internal fun letterAt(y: Float, height: Int, letters: List<String>) =
    letters[(y / height * letters.size).toInt().coerceIn(letters.indices)]

/**
 * The [letters] from top to bottom. [onTouch] gets the letter under the finger as it moves, and null when it lifts.
 * Screen readers skip the strip: they have the list and the search.
 */
@Composable
fun LetterStrip(letters: List<String>, touched: String?, onTouch: (String?) -> Unit, modifier: Modifier = Modifier) {
    val currentOnTouch by rememberUpdatedState(onTouch)
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelSmall
    BoxWithConstraints(
        modifier
            .fillMaxHeight()
            .clearAndSetSemantics { testTag = LETTER_STRIP_TAG }
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    try {
                        currentOnTouch(letterAt(down.position.y, size.height, letters))
                        drag(down.id) {
                            it.consume()
                            currentOnTouch(letterAt(it.position.y, size.height, letters))
                        }
                    } finally {
                        currentOnTouch(null)
                    }
                }
            },
    ) {
        val room = with(LocalDensity.current) { minOf(maxHeight / letters.size, maxWidth).toSp() }
        val fontSize = if (room < style.fontSize) room else style.fontSize
        Column(Modifier.fillMaxSize()) {
            letters.forEach { letter ->
                Text(
                    letter,
                    Modifier.weight(1f).fillMaxWidth().wrapContentSize(unbounded = true),
                    color = if (letter == touched) colors.primary else colors.onSurfaceVariant,
                    fontSize = fontSize,
                    style = style,
                )
            }
        }
    }
}

@Composable
fun LetterBubble(letter: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(colors.primary, CircleShape).padding(LocalMinimalTheme.current.spacing.edgeDp.dp)) {
        Text(
            letter,
            Modifier.testTag(LETTER_BUBBLE_TAG),
            color = colors.background.copy(alpha = 1f),
            style = MaterialTheme.typography.displayLarge,
        )
    }
}
