package dev.milo.minimal.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.milo.minimal.R
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.ThemeInfo
import dev.milo.minimal.theme.homeBackgroundOf
import dev.milo.minimal.widgets.Line

const val THEME_PREVIEW_TAG = "themePreview"

/** Some file apps grey out .json files when asked for `application/json`. */
private val ANY_FILE = arrayOf("*/*")

private val PREVIEW_HEIGHT = 120.dp
private const val MAX_CLOCK_SP = 40f
private const val MAX_LABEL_SP = 16f

@Composable
internal fun ImportThemeButton(viewModel: SettingsViewModel) {
    val files = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(OpenDocument()) { file ->
        if (file != null) viewModel.importTheme { files.openInputStream(file) }
    }
    TextButton({ picker.launch(ANY_FILE) }) { Text(stringResource(R.string.theme_import)) }
}

/** The name and preview of a theme; a tap picks it. Only an imported one can be deleted. */
@Composable
internal fun ThemeRow(info: ThemeInfo, isActive: Boolean, onPick: () -> Unit, onDelete: () -> Unit) = Column(
    Modifier.fillMaxWidth(),
    horizontalAlignment = rowAlignment(LocalMinimalTheme.current),
) {
    ThemeChoice(info, isActive, onPick)
    if (info.source == ThemeInfo.Source.IMPORTED) {
        val label = stringResource(R.string.theme_delete_named, info.name)
        TextButton(onDelete, Modifier.semantics { contentDescription = label }) {
            Text(stringResource(R.string.theme_delete_button))
        }
    }
}

@Composable
private fun ThemeChoice(info: ThemeInfo, isActive: Boolean, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .selectable(isActive, role = Role.RadioButton, onClick = onPick)
            .padding(vertical = LocalMinimalTheme.current.spacing.rowDp.dp / 2),
    ) {
        Line(info.name, if (isActive) colors.primary else colors.onBackground)
        ThemePreview(info.theme, if (isActive) colors.primary else colors.outline)
    }
}

/** A small home screen in [theme]. Its height is fixed and its text sizes have a maximum, so any theme fits. */
@Composable
private fun ThemePreview(theme: MinimalTheme, borderColor: Color) = MinimalThemeProvider(theme) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .height(PREVIEW_HEIGHT)
            .clipToBounds()
            .background(homeBackgroundOf(theme))
            .border(Dp.Hairline, borderColor)
            .padding(8.dp)
            .clearAndSetSemantics { testTag = THEME_PREVIEW_TAG },
        horizontalAlignment = rowAlignment(theme),
    ) {
        Sample(R.string.preview_clock, type.displayLarge, MAX_CLOCK_SP, colors.onBackground)
        Sample(R.string.preview_favorite, type.bodyLarge, MAX_LABEL_SP, colors.onBackground)
        Sample(R.string.preview_dim, type.bodyLarge, MAX_LABEL_SP, colors.onSurfaceVariant)
    }
}

@Composable
private fun Sample(text: Int, style: TextStyle, maxSp: Float, color: Color) = Text(
    stringResource(text),
    color = color,
    maxLines = 1,
    style = style.copy(fontSize = minOf(style.fontSize.value, maxSp).sp),
)
