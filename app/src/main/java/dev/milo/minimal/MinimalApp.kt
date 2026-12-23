package dev.milo.minimal

import android.app.Application
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.settings.settingsStore
import dev.milo.minimal.theme.AssetThemeSource
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds what the whole app shares, for as long as its process lives. */
class MinimalApp : Application() {
    lateinit var prefs: UserPrefs
        private set
    lateinit var themes: ThemeRegistry
        private set

    override fun onCreate() {
        super.onCreate()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        prefs = UserPrefs(settingsStore)
        themes = ThemeRegistry(FolderThemeSource(filesDir.resolve("themes")), AssetThemeSource(assets), prefs, scope)
        scope.launch { themes.reload() }
    }
}
