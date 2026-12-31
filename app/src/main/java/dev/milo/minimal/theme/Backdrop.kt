package dev.milo.minimal.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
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
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils

/** A little above [READABLE], because the screen rounds the mixed colors. */
private const val SAFE = READABLE + 0.1f

/** From 60% on, a black or white plate is on its own side of any text, whatever is under it. 70% leaves room for dim text. */
private val PLATE_PERCENTS = 70..100

private val PLATE_OUTSET = Size(8f, 3f)
private val PLATE_CORNER = 6.dp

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
        if (colors == null) {
            content()
        } else {
            val solid = colors.plate.copy(alpha = 1f)
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    primary = colors.accent,
                    background = solid,
                    onBackground = colors.text,
                    surface = solid,
                    onSurface = colors.text,
                    onSurfaceVariant = colors.dimText,
                    outline = colors.text.copy(alpha = OUTLINE_ALPHA),
                ),
                typography = MaterialTheme.typography,
                content = content,
            )
        }
    }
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

/** What a whole page has behind it: the theme's backdrop, or [color] when it has none. */
@Composable
internal fun Modifier.page(color: Color): Modifier {
    val theme = LocalMinimalTheme.current
    return when (theme.backdrop) {
        ThemeBackdrop.NONE -> background(color)
        ThemeBackdrop.WALLPAPER -> barPlates()
        ThemeBackdrop.AQUATIC -> sea(theme, WindowInsets.systemBars.getTop(LocalDensity.current))
    }
}

/** [page] for the small home screen in the theme list. It cuts a hole to the wallpaper in the page it is on. */
@Composable
internal fun Modifier.previewPage(color: Color): Modifier {
    val theme = LocalMinimalTheme.current
    return when (theme.backdrop) {
        ThemeBackdrop.NONE -> background(color)
        ThemeBackdrop.WALLPAPER -> drawBehind { drawRect(Color.Transparent, blendMode = BlendMode.Clear) }
        ThemeBackdrop.AQUATIC -> sea(theme, top = 0, scale = 0.6f)
    }
}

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

/** Over a backdrop, paints what makes the text in this layout readable, a little larger than it. Every text on a page needs it. */
@Composable
internal fun Modifier.plate(): Modifier {
    val color = LocalPlate.current ?: return this
    return drawBehind {
        val x = PLATE_OUTSET.width.dp.toPx()
        val y = PLATE_OUTSET.height.dp.toPx()
        drawRoundRect(
            color,
            Offset(-x, -y),
            Size(size.width + 2 * x, size.height + 2 * y),
            CornerRadius(PLATE_CORNER.toPx()),
        )
    }
}
