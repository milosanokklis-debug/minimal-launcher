package dev.milo.minimal.theme

import android.graphics.Color.HSVToColor
import androidx.compose.ui.graphics.Color
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackdropColorsTest {
    private val grays = (0..255 step 15).map { Color(it, it, it) }
    private val vivid = (0 until 360 step 30).flatMap { hue ->
        listOf(0.4f, 1f).map { value -> Color(HSVToColor(floatArrayOf(hue.toFloat(), 1f, value))) }
    }
    private val anyColor = grays + vivid

    private fun theme(id: String) = (ThemeParser.parse(File("../themes/$id.json").readText()) as ParsedTheme.Valid).theme

    /** Checks all text on what fills menus and dialogs, and is behind each text over a drawing. */
    private fun assertReadable(theme: MinimalTheme, ownText: Color?, wallpaper: Color?) {
        val colors = backdropColorsOf(theme, ownText, wallpaper)
        assertEquals(1f, colors.solid.alpha)
        for (text in listOf(colors.text, colors.accent)) {
            val contrast = contrast(text, colors.solid)
            assertTrue("${theme.id}, own $ownText, told $wallpaper: $text has $contrast", contrast >= 4.5f)
        }
        assertTrue("dim", contrast(colors.dimText, colors.solid) >= if (ownText == null) 4.5f else 3f)
    }

    @Test
    fun allTextIsReadableOnMenusAndPlates() {
        for (id in listOf("wallpaper", "aquatic")) for (own in anyColor + null) for (wallpaper in anyColor + null) {
            assertReadable(theme(id), own, wallpaper)
            if (own != null) assertEquals("the user's color stays", own, backdropColorsOf(theme(id), own, wallpaper).text)
        }
    }

    @Test
    fun themesOfUsersAreReadableToo() {
        for (color in listOf("#777777", "#767676", "#00FF00", "#40FFFFFF", "#0000FF")) {
            val colors = ThemeColors(color, color, color, color, color)
            for (backdrop in listOf(ThemeBackdrop.WALLPAPER, ThemeBackdrop.AQUATIC)) {
                val theme = MinimalTheme.BuiltIn.copy(colors = colors, backdrop = backdrop)
                for (wallpaper in listOf(null, Color.White, Color.Black)) assertReadable(theme, ownText = null, wallpaper)
            }
        }
    }

    @Test
    fun theAquaticThemeKeepsItsColors() {
        val aquatic = theme("aquatic")

        val colors = backdropColorsOf(aquatic, ownText = null, wallpaper = Color.White)

        assertEquals("the plate looks like the water", themeColor(aquatic.colors.background), colors.solid)
        assertEquals(themeColor(aquatic.colors.text), colors.text)
        assertEquals(themeColor(aquatic.colors.accent), colors.accent)
    }

    @Test
    fun textOverTheWallpaperSuitsItUntilTheUserChooses() {
        fun colors(own: Color?, wallpaper: Color?) = backdropColorsOf(theme("wallpaper"), own, wallpaper)

        assertEquals(Color.White, colors(null, Color.Black).text)
        assertEquals(Color.Black, colors(null, Color.White).text)
        assertEquals("not known", colors(null, Color.Black), colors(null, null))
        val amber = themeColor("#FFB300")
        assertEquals(colors(amber, Color.Black), colors(amber, Color.White))
        assertEquals("buttons have the color too", amber, colors(amber, Color.White).accent)
    }
}
