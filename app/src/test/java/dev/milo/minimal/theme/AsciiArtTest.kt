package dev.milo.minimal.theme

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Typeface
import android.util.SizeF
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The checks for the drawing of every theme that has one, on many screens. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AsciiArtTest(private val backdrop: ThemeBackdrop) {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val art = AsciiArt.parse(context.assets.open("art/${backdrop.art}.txt").bufferedReader().use { it.readText() })
    private val theme = File("../themes").listFiles { file -> file.extension == "json" }.orEmpty()
        .map { (ThemeParser.parse(it.readText()) as ParsedTheme.Valid).theme }
        .first { it.backdrop == backdrop }

    /** Width and height in dp: phones, a phone in split screen, a foldable, a tablet and a theme preview. */
    private val screens = listOf(
        320 to 480, 360 to 640, 411 to 891, 411 to 1005, 480 to 853, 411 to 280, 344 to 882, 690 to 829, 800 to 1280, 620 to 218,
    ).flatMap { (width, height) -> listOf(width to height, height to width) }

    /** What a phone may have as "monospace". The space of both is much narrower than their `~`. */
    private val unequalFonts = listOf(Typeface.SANS_SERIF, Typeface.SERIF)

    private fun draw(width: Int, height: Int, density: Float, typeface: Typeface = Typeface.MONOSPACE, art: AsciiArt = this.art): Bitmap {
        fun px(dp: Number) = (dp.toFloat() * density)
        return drawAscii(art, theme, typeface, px(width).toInt(), px(height).toInt(), SizeF(px(4.6), px(8.4)), px(7.4))
    }

    /** How many of 10 parts along each side, one tenth of the screen deep, have letters. */
    private fun filledPartsOfEachSide(screen: Bitmap): Map<String, Int> {
        val empty = themeColor(theme.colors.background).toArgb()
        fun hasInk(left: Int, top: Int, width: Int, height: Int): Boolean {
            val pixels = IntArray(width * height).also { screen.getPixels(it, 0, width, left, top, width, height) }
            return pixels.any { it != empty }
        }
        val w = screen.width / 10
        val h = screen.height / 10
        return mapOf(
            "left" to (0..9).count { hasInk(0, it * h, w, h) },
            "right" to (0..9).count { hasInk(screen.width - w, it * h, w, h) },
            "top" to (0..9).count { hasInk(it * w, 0, w, h) },
            "bottom" to (0..9).count { hasInk(it * w, screen.height - h, w, h) },
        )
    }

    private fun assertFull(what: String, screen: Bitmap) {
        val sides = filledPartsOfEachSide(screen)
        assertTrue("$what: $sides", sides.values.all { it >= 4 })
    }

    @Test
    fun itReachesAllFourSidesOfEveryScreen() {
        for ((width, height) in screens) assertFull("$width x $height dp", draw(width, height, density = 1f))
        for (density in listOf(0.75f, 1.5f, 2.625f, 3.5f)) assertFull("density $density", draw(411, 891, density))
    }

    /** What squeezed the older drawing to the left on phones whose monospace font has narrow spaces. */
    @Test
    fun aFontWithUnequalLettersMovesNothing() {
        fun places(typeface: Typeface): List<Boolean> {
            val screen = draw(411, 891, density = 2f, typeface)
            val empty = themeColor(theme.colors.background).toArgb()
            return (0 until 20).flatMap { y -> (0 until 20).map { x ->
                val width = screen.width / 20
                val height = screen.height / 20
                val pixels = IntArray(width * height).also { screen.getPixels(it, 0, width, x * width, y * height, width, height) }
                pixels.count { it != empty } > pixels.size / 50
            } }
        }
        val equal = places(Typeface.MONOSPACE)
        for (unequal in unequalFonts) {
            val moved = equal.zip(places(unequal)).count { (one, other) -> one != other }
            assertTrue("$moved of 400 parts differ", moved < 40)
        }
        for (unequal in unequalFonts) for ((width, height) in screens) {
            assertFull("unequal letters on $width x $height dp", draw(width, height, density = 1f, unequal))
        }
    }

    @Test
    fun columnsStayInLineInAFontWithUnequalLetters() {
        val bars = AsciiArt(listOf(listOf("      |", "~~~~~~|", "i i i |", "oooooo|")))
        for (unequal in unequalFonts) {
            val screen = draw(411, 891, density = 2f, unequal, bars)
            val empty = themeColor(theme.colors.background).toArgb()
            val rows = (891 / 8.4).roundToInt()
            val columns = (411 / 4.6).roundToInt()
            val lastPlace = screen.width - screen.width / columns
            val first = (rows * 0.36f).toInt()
            val inkOfBars = (first until first + bars.pieces.single().size).map { row ->
                val middle = ((row + 0.5f) * screen.height / rows).toInt()
                (lastPlace + 2 until screen.width).filter { screen.getPixel(it, middle) != empty }
            }
            assertTrue("no bars at the right edge", inkOfBars.first().isNotEmpty())
            assertEquals("the bars are not in line", 1, inkOfBars.toSet().size)
        }
    }

    @Test
    fun aTextTakesWholeLettersAndTheShortRestsBetweenTexts() {
        val grid = ArtGrid(100, 200, SizeF(10f, 10f))
        val texts = listOf(Rect(12f, 11f, 48f, 19f), Rect(12f, 51f, 48f, 59f), Rect(12f, 111f, 48f, 120f))
        val rows = freePlaces(grid, texts).map { row -> row.joinToString("") { if (it) "x" else "." } }

        val besideText = ".xxxx....."
        val open = ".........."
        assertEquals(listOf(open) + List(5) { besideText } + List(5) { open } + besideText + List(8) { open }, rows)
    }

    @Test
    fun thePiecesAreAsciiAndFitASmallPhone() {
        for ((index, piece) in art.pieces.withIndex()) {
            assertTrue("piece $index is empty", piece.any(String::isNotBlank))
            assertTrue("piece $index has other letters than ASCII", piece.all { line -> line.all { it in ' '..'~' } })
            assertTrue("piece $index is wider than 69 letters, a phone 320 dp wide", piece.all { it.length <= 69 })
        }
    }

    @Test
    fun aTinySceneDoesNotFail() {
        for (columns in 0..12) for (rows in 0..12) assertEquals(rows, AsciiScene(art, columns, rows).lines().size)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun drawings() = ThemeBackdrop.entries.filter { it.art != null }.map { arrayOf(it) }
    }
}
