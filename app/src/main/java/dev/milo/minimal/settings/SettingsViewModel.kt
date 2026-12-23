package dev.milo.minimal.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.theme.ThemeRegistry
import kotlinx.coroutines.launch

/** What the settings screen shows and changes. */
class SettingsViewModel(private val prefs: UserPrefs, registry: ThemeRegistry) : ViewModel() {
    val themes = registry.themes

    fun pickTheme(id: String) {
        viewModelScope.launch { prefs.setThemeId(id) }
    }
}
