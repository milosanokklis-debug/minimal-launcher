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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt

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

/** What the user wants to see behind home and the drawer, with any theme. */
enum class Background { WALLPAPER, THEME }

/** The color of a [ThemeColors] field. */
fun themeColor(hex: String) = Color(hex.toColorInt())

private fun String.hasAlpha() = length == "#AARRGGBB".length

/** What the home screen paints behind itself: an opaque color, or a tint over the wallpaper. */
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

/** The date style is `headline`. */
fun typographyOf(theme: MinimalTheme): Typography {
    val weight = fontWeightOf(theme.font.weight)
    val family = fontFamilyOf(theme.font.family, weight)
    fun style(size: Float) = TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp)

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
