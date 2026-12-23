package dev.milo.minimal.settings

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.milo.minimal.R

/** Some file apps grey out .json files when asked for `application/json`. */
private val ANY_FILE = arrayOf("*/*")

private const val BACKUP_FILE = "minimal-backup.json"

@Composable
internal fun ImportThemeButton(viewModel: SettingsViewModel) =
    FileButton(viewModel, R.string.theme_import, OpenDocument(), ANY_FILE) { file ->
        viewModel.importTheme { openInputStream(file) }
    }

@Composable
internal fun BackupButtons(viewModel: SettingsViewModel) {
    FileButton(viewModel, R.string.backup_export, CreateDocument("application/json"), BACKUP_FILE) { file ->
        viewModel.exportBackup { openOutputStream(file, "wt") }
    }
    FileButton(viewModel, R.string.backup_restore, OpenDocument(), ANY_FILE) { file ->
        viewModel.restoreBackup { openInputStream(file) }
    }
}

/** Opens the phone's file picker; [onPicked] gets the file, unless the user goes back. */
@Composable
private fun <I> FileButton(
    viewModel: SettingsViewModel,
    @StringRes name: Int,
    contract: ActivityResultContract<I, Uri?>,
    input: I,
    onPicked: ContentResolver.(Uri) -> Unit,
) {
    val files = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(contract) { file -> if (file != null) files.onPicked(file) }
    val open = {
        try {
            picker.launch(input)
        } catch (_: ActivityNotFoundException) {
            viewModel.reportNoFileApp()
        }
    }
    TextButton(open) { Text(stringResource(name)) }
}
