package dev.milo.minimal.theme

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.random.Random

private val LETTER_SIZE = 14.dp

/** The parts of the scene that have a color of their own. */
internal enum class Ink { WAVES, FISH, BUBBLES, PLANTS, SAND }

private val WAVES = listOf(
    """_.-~"~-._.-~"~-.""",
    """ ~  ^ ~~   ^ ~  """,
    """   ~~     ~     """,
)

private val SEABED = """.:..,.:_.,:..:.,"""

/** All drawn for this app. A space is see-through. */
private val SWIMMERS = listOf(
    """
    |    .--'-.
    |\  /    o \
    | ><  ))   <
    |/  \______/
    """,
    """
    |><(((o>
    """,
    """
    | .---.
    |(     )
    | )()()(
    | ( )( )
    |  ) ( )
    """,
    """
    |   ><>
    |><>
    |    ><>
    """,
    """
    |<o)))><
    """,
    """
    |   .-'--.
    |  / o    \  /
    |  >   ((  ><
    |  \______/  \
    """,
    """
    | <><
    |     <><
    """,
).map { it.trimMargin().trim('\n').lines() }

private val CRAB = listOf("""(\/) oo (\/)""", """  \_(__)_/  """)

/** The [columns] by [rows] letters of a scene, in one full grid per ink. */
internal class SeaScene(private val columns: Int, private val rows: Int) {
    private val grids = Ink.entries.associateWith { List(rows) { CharArray(columns) { ' ' } } }

    /** The same scene each time, so nothing jumps when a page is drawn again. */
    private val random = Random(5)

    init {
        drawWaves()
        drawSeabed()
        drawSwimmers()
    }

    fun lines(ink: Ink) = grids.getValue(ink).map { it.concatToString() }

    private fun put(ink: Ink, column: Int, row: Int, letter: Char) {
        if (letter != ' ' && column in 0 until columns && row in 0 until rows) grids.getValue(ink)[row][column] = letter
    }

    private fun put(ink: Ink, column: Int, row: Int, sprite: List<String>) =
        sprite.forEachIndexed { y, line -> line.forEachIndexed { x, letter -> put(ink, column + x, row + y, letter) } }

    private fun drawWaves() = WAVES.forEachIndexed { row, wave ->
        for (column in 0 until columns) put(Ink.WAVES, column, row, wave[(column + 5 * row) % wave.length])
    }

    private fun drawSeabed() {
        for (column in 0 until columns) put(Ink.SAND, column, rows - 1, SEABED[column % SEABED.length])
        val tallest = (rows / 5).coerceIn(2, 9)
        var column = 1
        while (column < columns - 2) {
            repeat(random.nextInt(1, 4)) { stalk ->
                val height = random.nextInt(tallest / 2, tallest + 1)
                for (up in 1..height) put(Ink.PLANTS, column + 2 * stalk, rows - 1 - up, if ((up + stalk) % 2 == 0) '(' else ')')
            }
            column += random.nextInt(8, 15)
        }
        if (rows >= 30) {
            val left = (columns - CRAB[0].length) / 2
            for (y in CRAB.indices) for (x in CRAB[0].indices) grids.getValue(Ink.PLANTS)[rows - 3 + y].let {
                if (left + x in it.indices) it[left + x] = ' '
            }
            put(Ink.FISH, left, rows - 3, CRAB)
        }
    }

    /** One swimmer below the other, in turns in the left and the right half, each with bubbles over it. */
    private fun drawSwimmers() {
        val floor = rows - 2 - (rows / 5).coerceIn(2, 9)
        var row = WAVES.size + 1
        var index = 0
        while (true) {
            val swimmer = SWIMMERS[index % SWIMMERS.size]
            if (row + swimmer.size > floor) return
            val width = swimmer.maxOf { it.length }
            val room = (columns / 2 - width).coerceAtLeast(1)
            val left = random.nextInt(room) + if (index % 2 == 0) (columns / 2).coerceAtMost((columns - width).coerceAtLeast(0)) else 0
            put(Ink.FISH, left, row, swimmer)
            val other = (left + columns / 2) % columns.coerceAtLeast(1)
            for ((up, bubble) in "o.O".withIndex()) put(Ink.BUBBLES, other + up % 2, row + up, bubble)
            row += swimmer.size + 2
            index++
        }
    }
}

/** Paints the sea in the colors of [theme], with the waves below [top] and the seabed above [bottom]. */
internal fun Modifier.sea(theme: MinimalTheme, top: Int, bottom: Int, scale: Float = 1f) = drawWithCache {
    val water = themeColor(theme.colors.background).copy(alpha = 1f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = LETTER_SIZE.toPx() * scale
    }
    val lineHeight = paint.fontSpacing
    val columns = ceil(size.width / paint.measureText("~")).toInt()
    val rows = ((size.height - top - bottom) / lineHeight).toInt()
    val scene = SeaScene(columns, rows)
    val inks = Ink.entries.map { ink -> inkColor(theme, ink).compositeOver(water).toArgb() to scene.lines(ink) }
    // The seabed is right above [bottom]; what does not fill a line stays free over the waves.
    val firstLine = size.height - bottom - rows * lineHeight - paint.fontMetrics.ascent
    onDrawBehind {
        drawRect(water)
        drawIntoCanvas { canvas ->
            for ((color, lines) in inks) {
                paint.color = color
                lines.forEachIndexed { row, line ->
                    if (line.isNotBlank()) canvas.nativeCanvas.drawText(line, 0f, firstLine + row * lineHeight, paint)
                }
            }
        }
    }
}

private fun inkColor(theme: MinimalTheme, ink: Ink): Color {
    val colors = theme.colors
    return when (ink) {
        Ink.WAVES -> themeColor(colors.accent).copy(alpha = 0.8f)
        Ink.FISH -> themeColor(colors.dimText).copy(alpha = 0.9f)
        Ink.BUBBLES -> themeColor(colors.dimText).copy(alpha = 0.65f)
        Ink.PLANTS -> themeColor(colors.divider)
        Ink.SAND -> themeColor(colors.dimText).copy(alpha = 0.65f)
    }
}
