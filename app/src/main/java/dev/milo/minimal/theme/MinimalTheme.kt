package dev.milo.minimal.theme

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A complete, valid theme. Its fields are the ones of `docs/theme-schema.json`. */
@Serializable
data class MinimalTheme(
    val schemaVersion: Int,
    val id: String,
    val name: String,
    val colors: ThemeColors,
    val backgroundMode: BackgroundMode,
    val backdrop: ThemeBackdrop,
    val font: ThemeFont,
    val clock: ThemeClock,
    val icons: ThemeIcons,
    val alignment: ThemeAlignment,
    val spacing: ThemeSpacing,
) {
    companion object {
        /** The theme that needs no file, and the fallback for every field a file leaves out. */
        val BuiltIn = MinimalTheme(
            schemaVersion = 1,
            id = "minimal",
            name = "Minimal",
            colors = ThemeColors(
                background = "#000000",
                text = "#FFFFFF",
                dimText = "#9E9E9E",
                accent = "#FFFFFF",
                divider = "#2A2A2A",
            ),
            backgroundMode = BackgroundMode.SOLID,
            backdrop = ThemeBackdrop.NONE,
            font = ThemeFont(
                family = "sans",
                weight = ThemeWeight.LIGHT,
                labelSp = 20f,
                headerSp = 24f,
                clockSp = 64f,
                dateSp = 18f,
            ),
            clock = ThemeClock(style = "large"),
            icons = ThemeIcons.NONE,
            alignment = ThemeAlignment.START,
            spacing = ThemeSpacing(edgeDp = 24f, rowDp = 12f),
        )
    }
}

/** Each color is `#RRGGBB` or `#AARRGGBB`; see [isThemeColor]. */
@Serializable
data class ThemeColors(
    val background: String,
    val text: String,
    val dimText: String,
    val accent: String,
    val divider: String,
)

@Serializable
enum class BackgroundMode {
    @SerialName("solid") SOLID,
    @SerialName("wallpaper") WALLPAPER,
}

/** What is behind every page, whatever the user's [Background]. [art] names the ASCII drawing in `assets/art`, if it is one. */
@Serializable
enum class ThemeBackdrop(val art: String? = null) {
    @SerialName("none") NONE,
    @SerialName("wallpaper") WALLPAPER,
    @SerialName("aquatic") AQUATIC("jellyfish"),
}

/** An unknown [family] renders as `sans`. */
@Serializable
data class ThemeFont(
    val family: String,
    val weight: ThemeWeight,
    val labelSp: Float,
    val headerSp: Float,
    val clockSp: Float,
    val dateSp: Float,
)

@Serializable
enum class ThemeWeight {
    @SerialName("thin") THIN,
    @SerialName("light") LIGHT,
    @SerialName("normal") NORMAL,
    @SerialName("medium") MEDIUM,
    @SerialName("bold") BOLD,
}

/** An unknown [style] renders as `large`. */
@Serializable
data class ThemeClock(val style: String)

@Serializable
enum class ThemeIcons {
    @SerialName("none") NONE,
    @SerialName("mono") MONO,
    @SerialName("original") ORIGINAL,
}

@Serializable
enum class ThemeAlignment {
    @SerialName("start") START,
    @SerialName("center") CENTER,
    @SerialName("end") END,
}

/** [edgeDp] is the space to the screen's edges, [rowDp] the space between two rows of a list. */
@Serializable
data class ThemeSpacing(val edgeDp: Float, val rowDp: Float)

private val COLOR = Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")

fun isThemeColor(text: String) = COLOR.matches(text)
