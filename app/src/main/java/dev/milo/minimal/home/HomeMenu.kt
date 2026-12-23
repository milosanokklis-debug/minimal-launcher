package dev.milo.minimal.home

import androidx.compose.runtime.Composable
import dev.milo.minimal.R
import dev.milo.minimal.drawer.MenuItem
import dev.milo.minimal.drawer.ThemedMenu

/** What the home menu opens in other sections of the app. An entry without an action is shown disabled. */
data class HomeMenuHooks(
    val addWidget: (() -> Unit)? = null,
    val themes: (() -> Unit)? = null,
    val settings: (() -> Unit)? = null,
)

/** The open menu of the home screen. [onDismiss] also follows a choice. */
@Composable
fun HomeMenu(hooks: HomeMenuHooks, onNewFolder: () -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit) {
    @Composable
    fun Item(label: Int, action: (() -> Unit)?) = MenuItem(
        label,
        onClick = {
            onDismiss()
            action?.invoke()
        },
        enabled = action != null,
    )

    ThemedMenu(onDismiss) {
        Item(R.string.home_add_widget, hooks.addWidget)
        Item(R.string.home_new_folder, onNewFolder)
        Item(R.string.home_edit, onEdit)
        Item(R.string.home_themes, hooks.themes)
        Item(R.string.home_settings, hooks.settings)
    }
}
