package dev.milo.minimal

import android.app.Application
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.LauncherAppSource
import dev.milo.minimal.home.HomeStore
import dev.milo.minimal.settings.Backup
import dev.milo.minimal.settings.SettingsStore
import dev.milo.minimal.settings.ThemePrefs
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.settings.settingsFile
import dev.milo.minimal.theme.AssetThemeSource
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.update.Updater
import dev.milo.minimal.update.factsOf
import dev.milo.minimal.update.installedFacts
import dev.milo.minimal.widgets.AndroidWidgetHost
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Holds what the whole app shares, for as long as its process lives. */
class MinimalApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Every section's settings go here. */
    private val store by lazy { SettingsStore(settingsFile) }
    lateinit var prefs: UserPrefs
        private set
    lateinit var themes: ThemeRegistry
        private set
    lateinit var look: StateFlow<ThemePrefs>
        private set
    lateinit var themeLibrary: ThemeLibrary
        private set
    val apps by lazy { AppRepository(LauncherAppSource(this), prefs, scope, Locale::getDefault) }
    val home by lazy { HomeStore(store) }
    val widgets by lazy { AndroidWidgetHost(this) }
    val updater by lazy { Updater(BuildConfig.UPDATE_URL, cacheDir.resolve("updates"), this::installedFacts, this::factsOf) }
    val backup by lazy { Backup(store, themeLibrary, widgets) }

    /** The one open home screen; see [MainActivity.replaceOpenHome]. */
    var openHome: MainActivity? = null

    override fun onCreate() {
        super.onCreate()
        prefs = UserPrefs(store)
        look = prefs.theme.stateIn(scope, SharingStarted.Eagerly, ThemePrefs(null, 1f, null))
        val folder = filesDir.resolve("themes")
        themes = ThemeRegistry(FolderThemeSource(folder), AssetThemeSource(assets), prefs, scope)
        themeLibrary = ThemeLibrary(folder, themes)
        scope.launch { themes.reload() }
    }
}
