package dev.milo.minimal.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.drawer.NameDialog
import dev.milo.minimal.drawer.ThemedDialog
import dev.milo.minimal.theme.LocalMinimalTheme

const val FOLDER_PICK_TAG = "folderPick"

/** Puts apps in [folder] and takes them out; each tap is saved at once. */
@Composable
fun FolderAppsDialog(folder: FolderItem, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    val apps by viewModel.visibleApps.collectAsState()
    val gap = LocalMinimalTheme.current.spacing.rowDp.dp
    ThemedDialog(
        R.string.folder_add_apps,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.done)) } },
    ) {
        LazyColumn {
            items(apps, key = { it.key.toString() }) { app ->
                val inFolder = app.key in folder.apps
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(inFolder, role = Role.Checkbox) { add ->
                            if (add) {
                                viewModel.putInFolder(folder.id, app.key)
                            } else {
                                viewModel.takeFromFolder(folder.id, app.key)
                            }
                        }
                        .padding(vertical = gap / 2),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(inFolder, onCheckedChange = null)
                    DialogText(app.displayName)
                }
            }
        }
    }
}

/** Asks which of [folders] gets the app [key], or the name of a new one. [onDismiss] also follows a choice. */
@Composable
fun FolderPickDialog(key: AppKey, folders: List<FolderItem>, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    var naming by remember(key) { mutableStateOf(false) }
    if (naming) {
        NameDialog(
            R.string.home_new_folder,
            name = "",
            blankAllowed = false,
            onSave = { viewModel.createFolder(it, listOf(key)) },
            onDismiss,
        )
        return
    }
    val gap = LocalMinimalTheme.current.spacing.rowDp.dp

    @Composable
    fun Choice(text: String, onClick: () -> Unit) =
        DialogText(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = gap / 2))

    ThemedDialog(
        R.string.menu_folder,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.rename_cancel)) } },
        Modifier.testTag(FOLDER_PICK_TAG),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            folders.forEach { folder ->
                Choice(folder.name) {
                    viewModel.putInFolder(folder.id, key)
                    onDismiss()
                }
            }
            Choice(stringResource(R.string.home_new_folder)) { naming = true }
        }
    }
}

@Composable
private fun DialogText(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier,
    color = MaterialTheme.colorScheme.onBackground,
    style = MaterialTheme.typography.bodyLarge,
)
