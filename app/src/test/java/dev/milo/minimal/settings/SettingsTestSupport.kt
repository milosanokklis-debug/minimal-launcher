package dev.milo.minimal.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeFile
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.theme.ThemeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder

/** The real settings parts with [bundled] theme files; everything is stored in [folder]. */
class SettingsFixture(folder: TemporaryFolder, vararg bundled: String) {
    private val scope = CoroutineScope(Dispatchers.Default)
    val themesFolder = folder.root.resolve("themes")
    val data = PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("settings.preferences_pb") }
    val prefs = UserPrefs(data)
    val registry = ThemeRegistry(
        FolderThemeSource(themesFolder),
        object : ThemeSource {
            override fun files() = bundled.mapIndexed { index, text -> ThemeFile("$index.json") { text } }
        },
        prefs,
        scope,
    )
    val viewModel by lazy { SettingsViewModel(prefs, registry, ThemeLibrary(themesFolder, registry)) }

    init {
        runBlocking { registry.reload() }
    }
}
