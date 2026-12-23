package dev.milo.minimal

import android.app.Application
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.LauncherAppSource
import dev.milo.minimal.home.HomeStore
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.settings.settingsStore
import dev.milo.minimal.theme.AssetThemeSource
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.widgets.AndroidWidgetHost
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds what the whole app shares, for as long as its process lives. */
class MinimalApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var prefs: UserPrefs
        private set
    lateinit var themes: ThemeRegistry
        private set
    val apps by lazy { AppRepository(LauncherAppSource(this), prefs, scope, Locale::getDefault) }
    val home by lazy { HomeStore(settingsStore) }
    val widgets by lazy { AndroidWidgetHost(this) }

    override fun onCreate() {
        super.onCreate()
        prefs = UserPrefs(settingsStore)
        themes = ThemeRegistry(FolderThemeSource(filesDir.resolve("themes")), AssetThemeSource(assets), prefs, scope)
        scope.launch { themes.reload() }
    }
}
