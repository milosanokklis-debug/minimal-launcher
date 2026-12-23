package dev.milo.minimal.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.theme.ThemeInfo
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A question or an answer that waits for the user. */
sealed interface SettingsDialog {
    /** Asks before the theme file [text] hides or replaces the listed theme with its id. */
    data class ReplaceTheme(val name: String, val text: String) : SettingsDialog

    data class DeleteTheme(val id: String, val name: String) : SettingsDialog

    data class ThemeRefused(val reason: String) : SettingsDialog
}

/** What the settings screen shows and changes. */
class SettingsViewModel(
    private val prefs: UserPrefs,
    registry: ThemeRegistry,
    private val library: ThemeLibrary,
) : ViewModel() {
    private val _dialog = MutableStateFlow<SettingsDialog?>(null)
    val themes = registry.themes
    val dialog: StateFlow<SettingsDialog?> = _dialog.asStateFlow()

    fun closeDialog() {
        _dialog.value = null
    }

    fun pickTheme(id: String) {
        viewModelScope.launch { prefs.setThemeId(id) }
    }

    /** Imports the picked file that [open] reads. */
    fun importTheme(open: () -> InputStream?): Unit = TODO()

    fun confirm(question: SettingsDialog.ReplaceTheme): Unit = TODO()

    fun askToDelete(theme: ThemeInfo): Unit = TODO()

    fun confirm(question: SettingsDialog.DeleteTheme): Unit = TODO()
}
