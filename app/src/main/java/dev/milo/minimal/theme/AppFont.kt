package dev.milo.minimal.theme

import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.milo.minimal.R

/**
 * A font that a theme file and the settings name by [id]: the phone's own first, then those in the APK. Android draws a
 * letter that a font does not have with the phone's font. `CREDITS.md` has the source and licence of each file.
 */
enum class AppFont(val id: String, @StringRes val label: Int, val family: (FontWeight) -> FontFamily) {
    SANS("sans", R.string.font_sans, { FontFamily.SansSerif }),
    SERIF("serif", R.string.font_serif, { FontFamily.Serif }),
    MONO("mono", R.string.font_mono, { FontFamily.Monospace }),
    CONDENSED("condensed", R.string.font_condensed, { FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), it)) }),
    FIGTREE("figtree", R.string.font_figtree, { variable(R.font.figtree, it) }),
    ATKINSON("atkinson", R.string.font_atkinson, { variable(R.font.atkinson_hyperlegible_next, it) }),
    SPACE_GROTESK("space-grotesk", R.string.font_space_grotesk, { variable(R.font.space_grotesk, it) }),
    QUICKSAND("quicksand", R.string.font_quicksand, { variable(R.font.quicksand, it) }),
    LORA("lora", R.string.font_lora, { variable(R.font.lora, it) }),
    PLAYFAIR("playfair", R.string.font_playfair, { variable(R.font.playfair_display, it) }),
    JETBRAINS_MONO("jetbrains-mono", R.string.font_jetbrains_mono, { variable(R.font.jetbrains_mono, it) }),
    SPECIAL_ELITE("special-elite", R.string.font_special_elite, { FontFamily(Font(R.font.special_elite)) }),
    OSWALD("oswald", R.string.font_oswald, { variable(R.font.oswald, it) }),
    CAVEAT("caveat", R.string.font_caveat, { variable(R.font.caveat, it) }),
    ORBITRON("orbitron", R.string.font_orbitron, { variable(R.font.orbitron, it) }),
    PIXELIFY("pixelify", R.string.font_pixelify, { variable(R.font.pixelify_sans, it) });

    companion object {
        /** Null when no font has the [id]. */
        fun of(id: String?) = entries.find { it.id == id }
    }
}

/** A weight outside the range of the [file] becomes the nearest one it has. */
@OptIn(ExperimentalTextApi::class)
private fun variable(@FontRes file: Int, weight: FontWeight) =
    FontFamily(Font(file, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))))
