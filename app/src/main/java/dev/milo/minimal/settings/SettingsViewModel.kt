package dev.milo.minimal.settings

import androidx.lifecycle.ViewModel
import dev.milo.minimal.theme.ThemeRegistry

/** What the settings screen shows and changes. */
class SettingsViewModel(private val prefs: UserPrefs, registry: ThemeRegistry) : ViewModel() {
    val themes = registry.themes
    val activeTheme = registry.active

    fun pickTheme(id: String): Unit = TODO()
}
