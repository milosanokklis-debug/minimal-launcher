package dev.milo.minimal.theme

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.MinimalApp
import dev.milo.minimal.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SAMPLE = "Minimal 12:34 Agqy"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFontTest {
    private val context = ApplicationProvider.getApplicationContext<MinimalApp>()
    private val shipped = AppFont.entries.filter { it.ordinal > AppFont.CONDENSED.ordinal }
    private val files = R.font::class.java.fields.map { it.name }.toSet()

    private fun paintOf(font: AppFont, weight: FontWeight = FontWeight.Light): Paint {
        val family: FontFamily = font.family(weight)
        val typeface = createFontFamilyResolver(context).resolve(family, weight).value as Typeface
        return Paint().apply { this.typeface = typeface; textSize = 100f }
    }

    @Test
    fun eachShippedFontHasLettersOfItsOwn() {
        val widths = shipped.associateWith { paintOf(it).measureText(SAMPLE) }

        assertEquals("$widths", shipped.size, widths.values.toSet().size)
        assertTrue("$widths", paintOf(AppFont.SANS).measureText(SAMPLE) !in widths.values)
    }

    @Test
    fun aHeavierWeightDrawsWiderLetters() {
        for (font in listOf(AppFont.FIGTREE, AppFont.LORA, AppFont.CAVEAT)) {
            val widths = listOf(FontWeight.Thin, FontWeight.Bold).map { paintOf(font, it).measureText(SAMPLE) }
            assertTrue("$font $widths", widths[0] < widths[1])
        }
    }

    @Test
    fun everyFontFileComesWithItsLicenceAndCredit() {
        assertEquals(files.size, shipped.size)
        assertEquals(files.map { "$it.txt" }.toSet(), context.assets.list("licenses").orEmpty().toSet())
        val credits = File("../CREDITS.md").readText()
        for (file in files) assertTrue(file, "`$file.ttf`" in credits)
    }

    @Test
    fun theThemeGuideAndTheSchemaNameEveryFont() {
        val guide = File("../docs/themes.md").readText()
        val schema = File("../docs/theme-schema.json").readText()
        for (font in AppFont.entries) {
            assertTrue(font.id, "| `${font.id}` |" in guide)
            assertTrue(font.id, Regex("\\b${font.id}\\b") in schema)
        }
    }
}
