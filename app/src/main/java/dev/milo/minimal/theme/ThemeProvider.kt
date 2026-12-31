package dev.milo.minimal.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt

private val TEXT_SHADOW = 2.dp

/** `dimText` is made for the theme's own background, so over a wallpaper dim text is see-through text instead. */
private const val DIM_ALPHA = 0.85f

/** The active theme, for what [MaterialTheme] has no place for: icons, alignment, spacing, clock style. */
val LocalMinimalTheme = staticCompositionLocalOf { MinimalTheme.BuiltIn }

/** Draws [content] with the registry's active theme, and again when it changes. */
@Composable
fun MinimalThemeProvider(registry: ThemeRegistry, content: @Composable () -> Unit) {
    val theme by registry.active.collectAsState()
    MinimalThemeProvider(theme, content)
}

/** Draws [content] with [theme]. */
@Composable
fun MinimalThemeProvider(theme: MinimalTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMinimalTheme provides theme) {
        MaterialTheme(
            colorScheme = remember(theme) { colorSchemeOf(theme) },
            typography = remember(theme) { typographyOf(theme) },
            content = content,
        )
    }
}

/**
 * Draws home and the drawer, [content], in the active theme's colors for the [chosen] background, or the theme's own
 * when it is null. [wallpaper] is the main color of the phone's wallpaper, null when it is not known. A theme with a backdrop has its colors already.
 */
@Composable
fun HomeThemeProvider(chosen: Background?, wallpaper: Color?, content: @Composable () -> Unit) {
    val theme = LocalMinimalTheme.current
    if (theme.backdrop != ThemeBackdrop.NONE) return content()
    val background = chosen ?: ownBackgroundOf(theme)
    val blur = with(LocalDensity.current) { TEXT_SHADOW.toPx() }
    MaterialTheme(
        colorScheme = remember(theme, background, wallpaper) { homeColorSchemeOf(theme, background, wallpaper) },
        typography = remember(theme, background, blur) {
            val shadow = Shadow(oppositeOf(themeColor(theme.colors.text)), blurRadius = blur)
            typographyOf(theme, shadow.takeIf { background == Background.WALLPAPER })
        },
        content = content,
    )
}

/** What the user wants to see behind home and the drawer, with any theme. */
enum class Background { WALLPAPER, THEME }

/** What [theme] shows behind home and the drawer until the user chooses. */
fun ownBackgroundOf(theme: MinimalTheme) = when (theme.backgroundMode) {
    BackgroundMode.SOLID -> Background.THEME
    BackgroundMode.WALLPAPER -> Background.WALLPAPER
}

/** The color of a [ThemeColors] field. */
fun themeColor(hex: String) = Color(hex.toColorInt())

private fun String.hasAlpha() = length == "#AARRGGBB".length

/** What the settings, the widget list and the theme previews paint behind themselves: an opaque color, or a tint over the wallpaper. */
fun homeBackgroundOf(theme: MinimalTheme): Color {
    val color = themeColor(theme.colors.background)
    return when {
        theme.backgroundMode == BackgroundMode.SOLID -> color.copy(alpha = 1f)
        theme.colors.background.hasAlpha() -> color
        else -> color.copy(alpha = 0.5f)
    }
}

fun hasLightBackground(theme: MinimalTheme) = themeColor(theme.colors.background).luminance() > 0.5f

fun colorSchemeOf(theme: MinimalTheme): ColorScheme {
    val background = themeColor(theme.colors.background)
    val text = themeColor(theme.colors.text)
    return (if (hasLightBackground(theme)) lightColorScheme() else darkColorScheme()).copy(
        primary = themeColor(theme.colors.accent),
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        onSurfaceVariant = themeColor(theme.colors.dimText),
        outline = themeColor(theme.colors.divider),
    )
}

/** [colorSchemeOf] for home and the drawer; its background is what they paint over the wallpaper. */
internal fun homeColorSchemeOf(theme: MinimalTheme, background: Background, wallpaper: Color?): ColorScheme {
    val scheme = colorSchemeOf(theme)
    val solid = scheme.background.copy(alpha = 1f)
    if (background == Background.THEME) return scheme.copy(background = solid)
    val text = scheme.onBackground
    val hasOwnScrim = theme.backgroundMode == BackgroundMode.WALLPAPER && theme.colors.background.hasAlpha()
    return scheme.copy(
        background = if (hasOwnScrim) {
            scheme.background
        } else {
            solid.copy(alpha = scrimAlpha(solid, text, wallpaper ?: worstBehind(text)))
        },
        onSurfaceVariant = text.copy(alpha = text.alpha * DIM_ALPHA),
    )
}

/** The date style is `headline`. */
fun typographyOf(theme: MinimalTheme, shadow: Shadow? = null): Typography {
    val weight = fontWeightOf(theme.font.weight)
    val family = fontFamilyOf(theme.font.family, weight)
    fun style(size: Float) = TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, shadow = shadow)

    val clock = style(theme.font.clockSp)
    val date = style(theme.font.dateSp)
    val header = style(theme.font.headerSp)
    val label = style(theme.font.labelSp)
    return Typography(
        displayLarge = clock,
        displayMedium = clock,
        displaySmall = clock,
        headlineLarge = date,
        headlineMedium = date,
        headlineSmall = date,
        titleLarge = header,
        titleMedium = header,
        titleSmall = header,
        bodyLarge = label,
        bodyMedium = label,
        bodySmall = label,
        labelLarge = label,
        labelMedium = label,
        labelSmall = label,
    )
}

private fun fontWeightOf(weight: ThemeWeight) = when (weight) {
    ThemeWeight.THIN -> FontWeight.Thin
    ThemeWeight.LIGHT -> FontWeight.Light
    ThemeWeight.NORMAL -> FontWeight.Normal
    ThemeWeight.MEDIUM -> FontWeight.Medium
    ThemeWeight.BOLD -> FontWeight.Bold
}

private fun fontFamilyOf(name: String, weight: FontWeight): FontFamily = when (name) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    "condensed" -> FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), weight))
    else -> FontFamily.SansSerif
}
