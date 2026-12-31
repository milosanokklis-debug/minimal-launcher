package dev.milo.minimal.theme

import android.graphics.Color.HSVToColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlateColorsTest {
    private val grays = (0..255 step 15).map { Color(it, it, it) }
    private val vivid = (0 until 360 step 30).flatMap { hue ->
        listOf(0.4f, 1f).map { value -> Color(HSVToColor(floatArrayOf(hue.toFloat(), 1f, value))) }
    }
    private val anyColor = grays + vivid

    private fun theme(id: String) = (ThemeParser.parse(File("../themes/$id.json").readText()) as ParsedTheme.Valid).theme

    /** Checks all text against every pixel color that can be under the plate, whatever main color Android told. */
    private fun assertReadable(theme: MinimalTheme, ownText: Color?, wallpaper: Color?) {
        val colors = plateColorsOf(theme, ownText, wallpaper)
        for (pixel in anyColor) {
            val behind = colors.plate.compositeOver(pixel)
            for (text in listOf(colors.text, colors.dimText, colors.accent)) {
                val contrast = contrast(text, behind)
                assertTrue("${theme.id}, own $ownText, told $wallpaper, over $pixel: $text has $contrast", contrast >= 4.5f)
            }
        }
        // Menus and dialogs are filled with the plate's color.
        val menu = colors.plate.copy(alpha = 1f)
        for (text in listOf(colors.text, colors.dimText, colors.accent)) assertTrue(contrast(text, menu) >= 4.5f)
    }

    @Test
    fun allTextIsReadableOverAnyWallpaper() {
        for (wallpaper in anyColor + null) assertReadable(theme("wallpaper"), ownText = null, wallpaper)
    }

    @Test
    fun anyTextColorOfTheUserIsReadable() {
        for (id in listOf("wallpaper", "aquatic")) for (own in anyColor) for (wallpaper in listOf(null, Color.White, Color.Black)) {
            assertReadable(theme(id), own, wallpaper)
            assertEquals("the user's color stays", own, plateColorsOf(theme(id), own, wallpaper).text)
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
    fun textOfTheAquaticThemeIsReadableOnItsWater() {
        val aquatic = theme("aquatic")

        assertReadable(aquatic, ownText = null, wallpaper = Color.White)
        val colors = plateColorsOf(aquatic, ownText = null, wallpaper = Color.White)
        assertEquals("the plate looks like the water", themeColor("#04203D"), colors.plate)
        assertEquals(themeColor(aquatic.colors.text), colors.text)
        assertEquals(themeColor(aquatic.colors.accent), colors.accent)
    }

    @Test
    fun platesFollowTheWallpaperAndLetItShowThrough() {
        fun colors(wallpaper: Color?) = plateColorsOf(theme("wallpaper"), ownText = null, wallpaper)

        assertEquals(Color.Black.copy(alpha = 0.7f), colors(Color.Black).plate)
        assertEquals(Color.White.copy(alpha = 0.7f), colors(Color.White).plate)
        assertEquals("not known", colors(Color.Black), colors(null))
        assertEquals(Color.Black, colors(Color.White).text)
    }
}
