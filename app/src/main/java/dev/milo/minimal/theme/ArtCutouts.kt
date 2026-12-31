package dev.milo.minimal.theme

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.DpSize
import kotlin.math.ceil
import kotlin.math.floor

/** Fewer letters than this between two texts look like a mistake, not like a part of the drawing. */
private const val SMALLEST_REST = 4

/** A box that ends this close to a letter, in parts of its place, does not touch it. */
private const val TOLERANCE = 0.02f

/** Where the texts of a page with a drawing are, in pixels of the page: there the drawing leaves room. */
internal class ArtCutouts {
    val boxes = mutableStateMapOf<Any, Rect>()
}

/**
 * Which places of [grid] have no letter because of [boxes]: every place that a box touches, so that no letter is cut in
 * half, and the short rests between them.
 */
internal fun freePlaces(grid: ArtGrid, boxes: Collection<Rect>): List<BooleanArray> {
    val free = List(grid.rows) { BooleanArray(grid.columns) }
    for (box in boxes) {
        val columns = placesOf(box.left, box.right, grid.placeWidth, grid.columns)
        for (row in placesOf(box.top, box.bottom, grid.placeHeight, grid.rows)) for (column in columns) free[row][column] = true
    }
    for (column in 0 until grid.columns) forEachShortRest(grid.rows, { free[it][column] }) { free[it][column] = true }
    for (row in free) forEachShortRest(grid.columns, { row[it] }) { row[it] = true }
    return free
}

private fun placesOf(start: Float, end: Float, size: Float, count: Int) =
    floor(start / size + TOLERANCE).toInt().coerceAtLeast(0) until ceil(end / size - TOLERANCE).toInt().coerceAtMost(count)

private inline fun forEachShortRest(count: Int, isFree: (Int) -> Boolean, action: (Int) -> Unit) {
    var lastFree = -1
    for (index in 0 until count) {
        if (!isFree(index)) continue
        if (lastFree >= 0 && index - lastFree <= SMALLEST_REST) for (rest in lastFree + 1 until index) action(rest)
        lastFree = index
    }
}

/** Marks the page that [cutouts] are of. */
internal data class ArtPageElement(private val cutouts: ArtCutouts) : ModifierNodeElement<ArtPageNode>() {
    override fun create() = ArtPageNode(cutouts)

    override fun update(node: ArtPageNode) {
        node.cutouts = cutouts
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "artPage"
    }
}

internal class ArtPageNode(var cutouts: ArtCutouts) : Modifier.Node(), TraversableNode, LayoutAwareModifierNode {
    override val traverseKey: Any = ArtPageNode
    var coordinates: LayoutCoordinates? = null
        private set

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    companion object
}

/** Keeps the drawing of the page away from this layout and [outset] around it. */
internal data class ArtCutoutElement(private val outset: DpSize) : ModifierNodeElement<ArtCutoutNode>() {
    override fun create() = ArtCutoutNode(outset)

    override fun update(node: ArtCutoutNode) {
        node.outset = outset
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "artCutout"
    }
}

internal class ArtCutoutNode(var outset: DpSize) : Modifier.Node(), GlobalPositionAwareModifierNode {
    private var cutouts: ArtCutouts? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val page = findNearestAncestor(ArtPageNode) as? ArtPageNode
        if (page?.cutouts !== cutouts) forget()
        val box = page?.coordinates?.takeIf { it.isAttached }?.localBoundingBoxOf(coordinates)
        if (box == null || box.isEmpty) return forget()
        cutouts = page.cutouts
        val (x, y) = with(requireDensity()) { outset.width.toPx() to outset.height.toPx() }
        page.cutouts.boxes[this] = Rect(box.left - x, box.top - y, box.right + x, box.bottom + y)
    }

    private fun forget() {
        cutouts?.boxes?.remove(this)
        cutouts = null
    }

    override fun onDetach() = forget()
}
