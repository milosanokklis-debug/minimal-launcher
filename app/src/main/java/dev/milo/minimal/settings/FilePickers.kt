package dev.milo.minimal.settings

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.milo.minimal.theme.LocalMinimalTheme

/** Some file apps grey out .json files when asked for `application/json`. */
private val ANY_FILE = arrayOf("*/*")

private const val BACKUP_FILE = "minimal-backup.json"

/** Each opens the phone's file picker and hands the picked file to the view model. */
internal class FilePickers(
    val importTheme: () -> Unit,
    val exportBackup: () -> Unit,
    val restoreBackup: () -> Unit,
    val openVictoriaExport: () -> Unit,
    val saveVictoriaFile: () -> Unit,
)

/** Call this outside of a lazy list: an item that leaves the list would lose the file that is being picked. */
@Composable
internal fun rememberFilePickers(viewModel: SettingsViewModel) = FilePickers(
    importTheme = filePicker(viewModel, OpenDocument(), ANY_FILE) { file ->
        viewModel.importTheme { openInputStream(file) }
    },
    exportBackup = filePicker(viewModel, CreateDocument("application/json"), BACKUP_FILE) { file ->
        viewModel.exportBackup { openOutputStream(file, "wt") }
    },
    restoreBackup = filePicker(viewModel, OpenDocument(), ANY_FILE) { file ->
        viewModel.restoreBackup { openInputStream(file) }
    },
    openVictoriaExport = filePicker(viewModel, OpenDocument(), ANY_FILE) { file ->
        viewModel.makeVictoriaFile { openInputStream(file) }
    },
    saveVictoriaFile = filePicker(
        viewModel,
        CreateDocument("application/json"),
        "victoria-${LocalMinimalTheme.current.id}.json",
    ) { file ->
        viewModel.saveVictoriaFile { openOutputStream(file, "wt") }
    },
)

/** Opens the file picker of [contract]; [onPicked] gets the file, unless the user goes back. */
@Composable
private fun <I> filePicker(
    viewModel: SettingsViewModel,
    contract: ActivityResultContract<I, Uri?>,
    input: I,
    onPicked: ContentResolver.(Uri) -> Unit,
): () -> Unit {
    val files = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(contract) { file -> if (file != null) files.onPicked(file) }
    return {
        try {
            picker.launch(input)
        } catch (_: ActivityNotFoundException) {
            viewModel.reportNoFileApp()
        }
    }
}
