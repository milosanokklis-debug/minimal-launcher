package dev.milo.minimal.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils

/** A little above [READABLE], because the screen rounds the mixed colors. */
private const val SAFE = READABLE + 0.1f

internal val PLATE_OUTSET = DpSize(8.dp, 3.dp)
private val PLATE_CORNER = 6.dp

private const val PREVIEW_SCALE = 0.55f
/** How much of a drawing is hidden behind the bars of Android. */
private const val BAR_VEIL = 0.8f

private const val OUTLINE_ALPHA = 0.5f

/** How far the shadow that sets text off from the wallpaper reaches. */
private val WALLPAPER_SHADOW = 3.dp

/** What [Modifier.plate] paints behind a text; null in themes without a drawing behind the text. */
internal val LocalPlate = staticCompositionLocalOf<Color?> { null }

/** The main color of the phone's wallpaper, null while it is not known. */
internal val LocalWallpaperColor = staticCompositionLocalOf<Color?> { null }

/**
 * The colors of text over a backdrop; each is readable on [solid], which fills menus and dialogs, and is behind each text
 * over a drawing. Over the wallpaper, [solid] is only the color of the texts' shadow.
 */
internal data class BackdropColors(val solid: Color, val text: Color, val dimText: Color, val accent: Color)

/**
 * Draws [content] of any page over the active theme's backdrop. [ownText] is the text color the user chose, if any, and
 * [wallpaper] the main color of the phone's wallpaper, null when it is not known. Changes nothing without a backdrop.
 */
@Composable
fun BackdropProvider(ownText: Color?, wallpaper: Color?, content: @Composable () -> Unit) {
    val theme = LocalMinimalTheme.current
    val colors = remember(theme, ownText, wallpaper) {
        if (theme.backdrop == ThemeBackdrop.NONE) null else backdropColorsOf(theme, ownText, wallpaper)
    }
    val overWallpaper = theme.backdrop == ThemeBackdrop.WALLPAPER
    val blur = with(LocalDensity.current) { WALLPAPER_SHADOW.toPx() }
    val typography = MaterialTheme.typography
    CompositionLocalProvider(LocalPlate provides colors?.solid?.takeUnless { overWallpaper }, LocalWallpaperColor provides wallpaper) {
        // One call for all themes: with a branch, picking another theme would throw away the state of the open page.
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.let { if (colors == null) it else it.over(colors) },
            typography = remember(theme, typography, colors, blur) {
                if (overWallpaper) typographyOf(theme, colors?.let { Shadow(it.solid, blurRadius = blur) }) else typography
            },
            content = content,
        )
    }
}

private fun ColorScheme.over(colors: BackdropColors) = copy(
    primary = colors.accent,
    onPrimary = colors.solid,
    background = colors.solid,
    onBackground = colors.text,
    surface = colors.solid,
    onSurface = colors.text,
    onSurfaceVariant = colors.dimText,
    outline = colors.text.copy(alpha = OUTLINE_ALPHA),
)

/**
 * Android tells at most the main colors of a wallpaper, never what is behind one word. So without [ownText], [wallpaper]
 * only picks light or dark text. Over the wallpaper, all text follows [ownText].
 */
internal fun backdropColorsOf(theme: MinimalTheme, ownText: Color?, wallpaper: Color?): BackdropColors {
    val themeText = themeColor(theme.colors.text).copy(alpha = 1f)
    val background = themeColor(theme.colors.background).copy(alpha = 1f)
    val overWallpaper = theme.backdrop == ThemeBackdrop.WALLPAPER
    val text = when {
        ownText != null -> ownText.copy(alpha = 1f)
        overWallpaper && wallpaper != null && contrast(oppositeOf(themeText), wallpaper) > contrast(themeText, wallpaper) ->
            oppositeOf(themeText)
        else -> themeText
    }
    val solid = if (!overWallpaper && contrast(text, background) >= SAFE) background else oppositeOf(text)
    if (overWallpaper && ownText != null) return BackdropColors(solid, text, text.copy(alpha = DIM_ALPHA), text)
    return BackdropColors(
        solid,
        text,
        dimText = readableOn(solid, themeColor(theme.colors.dimText)),
        accent = readableOn(solid, themeColor(theme.colors.accent)),
    )
}

/** [color], made lighter on a dark [back] or darker on a light one until it is readable; its hue stays. */
private fun readableOn(back: Color, color: Color): Color {
    val end = oppositeOf(back)
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(color.toArgb(), it) }
    val step = if (end == Color.White) 1 else -1
    var percent = (hsl[2] * 100).toInt()
    var readable = color.copy(alpha = 1f)
    while (contrast(readable, back) < SAFE) {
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
    if (theme.backdrop != ThemeBackdrop.WALLPAPER) return hasLightBackground(theme)
    return MaterialTheme.colorScheme.background.luminance() > 0.5f
}

/** What a whole page has behind it: the theme's backdrop, or [color] when it has none. */
@Composable
internal fun Modifier.page(color: Color): Modifier {
    val theme = LocalMinimalTheme.current
    val art = theme.backdrop.art
    return when {
        art != null -> asciiArt(theme, art).fadedBehindBars(themeColor(theme.colors.background).copy(alpha = BAR_VEIL))
        theme.backdrop == ThemeBackdrop.WALLPAPER -> this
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

/** Over a drawing, the plates of two rows meet, so no half letters are left between them; they never reach the next text. */
@Composable
private fun pageOutset(): DpSize {
    val theme = LocalMinimalTheme.current
    val gap = theme.spacing.rowDp.dp
    if (theme.backdrop.art == null) return PLATE_OUTSET
    return DpSize(gap.coerceIn(PLATE_OUTSET.width, 12.dp), maxOf(PLATE_OUTSET.height, gap / 2))
}

/** Over a drawing, paints what makes the text in this layout readable, larger than it by [outset]. Every text on a page needs it. */
@Composable
internal fun Modifier.plate(outset: DpSize = pageOutset()): Modifier {
    val color = LocalPlate.current ?: return this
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
