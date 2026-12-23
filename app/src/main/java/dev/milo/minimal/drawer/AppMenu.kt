package dev.milo.minimal.drawer

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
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

/**
 * The open menu of [app], anchored to the layout it is in. [onRename] gets the new name, blank for the app's own.
 * [onRemoveFromFolder] is for an app shown in a folder.
 */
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
    onRemoveFromFolder: (() -> Unit)? = null,
) {
    var renaming by remember { mutableStateOf(false) }
    if (renaming) {
        NameDialog(R.string.menu_rename, app.displayName, blankAllowed = true, onRename, onDismiss)
        return
    }

    fun thenDismiss(action: () -> Unit) = {
        action()
        onDismiss()
    }

    ThemedMenu(onDismiss) {
        MenuItem(
            if (isFavorite) R.string.menu_favorite_remove else R.string.menu_favorite_add,
            thenDismiss(onToggleFavorite),
        )
        MenuItem(R.string.menu_folder, thenDismiss(onAddToFolder))
        onRemoveFromFolder?.let { MenuItem(R.string.menu_folder_remove, thenDismiss(it)) }
        MenuItem(R.string.menu_rename, { renaming = true })
        MenuItem(R.string.menu_hide, thenDismiss(onHide))
        MenuItem(R.string.menu_info, thenDismiss(onAppInfo))
        MenuItem(R.string.menu_uninstall, thenDismiss(onUninstall))
    }
}

/** An open menu in the theme's colors, anchored to the layout it is in. */
@Composable
internal fun ThemedMenu(onDismiss: () -> Unit, items: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        containerColor = colors.background.copy(alpha = 1f),
        border = BorderStroke(Dp.Hairline, colors.outline),
        content = items,
    )
}

@Composable
internal fun MenuItem(@StringRes label: Int, onClick: () -> Unit, enabled: Boolean = true) = DropdownMenuItem(
    text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
    onClick = onClick,
    enabled = enabled,
)

/** A dialog in the theme's colors. */
@Composable
internal fun ThemedDialog(
    @StringRes title: Int,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        title = { Text(stringResource(title)) },
        text = content,
        containerColor = colors.background.copy(alpha = 1f),
        titleContentColor = colors.onBackground,
    )
}

/** Asks for a name, starting from [name]. [onSave] gets it trimmed, and never blank unless [blankAllowed]. */
@Composable
internal fun NameDialog(
    @StringRes title: Int,
    name: String,
    blankAllowed: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var typed by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    val focus = remember { FocusRequester() }
    val canSave = blankAllowed || typed.text.isNotBlank()

    fun save() {
        if (!canSave) return
        onSave(typed.text.trim())
        onDismiss()
    }

    ThemedDialog(
        title,
        onDismiss,
        confirmButton = { TextButton(::save, enabled = canSave) { Text(stringResource(R.string.rename_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.rename_cancel)) } },
    ) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        BasicTextField(
            typed,
            { typed = it },
            Modifier.fillMaxWidth().focusRequester(focus),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            singleLine = true,
            cursorBrush = SolidColor(colors.primary),
        )
    }
}
