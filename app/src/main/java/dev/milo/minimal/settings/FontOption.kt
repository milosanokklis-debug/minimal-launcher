package dev.milo.minimal.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.milo.minimal.R
import dev.milo.minimal.theme.AppFont
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.fontWeightOf

/** Names the font that replaces the theme's, null for none; a tap shows each font in its own letters. */
@Composable
internal fun FontOption(font: AppFont?, onChange: (AppFont?) -> Unit) {
    val weight = fontWeightOf(LocalMinimalTheme.current.font.weight)
    PickerOption(R.string.option_font, stringResource(font?.label ?: R.string.option_default)) { onPicked ->
        item {
            PickerRow(stringResource(R.string.option_default), font == null) {
                onChange(null)
                onPicked()
            }
        }
        items(AppFont.entries) { choice ->
            PickerRow(stringResource(choice.label), font == choice, choice.family(weight)) {
                onChange(choice)
                onPicked()
            }
        }
    }
}
