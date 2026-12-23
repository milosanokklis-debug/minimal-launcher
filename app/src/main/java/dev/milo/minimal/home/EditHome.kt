package dev.milo.minimal.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.milo.minimal.R
import dev.milo.minimal.theme.LocalMinimalTheme
import kotlin.math.abs

private const val HANDLE = "≡"
private const val CROSS = "×"

/** The home column with a handle to move each row and a button to remove it. Folders still open and close. */
@Composable
fun EditHome(
    rows: List<HomeRow>,
    viewModel: HomeViewModel,
    openFolders: List<String>,
    onToggleFolder: (String) -> Unit,
    onDone: () -> Unit,
) {
    TextButton(onDone) { Text(stringResource(R.string.done)) }
    EditList(
        rows,
        id = { it.id },
        name = {
            when (it) {
                is HomeRow.App -> it.app.displayName
                is HomeRow.Folder -> it.item.name
                is HomeRow.Widget -> stringResource(R.string.home_widget)
            }
        },
        onMove = { row, target -> viewModel.move(row.item, target.item) },
        onRemove = { viewModel.remove(it.item) },
        nameModifier = { row ->
            if (row is HomeRow.Folder) {
                val toggle = { onToggleFolder(row.item.id) }
                Modifier.expandable(row.item.id in openFolders, toggle).clickable(onClick = toggle)
            } else {
                Modifier
            }
        },
    ) { row ->
        if (row is HomeRow.Folder && row.item.id in openFolders) {
            Box(Modifier.padding(start = LocalMinimalTheme.current.spacing.edgeDp.dp)) {
                EditList(
                    row.apps,
                    id = { it.key },
                    name = { it.displayName },
                    onMove = { app, target -> viewModel.moveInFolder(row.item.id, app.key, target.key) },
                    onRemove = { viewModel.takeFromFolder(row.item.id, it.key) },
                )
            }
        }
    }
}

/** The row being dragged and how far; it keeps its place after the drop until the new order arrives. */
private class RowDrag {
    var from by mutableStateOf<Int?>(null)
    var offset by mutableFloatStateOf(0f)
}

/** [rows] that can be moved and removed; [onMove] puts its first row in the place of its second. */
@Composable
private fun <T> EditList(
    rows: List<T>,
    id: (T) -> Any,
    name: @Composable (T) -> String,
    onMove: (T, T) -> Unit,
    onRemove: (T) -> Unit,
    nameModifier: (T) -> Modifier = { Modifier },
    below: @Composable (T) -> Unit = {},
) {
    val drag = remember(rows) { RowDrag() }
    val heightById = remember { mutableStateMapOf<Any, Int>() }

    fun heights() = rows.map { heightById[id(it)] ?: 0 }

    /** How far the row at [index] is drawn from its own place. */
    fun shift(index: Int): Float {
        val from = drag.from ?: return 0f
        if (index == from) return drag.offset
        val heights = heights()
        val to = dropIndex(from, drag.offset, heights)
        return when (index) {
            in from + 1..to -> -heights[from].toFloat()
            in to until from -> heights[from].toFloat()
            else -> 0f
        }
    }

    fun drop() {
        val from = drag.from ?: return
        val heights = heights()
        val to = dropIndex(from, drag.offset, heights)
        if (to == from) {
            drag.from = null
            return
        }
        drag.offset = if (to > from) {
            heights.subList(from + 1, to + 1).sum().toFloat()
        } else {
            -heights.subList(to, from).sum().toFloat()
        }
        onMove(rows[from], rows[to])
    }

    Column(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            key(id(row)) {
                Column(
                    Modifier
                        .zIndex(if (drag.from == index) 1f else 0f)
                        .graphicsLayer { translationY = shift(index) }
                        .onSizeChanged { heightById[id(row)] = it.height },
                ) {
                    EditRow(
                        name(row),
                        nameModifier(row),
                        onMoveUp = rows.getOrNull(index - 1)?.let { { onMove(row, it) } },
                        onMoveDown = rows.getOrNull(index + 1)?.let { { onMove(row, it) } },
                        onRemove = { onRemove(row) },
                        Modifier.pointerInput(rows, index) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    drag.from = index
                                    drag.offset = 0f
                                },
                                onDragEnd = ::drop,
                                onDragCancel = { drag.from = null },
                            ) { _, amount -> drag.offset += amount }
                        },
                    )
                    below(row)
                }
            }
        }
    }
}

@Composable
private fun EditRow(
    name: String,
    nameModifier: Modifier,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onRemove: () -> Unit,
    handleModifier: Modifier,
) {
    val move = stringResource(R.string.edit_move, name)
    val remove = stringResource(R.string.edit_remove, name)
    val moves = listOfNotNull(
        onMoveUp?.let { accessibilityAction(stringResource(R.string.edit_move_up), it) },
        onMoveDown?.let { accessibilityAction(stringResource(R.string.edit_move_down), it) },
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Glyph(
            HANDLE,
            handleModifier.semantics {
                contentDescription = move
                customActions = moves
            },
        )
        Text(
            name,
            nameModifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            style = MaterialTheme.typography.bodyLarge,
        )
        Glyph(
            CROSS,
            Modifier.clickable(role = Role.Button, onClick = onRemove).semantics { contentDescription = remove },
        )
    }
}

private fun accessibilityAction(label: String, action: () -> Unit) = CustomAccessibilityAction(label) {
    action()
    true
}

@Composable
private fun Glyph(text: String, modifier: Modifier) =
    Box(modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            Modifier.clearAndSetSemantics {},
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }

/** Where the row at [from] lands when dragged by [offset]: past each row it covers more than half of. */
internal fun dropIndex(from: Int, offset: Float, heights: List<Int>): Int {
    val step = if (offset > 0) 1 else -1
    var to = from
    var rest = abs(offset)
    while (to + step in heights.indices && rest > heights[to + step] / 2f) {
        to += step
        rest -= heights[to]
    }
    return to
}
