package dev.milo.minimal.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.drawer.NameDialog
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.home.GlyphButton
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.ownBackgroundOf
import dev.milo.minimal.theme.plate
import dev.milo.minimal.theme.themeColor
import dev.milo.minimal.widgets.Line
import kotlin.math.roundToInt

private val SWATCHES = mapOf(
    "#FFFFFF" to R.string.color_white,
    "#000000" to R.string.color_black,
    "#9E9E9E" to R.string.color_gray,
    "#FFB300" to R.string.color_amber,
    "#81C784" to R.string.color_green,
    "#64B5F6" to R.string.color_blue,
)

private val ALIGNMENTS = mapOf(
    ThemeAlignment.START to R.string.alignment_start,
    ThemeAlignment.CENTER to R.string.alignment_center,
    ThemeAlignment.END to R.string.alignment_end,
)

private val BACKGROUNDS = mapOf(
    Background.WALLPAPER to R.string.background_wallpaper,
    Background.THEME to R.string.background_theme,
)

/** The background, font size, text color and alignment that go with any theme. */
@Composable
internal fun LookOptions(viewModel: SettingsViewModel) {
    val look by viewModel.look.collectAsState()
    Options(R.string.option_background) { group ->
        val theme = LocalMinimalTheme.current
        if (theme.backdrop == ThemeBackdrop.NONE) {
            val shown = look.background ?: ownBackgroundOf(theme)
            BACKGROUNDS.forEach { (background, name) ->
                Choice(group, name, shown == background) { viewModel.setBackground(background) }
            }
        } else {
            Line(stringResource(R.string.background_backdrop), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    FontSize(look.fontScale, viewModel::setFontScale)
    TextColor(look.textColor, viewModel::setTextColor)
    Options(R.string.option_alignment) { group ->
        Choice(group, R.string.option_default, look.alignment == null) { viewModel.setAlignment(null) }
        ALIGNMENTS.forEach { (alignment, name) ->
            Choice(group, name, look.alignment == alignment) { viewModel.setAlignment(alignment) }
        }
    }
}

@Composable
private fun FontSize(scale: Float, onChange: (Float?) -> Unit) = Options(R.string.option_font_size) { group ->
    val tenths = (scale * 10).roundToInt()

    @Composable
    fun Step(@StringRes glyph: Int, @StringRes label: Int, scale: Float) =
        GlyphButton(stringResource(glyph), stringResource(label), enabled = scale in FONT_SCALES) { onChange(scale) }

    Step(R.string.edit_minus, R.string.font_smaller, (tenths - 1) / 10f)
    Text(
        stringResource(R.string.font_percent, tenths * 10),
        Modifier.plate(),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
    )
    Step(R.string.edit_plus, R.string.font_larger, (tenths + 1) / 10f)
    Choice(group, R.string.option_default, scale == 1f) { onChange(null) }
}

@Composable
private fun TextColor(color: String?, onChange: (String?) -> Unit) = Options(R.string.option_text_color) { group ->
    var isTyping by remember { mutableStateOf(false) }

    Choice(group, R.string.option_default, color == null) { onChange(null) }
    SWATCHES.forEach { (swatch, name) ->
        Swatch(swatch, choiceLabel(group, name), color == swatch) { onChange(swatch) }
    }
    Choice(group, R.string.color_other, color != null && color !in SWATCHES) { isTyping = true }
    if (isTyping) {
        NameDialog(
            R.string.option_text_color,
            name = color ?: "#",
            blankAllowed = false,
            onSave = onChange,
            onDismiss = { isTyping = false },
        )
    }
}

/** A named row of choices; [choices] gets the name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Options(@StringRes title: Int, choices: @Composable (String) -> Unit) {
    val theme = LocalMinimalTheme.current
    val name = stringResource(title)
    Line(name, MaterialTheme.colorScheme.onBackground)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(theme.spacing.rowDp.dp, rowAlignment(theme)),
        verticalArrangement = Arrangement.Center,
    ) { choices(name) }
}

@Composable
private fun choiceLabel(group: String, @StringRes name: Int) =
    stringResource(R.string.option_choice, group, stringResource(name))

@Composable
private fun Choice(group: String, @StringRes name: Int, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = choiceLabel(group, name)
    Box(
        Modifier
            .selectable(isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(name),
            Modifier.plate(),
            color = if (isSelected) colors.primary else colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun Swatch(color: String, label: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .selectable(isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .plate()
                .background(themeColor(color))
                .border(if (isSelected) 3.dp else 1.dp, if (isSelected) colors.primary else colors.outline),
        )
    }
}
