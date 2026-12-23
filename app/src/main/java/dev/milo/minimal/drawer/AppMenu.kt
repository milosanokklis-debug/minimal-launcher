package dev.milo.minimal.drawer

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppEntry

/** The open menu of [app], anchored to the layout it is in. [onRename] gets the new name, blank for the app's own. */
@Composable
fun AppMenu(
    app: AppEntry,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAddToFolder: () -> Unit,
    onRename: (String) -> Unit,
    onHide: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    if (renaming) {
        RenameDialog(app, onRename, onDismiss)
        return
    }
    val colors = MaterialTheme.colorScheme

    @Composable
    fun Item(@StringRes label: Int, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
        onClick = onClick,
    )

    fun thenDismiss(action: () -> Unit) = {
        action()
        onDismiss()
    }

    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        containerColor = colors.background.copy(alpha = 1f),
        border = BorderStroke(Dp.Hairline, colors.outline),
    ) {
        Item(
            if (isFavorite) R.string.menu_favorite_remove else R.string.menu_favorite_add,
            thenDismiss(onToggleFavorite),
        )
        Item(R.string.menu_folder, thenDismiss(onAddToFolder))
        Item(R.string.menu_rename) { renaming = true }
        Item(R.string.menu_hide, thenDismiss(onHide))
        Item(R.string.menu_info, thenDismiss(onAppInfo))
        Item(R.string.menu_uninstall, thenDismiss(onUninstall))
    }
}

/** A blank name brings the app's own label back. */
@Composable
private fun RenameDialog(app: AppEntry, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    var name by remember {
        mutableStateOf(TextFieldValue(app.displayName, TextRange(0, app.displayName.length)))
    }
    val focus = remember { FocusRequester() }

    fun save() {
        onRename(name.text)
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(::save) { Text(stringResource(R.string.rename_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.rename_cancel)) } },
        title = { Text(stringResource(R.string.menu_rename)) },
        text = {
            LaunchedEffect(Unit) { focus.requestFocus() }
            BasicTextField(
                name,
                { name = it },
                Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = style.copy(color = colors.onBackground),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                singleLine = true,
                cursorBrush = SolidColor(colors.primary),
            )
        },
        containerColor = colors.background.copy(alpha = 1f),
        titleContentColor = colors.onBackground,
    )
}
