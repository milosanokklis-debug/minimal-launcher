package dev.milo.minimal.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.MinimalApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeMappingTest {
    private val base = MinimalTheme.BuiltIn
    private val theme = base.copy(
        colors = ThemeColors(
            background = "#80010203",
            text = "#040506",
            dimText = "#070809",
            accent = "#0A0B0C",
            divider = "#0D0E0F",
        ),
        font = ThemeFont("serif", ThemeWeight.BOLD, labelSp = 11f, headerSp = 12f, clockSp = 13f, dateSp = 14f),
    )

    private fun withBackground(color: String, mode: BackgroundMode) =
        base.copy(colors = base.colors.copy(background = color), backgroundMode = mode)

    @Test
    fun colorsBecomeTheColorScheme() {
        val scheme = colorSchemeOf(theme)

        assertEquals(Color(0x80010203), scheme.background)
        assertEquals(Color(0x80010203), scheme.surface)
        assertEquals(Color(0xFF0A0B0C), scheme.primary)
        assertEquals(Color(0xFF040506), scheme.onBackground)
        assertEquals(Color(0xFF040506), scheme.onSurface)
        assertEquals(Color(0xFF070809), scheme.onSurfaceVariant)
        assertEquals(Color(0xFF0D0E0F), scheme.outline)
    }

    @Test
    fun fontBecomesTheTypography() {
        fun style(size: Int) =
            TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = size.sp)

        with(typographyOf(theme)) {
            for (label in listOf(bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall)) {
                assertEquals(style(11), label)
            }
            for (title in listOf(titleLarge, titleMedium, titleSmall)) assertEquals(style(12), title)
            for (clock in listOf(displayLarge, displayMedium, displaySmall)) assertEquals(style(13), clock)
            for (date in listOf(headlineLarge, headlineMedium, headlineSmall)) assertEquals(style(14), date)
        }
    }

    @Test
    fun familyAndWeightNamesPickTheFont() {
        fun displayed(family: String, weight: ThemeWeight = ThemeWeight.LIGHT) =
            typographyOf(base.copy(font = base.font.copy(family = family, weight = weight))).displayLarge

        assertEquals(FontFamily.SansSerif, displayed("sans").fontFamily)
        assertEquals(FontFamily.Monospace, displayed("mono").fontFamily)
        assertEquals(FontFamily.SansSerif, displayed("comic").fontFamily)
        assertEquals(
            FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Light)),
            displayed("condensed").fontFamily,
        )
        assertEquals(
            listOf(FontWeight.Thin, FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.Bold),
            ThemeWeight.entries.map { displayed("sans", it).fontWeight },
        )
    }

    @Test
    fun solidBackgroundIsOpaque() {
        assertEquals(Color(0xFF102030), homeBackgroundOf(withBackground("#102030", BackgroundMode.SOLID)))
        assertEquals(Color(0xFF102030), homeBackgroundOf(withBackground("#40102030", BackgroundMode.SOLID)))
    }

    @Test
    fun wallpaperBackgroundIsATint() {
        assertEquals(
            Color(0xFF102030).copy(alpha = 0.5f),
            homeBackgroundOf(withBackground("#102030", BackgroundMode.WALLPAPER)),
        )
        assertEquals(Color(0x40102030), homeBackgroundOf(withBackground("#40102030", BackgroundMode.WALLPAPER)))
        assertEquals(Color(0xFF102030), homeBackgroundOf(withBackground("#FF102030", BackgroundMode.WALLPAPER)))
    }

    @Test
    fun onlyALightBackgroundIsLight() {
        assertTrue(hasLightBackground(withBackground("#FAFAF5", BackgroundMode.SOLID)))
        assertFalse(hasLightBackground(withBackground("#202020", BackgroundMode.SOLID)))
        assertFalse(hasLightBackground(base))
    }

    @Test
    fun theAppHoldsTheRegistry() {
        val app = ApplicationProvider.getApplicationContext<MinimalApp>()

        assertEquals(base, app.themes.active.value)
    }
}
