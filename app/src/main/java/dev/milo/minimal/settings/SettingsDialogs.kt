package dev.milo.minimal.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.milo.minimal.R
import dev.milo.minimal.drawer.ThemedDialog
import dev.milo.minimal.victoria.NotTaken

/** The dialog that [viewModel] has open. */
@Composable
internal fun SettingsDialogs(viewModel: SettingsViewModel, saveVictoriaFile: () -> Unit) {
    val dialog by viewModel.dialog.collectAsState()
    val close = viewModel::closeDialog
    when (val open = dialog) {
        is SettingsDialog.ReplaceTheme -> Question(
            R.string.theme_replace,
            stringResource(R.string.theme_replace_text, open.name),
            R.string.theme_replace_confirm,
            onConfirm = { viewModel.confirm(open) },
            onCancel = close,
        )
        is SettingsDialog.DeleteTheme -> Question(
            R.string.theme_delete,
            stringResource(R.string.theme_delete_text, open.name),
            R.string.theme_delete_confirm,
            onConfirm = { viewModel.confirm(open) },
            onCancel = close,
        )
        is SettingsDialog.RestoreBackup -> Question(
            R.string.backup_restore_question,
            stringResource(R.string.backup_restore_text),
            R.string.backup_restore_confirm,
            onConfirm = { viewModel.confirm(open) },
            onCancel = close,
        )
        is SettingsDialog.Restored -> Message(R.string.backup_restored, restoredText(open.widgetsLeftOut), close)
        is SettingsDialog.SaveVictoria -> Question(
            R.string.victoria_make,
            stringResource(R.string.victoria_save_text, open.themeName),
            R.string.rename_save,
            onConfirm = {
                viewModel.confirm(open)
                saveVictoriaFile()
            },
            onCancel = close,
        )
        is SettingsDialog.VictoriaSaved -> Message(R.string.victoria_saved, savedText(open.notTaken), close)
        is SettingsDialog.FileRefused -> Message(open.title, open.reason, close)
        SettingsDialog.NoFileApp -> Message(R.string.no_file_app, stringResource(R.string.no_file_app_text), close)
        is SettingsDialog.ColorRefused ->
            Message(R.string.option_text_color, stringResource(R.string.color_refused, open.typed), close)
        null -> {}
    }
}

@Composable
private fun savedText(notTaken: List<NotTaken>): String {
    val lines = notTaken.map { "• " + stringResource(it.line) }.joinToString("\n")
    return stringResource(R.string.victoria_saved_text, lines)
}

private val NotTaken.line: Int
    @StringRes get() = when (this) {
        NotTaken.BACKGROUND -> R.string.victoria_not_background
        NotTaken.DIM_TEXT -> R.string.victoria_not_dim_text
        NotTaken.ACCENT -> R.string.victoria_not_accent
        NotTaken.DIVIDER -> R.string.victoria_not_divider
        NotTaken.FONT_WEIGHT -> R.string.victoria_not_font_weight
        NotTaken.HEADER_SIZE -> R.string.victoria_not_header_size
        NotTaken.CLOCK_SIZE -> R.string.victoria_not_clock_size
        NotTaken.DATE_SIZE -> R.string.victoria_not_date_size
        NotTaken.CLOCK_STYLE -> R.string.victoria_not_clock_style
        NotTaken.ALIGNMENT -> R.string.victoria_not_alignment
        NotTaken.FONT_FAMILY -> R.string.victoria_not_font_family
        NotTaken.MONO_ICONS -> R.string.victoria_not_mono_icons
        NotTaken.SIZE_CLAMPED -> R.string.victoria_not_size
    }

@Composable
private fun restoredText(widgetsLeftOut: Int) = when (widgetsLeftOut) {
    0 -> stringResource(R.string.backup_restored_all)
    else -> stringResource(R.string.backup_restored_without, widgetsLeftOut)
}

@Composable
private fun Question(
    @StringRes title: Int,
    text: String,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) = ThemedDialog(
    title,
    onCancel,
    confirmButton = { TextButton(onConfirm) { Text(stringResource(confirm)) } },
    dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.rename_cancel)) } },
) { DialogText(text) }

@Composable
private fun Message(@StringRes title: Int, text: String, onClose: () -> Unit) = ThemedDialog(
    title,
    onClose,
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.done)) } },
) { DialogText(text) }

@Composable
private fun DialogText(text: String) = Text(
    text,
    Modifier.verticalScroll(rememberScrollState()),
    color = MaterialTheme.colorScheme.onBackground,
    style = MaterialTheme.typography.bodyLarge,
)
