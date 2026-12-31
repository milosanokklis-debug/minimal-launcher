package dev.milo.minimal.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.theme.AppFont
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.MAX_THEME_KILOBYTES
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.ThemeImport
import dev.milo.minimal.theme.ThemeInfo
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.victoria.NotTaken
import dev.milo.minimal.victoria.VictoriaResult
import dev.milo.minimal.victoria.convertVictoriaExport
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

    /** Asks before the backup file [text] replaces the setup. */
    data class RestoreBackup(val text: String) : SettingsDialog

    data class Restored(val widgetsLeftOut: Int) : SettingsDialog

    /** Asks before [text], the Victoria file made with the theme [themeName], is saved. */
    data class SaveVictoria(val themeName: String, val text: String, val notTaken: List<NotTaken>) : SettingsDialog

    data class VictoriaSaved(val notTaken: List<NotTaken>) : SettingsDialog

    /** The file was not imported, restored or written, as [title] says. */
    data class FileRefused(@StringRes val title: Int, val reason: String) : SettingsDialog

    data object NoFileApp : SettingsDialog

    data class ColorRefused(val typed: String) : SettingsDialog
}

private const val MAX_VICTORIA_KILOBYTES = 1024

private val OPAQUE_COLOR = Regex("#[0-9A-Fa-f]{6}")

/** What the settings screen shows and changes. */
class SettingsViewModel(
    private val apps: AppRepository,
    private val registry: ThemeRegistry,
    private val library: ThemeLibrary,
    private val backup: Backup,
) : ViewModel() {
    private val prefs = apps.prefs
    private val _dialog = MutableStateFlow<SettingsDialog?>(null)
    val themes = registry.themes
    val dialog: StateFlow<SettingsDialog?> = _dialog.asStateFlow()

    private var victoriaFile: SettingsDialog.SaveVictoria? = null

    /** The chosen theme and overrides. */
    val look: StateFlow<ThemePrefs> = prefs.theme
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemePrefs(null, 1f, null))

    val hiddenApps: StateFlow<List<AppEntry>> = apps.apps
        .map { all -> all.filter { it.hidden } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** All apps, those hidden from the lists too. */
    val installedApps = apps.apps
    val swipeApp = apps.swipeApp

    fun closeDialog() {
        _dialog.value = null
    }

    fun pickTheme(id: String) {
        viewModelScope.launch { prefs.setThemeId(id) }
    }

    fun setBackground(background: Background) {
        viewModelScope.launch { prefs.setBackground(background) }
    }

    /** Null brings the theme's own back. */
    fun setFont(font: AppFont?) {
        viewModelScope.launch { prefs.setThemeFont(font) }
    }

    fun setFontScale(scale: Float?) {
        viewModelScope.launch { prefs.setThemeFontScale(scale) }
    }

    /**
     * Uses [color] for all text when it is a `#RRGGBB`; null brings the theme's own back. A theme that shows the bare
     * wallpaper has its own choice.
     */
    fun setTextColor(color: String?) {
        if (color != null && !OPAQUE_COLOR.matches(color)) {
            _dialog.value = SettingsDialog.ColorRefused(color)
            return
        }
        val isOnWallpaper = registry.active.value.backdrop == ThemeBackdrop.WALLPAPER
        viewModelScope.launch { if (isOnWallpaper) prefs.setWallpaperTextColor(color) else prefs.setThemeTextColor(color) }
    }

    fun setAlignment(alignment: ThemeAlignment?) {
        viewModelScope.launch { prefs.setThemeAlignment(alignment) }
    }

    /** Null is the phone's camera app. */
    fun setSwipeApp(key: AppKey?) {
        viewModelScope.launch { prefs.setSwipeApp(key) }
    }

    fun unhide(key: AppKey) {
        viewModelScope.launch { prefs.setHidden(key, false) }
    }

    /** Imports the picked file that [open] reads. */
    fun importTheme(open: () -> InputStream?) {
        launchFor(R.string.theme_refused) { import(readPickedFile(MAX_THEME_KILOBYTES, open), replace = false) }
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
    fun exportBackup(open: () -> OutputStream?) {
        launchFor(R.string.backup_export_refused) { writePickedFile(backup.export(), open) }
    }

    /** Reads the picked backup that [open] reads, and asks before it replaces anything. */
    fun restoreBackup(open: () -> InputStream?) {
        launchFor(R.string.backup_restore_refused) {
            _dialog.value = SettingsDialog.RestoreBackup(readPickedFile(MAX_BACKUP_KILOBYTES, open))
        }
    }

    fun confirm(question: SettingsDialog.RestoreBackup) {
        closeDialog()
        launchFor(R.string.backup_restore_refused) {
            _dialog.value = SettingsDialog.Restored(backup.restore(question.text))
        }
    }

    /** Converts the picked Victoria export that [open] reads with the active theme, and asks before it is saved. */
    fun makeVictoriaFile(open: () -> InputStream?) {
        launchFor(R.string.victoria_refused) {
            val export = readPickedFile(MAX_VICTORIA_KILOBYTES, open)
            val theme = registry.active.value
            _dialog.value = when (val result = convertVictoriaExport(export, theme)) {
                is VictoriaResult.Converted -> SettingsDialog.SaveVictoria(theme.name, result.text, result.notTaken)
                is VictoriaResult.Refused -> SettingsDialog.FileRefused(R.string.victoria_refused, result.reason)
            }
        }
    }

    fun confirm(question: SettingsDialog.SaveVictoria) {
        closeDialog()
        victoriaFile = question
    }

    /** Writes the confirmed Victoria file to the picked file that [open] opens. */
    fun saveVictoriaFile(open: () -> OutputStream?) {
        launchFor(R.string.victoria_not_saved) {
            // Null when Android ended the app while the file picker was open:
            // https://developer.android.com/guide/components/activities/activity-lifecycle
            val file = victoriaFile ?: throw RefusedFileException("make the file again")
            writePickedFile(file.text, open)
            _dialog.value = SettingsDialog.VictoriaSaved(file.notTaken)
        }
    }

    /** Tells that no app on the phone can pick a file. */
    fun reportNoFileApp() {
        _dialog.value = SettingsDialog.NoFileApp
    }

    /** Runs [action]; when a file is refused, a dialog with the title [refused] shows the reason. */
    private fun launchFor(@StringRes refused: Int, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (error: RefusedFileException) {
                _dialog.value = SettingsDialog.FileRefused(refused, error.message)
            }
        }
    }

    private suspend fun import(text: String, replace: Boolean) {
        when (val result = library.import(text, replace)) {
            is ThemeImport.Added -> {}
            is ThemeImport.NeedsConfirm -> _dialog.value = SettingsDialog.ReplaceTheme(result.theme.name, text)
            is ThemeImport.Refused -> _dialog.value = SettingsDialog.FileRefused(R.string.theme_refused, result.reason)
        }
    }
}
