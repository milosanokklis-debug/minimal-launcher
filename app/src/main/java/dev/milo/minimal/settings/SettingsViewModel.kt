package dev.milo.minimal.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.theme.MAX_THEME_KILOBYTES
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.ThemeImport
import dev.milo.minimal.theme.ThemeInfo
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A question or an answer that waits for the user. */
sealed interface SettingsDialog {
    /** Asks before the theme file [text] hides or replaces the listed theme with its id. */
    data class ReplaceTheme(val name: String, val text: String) : SettingsDialog

    data class DeleteTheme(val id: String, val name: String) : SettingsDialog

    data class ThemeRefused(val reason: String) : SettingsDialog

    data class ColorRefused(val typed: String) : SettingsDialog
}

private val OPAQUE_COLOR = Regex("#[0-9A-Fa-f]{6}")

/** What the settings screen shows and changes. */
class SettingsViewModel(
    private val apps: AppRepository,
    registry: ThemeRegistry,
    private val library: ThemeLibrary,
    private val backup: Backup,
) : ViewModel() {
    private val prefs = apps.prefs
    private val _dialog = MutableStateFlow<SettingsDialog?>(null)
    val themes = registry.themes
    val dialog: StateFlow<SettingsDialog?> = _dialog.asStateFlow()

    /** The chosen theme and overrides. */
    val look: StateFlow<ThemePrefs> = ThemePrefs(null, 1f, null).let { prefs.theme.stateIn(viewModelScope, SharingStarted.Eagerly, it) }

    val hiddenApps: StateFlow<List<AppEntry>> = apps.apps
        .map { all -> all.filter { it.hidden } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun closeDialog() {
        _dialog.value = null
    }

    fun pickTheme(id: String) {
        viewModelScope.launch { prefs.setThemeId(id) }
    }

    fun setFontScale(scale: Float?) {
        viewModelScope.launch { prefs.setThemeFontScale(scale) }
    }

    /** Uses [color] for all text when it is a `#RRGGBB`; null brings the theme's own back. */
    fun setTextColor(color: String?) {
        if (color != null && !OPAQUE_COLOR.matches(color)) {
            _dialog.value = SettingsDialog.ColorRefused(color)
            return
        }
        viewModelScope.launch { prefs.setThemeTextColor(color) }
    }

    fun setAlignment(alignment: ThemeAlignment?) {
        viewModelScope.launch { prefs.setThemeAlignment(alignment) }
    }

    fun unhide(key: AppKey) {
        viewModelScope.launch { prefs.setHidden(key, false) }
    }

    /** Imports the picked file that [open] reads. */
    fun importTheme(open: () -> InputStream?) {
        viewModelScope.launch {
            try {
                import(readPickedFile(MAX_THEME_KILOBYTES, open), replace = false)
            } catch (error: RefusedFileException) {
                _dialog.value = SettingsDialog.ThemeRefused(error.message)
            }
        }
    }

    fun confirm(question: SettingsDialog.ReplaceTheme) {
        closeDialog()
        viewModelScope.launch { import(question.text, replace = true) }
    }

    fun askToDelete(theme: ThemeInfo) {
        _dialog.value = SettingsDialog.DeleteTheme(theme.id, theme.name)
    }

    fun confirm(question: SettingsDialog.DeleteTheme) {
        closeDialog()
        viewModelScope.launch { library.delete(question.id) }
    }

    /** Writes the whole setup to the picked file that [open] opens. */
    fun exportBackup(open: () -> OutputStream?): Unit = TODO()

    /** Reads the picked backup that [open] reads, and asks before it replaces anything. */
    fun restoreBackup(open: () -> InputStream?): Unit = TODO()

    private suspend fun import(text: String, replace: Boolean) {
        when (val result = library.import(text, replace)) {
            is ThemeImport.Added -> {}
            is ThemeImport.NeedsConfirm -> _dialog.value = SettingsDialog.ReplaceTheme(result.theme.name, text)
            is ThemeImport.Refused -> _dialog.value = SettingsDialog.ThemeRefused(result.reason)
        }
    }
}
