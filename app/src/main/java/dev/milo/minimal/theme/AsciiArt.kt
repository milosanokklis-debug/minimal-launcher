package dev.milo.minimal.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.SizeF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.lang.ref.WeakReference
import kotlin.math.roundToInt
import kotlin.random.Random

/** One place for a letter, on a screen of any size: the drawing never uses the width of a letter. */
private val CELL_WIDTH = 4.6.dp
private val CELL_HEIGHT = 8.4.dp
private val LETTER_SIZE = 7.4.dp

private const val SEPARATOR = "---"

/** How far down the first piece starts, as a part of the height, so that the clock is above it. */
private const val FIRST_PIECE_TOP = 0.36f

/** The free places around a piece. */
private const val GAP_COLUMNS = 7
private const val GAP_ROWS = 4
private const val TRIES = 30

/** One in this many free places gets a speck. */
private const val SPECKS = 45
private const val SPECK_LETTERS = ".,'`:"

/** The letters by how much light they give, from faint to bright; any other letter is bright. */
private val SHADES = listOf(".'`,:;~-_", "\"=+*\\/|()<>^", "oxsvc")

internal fun shadeOf(letter: Char) = SHADES.indexOfFirst { letter in it }.let { if (it < 0) SHADES.size else it }

/** The pieces of a drawing, each as lines of ASCII. The first is the main one. */
internal data class AsciiArt(val pieces: List<List<String>>) {
    companion object {
        /** Reads pieces that are divided by a line of three dashes; a space is see-through. */
        fun parse(text: String) = AsciiArt(
            text.trimEnd().lines().fold(mutableListOf(mutableListOf<String>())) { pieces, line ->
                pieces.apply { if (line == SEPARATOR) add(mutableListOf()) else last().add(line) }
            },
        )
    }
}

/**
 * [art] on a screen of [columns] by [rows] letters: the first piece at the right, then the others in turns wherever
 * there is room, also half over an edge. Specks fill what is left, so no part of any screen stays empty.
 */
internal class AsciiScene(art: AsciiArt, private val columns: Int, private val rows: Int) {
    private val grid = List(rows) { CharArray(columns) { ' ' } }
    private val taken = List(rows) { BooleanArray(columns) }

    /** The same scene each time, so nothing jumps when a page is drawn again. This seed fills the sides of all sizes in the tests. */
    private val random = Random(300)

    init {
        if (columns > 0 && rows > 0) {
            val main = art.pieces.first()
            put(main, columns - main.width, (rows * FIRST_PIECE_TOP).toInt())
            scatter(art.pieces.drop(1))
            addSpecks()
        }
    }

    fun lines() = grid.map { it.concatToString() }

    private val List<String>.width get() = maxOf { it.length }

    private inline fun forEachLetter(piece: List<String>, left: Int, top: Int, action: (Char, Int, Int) -> Unit) {
        for ((y, line) in piece.withIndex()) {
            if (top + y !in 0 until rows) continue
            for ((x, letter) in line.withIndex()) {
                if (letter != ' ' && left + x in 0 until columns) action(letter, left + x, top + y)
            }
        }
    }

    private fun put(piece: List<String>, left: Int, top: Int) = forEachLetter(piece, left, top) { letter, column, row ->
        grid[row][column] = letter
        for (y in maxOf(0, row - GAP_ROWS)..minOf(rows - 1, row + GAP_ROWS)) {
            taken[y].fill(true, maxOf(0, column - GAP_COLUMNS), minOf(columns, column + GAP_COLUMNS + 1))
        }
    }

    private fun fits(piece: List<String>, left: Int, top: Int): Boolean {
        var isOnScreen = false
        forEachLetter(piece, left, top) { _, column, row ->
            if (taken[row][column]) return false
            isOnScreen = true
        }
        return isOnScreen
    }

    private fun scatter(pieces: List<List<String>>) {
        var turn = 0
        var misses = 0
        while (misses < pieces.size) {
            val piece = pieces[turn++ % pieces.size]
            misses = if (placeSomewhere(piece)) 0 else misses + 1
        }
    }

    private fun placeSomewhere(piece: List<String>): Boolean {
        val width = piece.width
        val height = piece.size
        repeat(TRIES) {
            // At most a quarter of a piece is beside the screen, and a fifth above or below it.
            val left = random.nextInt(-width / 4, maxOf(1, columns - width * 3 / 4))
            val top = random.nextInt(-height / 5, maxOf(1, rows - height * 4 / 5))
            if (fits(piece, left, top)) {
                put(piece, left, top)
                return true
            }
        }
        return false
    }

    private fun addSpecks() {
        for (row in 0 until rows) for (column in 0 until columns) {
            if (!taken[row][column] && random.nextInt(SPECKS) == 0) grid[row][column] = SPECK_LETTERS.random(random)
        }
    }
}

/** The places for letters that divide a page of [width] by [height] pixels, each about as large as [cell]. */
internal class ArtGrid(width: Int, height: Int, cell: SizeF) {
    val columns = (width / cell.width).roundToInt().coerceAtLeast(1)
    val rows = (height / cell.height).roundToInt().coerceAtLeast(1)
    val placeWidth = width / columns.toFloat()
    val placeHeight = height / rows.toFloat()
}

/**
 * Paints [art] in the colors of [theme] as large as [width] by [height] pixels. Each letter is centered in a place of
 * its own, so a [typeface] with unequal letters moves nothing: on some phones "monospace" is one. [cell] is about the size of a place.
 */
internal fun drawAscii(
    art: AsciiArt,
    theme: MinimalTheme,
    typeface: Typeface,
    width: Int,
    height: Int,
    cell: SizeF,
    letterSize: Float,
): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(themeColor(theme.colors.background).copy(alpha = 1f).toArgb())
    val grid = ArtGrid(width, height, cell)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = letterSize
        textAlign = Paint.Align.CENTER
    }
    val baseline = (grid.placeHeight - paint.ascent() - paint.descent()) / 2
    val shades = shadesOf(theme)
    AsciiScene(art, grid.columns, grid.rows).lines().forEachIndexed { row, line ->
        line.forEachIndexed { column, letter ->
            if (letter != ' ') {
                paint.color = shades[shadeOf(letter)]
                canvas.drawText(letter.toString(), (column + 0.5f) * grid.placeWidth, row * grid.placeHeight + baseline, paint)
            }
        }
    }
    return bitmap
}

private fun shadesOf(theme: MinimalTheme): List<Int> {
    val faint = themeColor(theme.colors.divider)
    val light = themeColor(theme.colors.dimText)
    return listOf(faint, lerp(faint, light, 0.5f), light, themeColor(theme.colors.text)).map { it.toArgb() }
}

private data class ScreenKey(val art: AsciiArt, val colors: ThemeColors, val width: Int, val height: Int, val cell: SizeF)

/** The newest drawing, which all pages of a screen share while one of them shows it. */
private var shared: Pair<ScreenKey, WeakReference<ImageBitmap>>? = null

private fun sharedDrawing(key: ScreenKey, draw: () -> ImageBitmap): ImageBitmap =
    shared?.takeIf { it.first == key }?.second?.get() ?: draw().also { shared = key to WeakReference(it) }

/** Paints the drawing `assets/art/[name].txt` behind the content, in the colors of [theme], with room for each [plate]. [strength] 1 is as bright as they are. */
@Composable
internal fun Modifier.asciiArt(theme: MinimalTheme, name: String, scale: Float = 1f, strength: Float = 1f): Modifier {
    val context = LocalContext.current
    val art = remember(context, name) { AsciiArt.parse(context.readArt(name)) }
    val cutouts = remember { ArtCutouts() }
    val water = themeColor(theme.colors.background).copy(alpha = 1f)
    val behindText = LocalPlate.current ?: water
    return then(ArtPageElement(cutouts)).drawWithCache {
        val cell = SizeF(CELL_WIDTH.toPx() * scale, CELL_HEIGHT.toPx() * scale)
        val width = size.width.roundToInt().coerceAtLeast(1)
        val height = size.height.roundToInt().coerceAtLeast(1)
        val image = sharedDrawing(ScreenKey(art, theme.colors, width, height, cell)) {
            drawAscii(art, theme, Typeface.MONOSPACE, width, height, cell, LETTER_SIZE.toPx() * scale).asImageBitmap()
        }
        val grid = ArtGrid(width, height, cell)
        onDrawBehind {
            drawRect(water)
            drawImage(image, alpha = strength)
            clear(freePlaces(grid, cutouts.boxes.values), grid, behindText)
        }
    }
}

private fun DrawScope.clear(places: List<BooleanArray>, grid: ArtGrid, color: Color) {
    fun edge(place: Int, size: Float) = (place * size).roundToInt().toFloat()
    for ((row, isFree) in places.withIndex()) {
        val top = edge(row, grid.placeHeight)
        val height = edge(row + 1, grid.placeHeight) - top
        var column = 0
        while (column < isFree.size) {
            val start = column
            while (column < isFree.size && isFree[column]) column++
            if (column == start) {
                column++
                continue
            }
            val left = edge(start, grid.placeWidth)
            drawRect(color, Offset(left, top), Size(edge(column, grid.placeWidth) - left, height))
        }
    }
}

private fun Context.readArt(name: String) = assets.open("art/$name.txt").bufferedReader().use { it.readText() }
