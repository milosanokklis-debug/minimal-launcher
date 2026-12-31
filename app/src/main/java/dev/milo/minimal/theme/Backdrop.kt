package dev.milo.minimal.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils

/** A little above [READABLE], because the screen rounds the mixed colors. */
private const val SAFE = READABLE + 0.1f

/** From 60% on, a black or white plate is on its own side of any text, whatever is under it. 70% leaves room for dim text. */
private val PLATE_PERCENTS = 70..100

internal val PLATE_OUTSET = DpSize(8.dp, 3.dp)
private val PLATE_CORNER = 6.dp

private const val PREVIEW_SCALE = 0.55f

/** How much of a drawing is hidden behind the bars of Android. */
private const val BAR_VEIL = 0.8f

/** How bright a drawing is on a page full of text. Its remains between the texts would look like text themselves. */
private const val QUIET = 0.4f

private const val OUTLINE_ALPHA = 0.5f

/** What [Modifier.plate] paints behind a text; null in themes without a backdrop. */
internal val LocalPlate = staticCompositionLocalOf<Color?> { null }

/** The main color of the phone's wallpaper, null while it is not known. */
internal val LocalWallpaperColor = staticCompositionLocalOf<Color?> { null }

/** The colors of text over a backdrop; each is readable on [plate], whatever is under that. */
internal data class PlateColors(val plate: Color, val text: Color, val dimText: Color, val accent: Color)

/**
 * Draws [content] of any page over the active theme's backdrop. [ownText] is the text color the user chose, if any, and
 * [wallpaper] the main color of the phone's wallpaper, null when it is not known. Changes nothing without a backdrop.
 */
@Composable
fun BackdropProvider(ownText: Color?, wallpaper: Color?, content: @Composable () -> Unit) {
    val theme = LocalMinimalTheme.current
    val colors = remember(theme, ownText, wallpaper) {
        if (theme.backdrop == ThemeBackdrop.NONE) null else plateColorsOf(theme, ownText, wallpaper)
    }
    CompositionLocalProvider(LocalPlate provides colors?.plate, LocalWallpaperColor provides wallpaper) {
        // One call for all themes: with a branch, picking another theme would throw away the state of the open page.
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.let { if (colors == null) it else it.over(colors) },
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

private fun ColorScheme.over(colors: PlateColors): ColorScheme {
    val solid = colors.plate.copy(alpha = 1f)
    return copy(
        primary = colors.accent,
        onPrimary = solid,
        background = solid,
        onBackground = colors.text,
        surface = solid,
        onSurface = colors.text,
        onSurfaceVariant = colors.dimText,
        outline = colors.text.copy(alpha = OUTLINE_ALPHA),
    )
}

/**
 * Android tells at most the main colors of a wallpaper, never what is behind one word. So [wallpaper] only picks dark
 * or light plates, and the plate is opaque enough for black and for white under it, and so for all between.
 */
internal fun plateColorsOf(theme: MinimalTheme, ownText: Color?, wallpaper: Color?): PlateColors {
    val themeText = themeColor(theme.colors.text).copy(alpha = 1f)
    val background = themeColor(theme.colors.background).copy(alpha = 1f)
    val overWallpaper = theme.backdrop == ThemeBackdrop.WALLPAPER
    val text = when {
        ownText != null -> ownText.copy(alpha = 1f)
        overWallpaper && wallpaper != null && contrast(oppositeOf(themeText), wallpaper) > contrast(themeText, wallpaper) ->
            oppositeOf(themeText)
        else -> themeText
    }
    val plate = when {
        overWallpaper -> seeThroughPlate(text)
        contrast(text, background) >= SAFE -> background
        else -> oppositeOf(text)
    }
    return PlateColors(
        plate,
        text,
        dimText = readableOn(plate, themeColor(theme.colors.dimText)),
        accent = readableOn(plate, themeColor(theme.colors.accent)),
    )
}

private fun seeThroughPlate(text: Color): Color {
    val solid = oppositeOf(text)
    val percent = PLATE_PERCENTS.firstOrNull { leastContrast(text, solid.copy(alpha = it / 100f)) >= SAFE } ?: 100
    return solid.copy(alpha = percent / 100f)
}

/** The contrast of [text] on [plate] over whatever makes it hardest to read. */
internal fun leastContrast(text: Color, plate: Color) =
    minOf(contrast(text, plate.compositeOver(Color.Black)), contrast(text, plate.compositeOver(Color.White)))

/** [color], made lighter on a dark [plate] or darker on a light one until it is readable; its hue stays. */
private fun readableOn(plate: Color, color: Color): Color {
    val end = oppositeOf(plate.copy(alpha = 1f))
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }
    val step = if (end == Color.White) 1 else -1
    var percent = (hsl[2] * 100).toInt()
    var readable = color.copy(alpha = 1f)
    while (leastContrast(readable, plate) < SAFE) {
        percent += step
        if (percent !in 1..99) return end
        hsl[2] = percent / 100f
        readable = Color(ColorUtils.HSLToColor(hsl))
    }
    return readable
}

/** Whether the icons of the status bar have to be dark on this page. */
@Composable
internal fun hasLightPage(): Boolean {
    val theme = LocalMinimalTheme.current
    val plate = LocalPlate.current.takeIf { theme.backdrop == ThemeBackdrop.WALLPAPER }
    return if (plate == null) hasLightBackground(theme) else plate.luminance() > 0.5f
}

/** What a whole page has behind it: the theme's backdrop, or [color] when it has none. A drawing is faint if [isQuiet]. */
@Composable
internal fun Modifier.page(color: Color, isQuiet: Boolean = false): Modifier {
    val theme = LocalMinimalTheme.current
    val art = theme.backdrop.art
    return when {
        art != null -> asciiArt(theme, art, strength = if (isQuiet) QUIET else 1f)
            .fadedBehindBars(themeColor(theme.colors.background).copy(alpha = BAR_VEIL))
        theme.backdrop == ThemeBackdrop.WALLPAPER -> barPlates()
        else -> background(color)
    }
}

/** Paints [veil] behind Android's status and navigation bars, so that a drawing does not hide their icons. */
@Composable
private fun Modifier.fadedBehindBars(veil: Color): Modifier {
    val density = LocalDensity.current
    val top = WindowInsets.systemBars.getTop(density).toFloat()
    val bottom = WindowInsets.systemBars.getBottom(density).toFloat()
    return drawBehind {
        drawRect(veil, size = Size(size.width, top))
        drawRect(veil, Offset(0f, size.height - bottom), Size(size.width, bottom))
    }
}

/** [page] for the small home screen in the theme list. It cuts a hole to the wallpaper in the page it is on. */
@Composable
internal fun Modifier.previewPage(color: Color): Modifier {
    val theme = LocalMinimalTheme.current
    val art = theme.backdrop.art
    return when {
        art != null -> asciiArt(theme, art, PREVIEW_SCALE)
        theme.backdrop == ThemeBackdrop.WALLPAPER -> drawBehind { drawRect(Color.Transparent, blendMode = BlendMode.Clear) }
        else -> background(color)
    }
}

/** Keeps a drawing away from a widget, whose thin parts would get lost in it. */
@Composable
internal fun Modifier.clearOfArt(): Modifier =
    if (LocalMinimalTheme.current.backdrop.art == null) this else then(ArtCutoutElement(DpSize.Zero))

/** Keeps Android's own icons at the edges of the screen visible over the wallpaper. */
@Composable
private fun Modifier.barPlates(): Modifier {
    val plate = LocalPlate.current ?: return this
    val bars = WindowInsets.systemBars
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val top = bars.getTop(density).toFloat()
    val bottom = bars.getBottom(density).toFloat()
    val left = bars.getLeft(density, direction).toFloat()
    val right = bars.getRight(density, direction).toFloat()
    return drawBehind {
        val between = size.height - top - bottom
        drawRect(plate, size = Size(size.width, top))
        drawRect(plate, Offset(0f, size.height - bottom), Size(size.width, bottom))
        drawRect(plate, Offset(0f, top), Size(left, between))
        drawRect(plate, Offset(size.width - right, top), Size(right, between))
    }
}

/** Over a drawing, the plates of two rows meet, so nothing of it is left between them. */
@Composable
private fun pageOutset(): DpSize {
    val theme = LocalMinimalTheme.current
    val gap = theme.spacing.rowDp.dp
    if (theme.backdrop.art == null) return PLATE_OUTSET
    return DpSize(gap.coerceIn(PLATE_OUTSET.width, 12.dp), maxOf(PLATE_OUTSET.height, gap / 2))
}

/**
 * Over a backdrop, makes the text in this layout readable, also [outset] around it: with a filled shape over the
 * wallpaper, and with a gap in the drawing over a drawing. Every text on a page needs it.
 */
@Composable
internal fun Modifier.plate(outset: DpSize = pageOutset()): Modifier {
    val color = LocalPlate.current ?: return this
    if (LocalMinimalTheme.current.backdrop.art != null) return then(ArtCutoutElement(outset))
    return drawBehind {
        val x = outset.width.toPx()
        val y = outset.height.toPx()
        drawRoundRect(
            color,
            Offset(-x, -y),
            Size(size.width + 2 * x, size.height + 2 * y),
            CornerRadius(PLATE_CORNER.toPx()),
        )
    }
}
