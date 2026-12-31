package dev.milo.minimal.settings

import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.AppSource
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.home.HomeStore
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeFile
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.theme.ThemeSource
import dev.milo.minimal.update.Installer
import dev.milo.minimal.update.PackageFacts
import dev.milo.minimal.update.UpdateViewModel
import dev.milo.minimal.update.Updater
import dev.milo.minimal.widgets.FakeWidgetHost
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder

/** Where nothing answers. */
private const val NO_SERVER = "http://127.0.0.1:1/latest"

/**
 * The real settings parts with [bundled] theme files; everything but a downloaded update is stored in [folder].
 * Without a [latestUrl] the daily check finds no server and leaves [data] alone.
 */
class SettingsFixture(
    folder: TemporaryFolder,
    vararg bundled: String,
    source: AppSource = FakeSource(),
    private val latestUrl: String? = null,
) {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Dispatchers.Default)
    val themesFolder = folder.root.resolve("themes")
    val data = store(folder, "settings")
    val prefs = UserPrefs(data)
    private val updatePrefs = if (latestUrl == null) UserPrefs(store(folder, "updates")) else prefs
    val registry = ThemeRegistry(
        FolderThemeSource(themesFolder),
        object : ThemeSource {
            override fun files() = bundled.mapIndexed { index, text -> ThemeFile("$index.json") { text } }
        },
        prefs,
        scope,
    )
    val widgets = FakeWidgetHost()
    val home = HomeStore(data)
    val viewModel by lazy {
        val library = ThemeLibrary(themesFolder, registry)
        val apps = AppRepository(source, prefs, scope, { Locale.US })
        SettingsViewModel(apps, registry, library, Backup(data, library, widgets))
    }

    var now = 1_800_000_000_000
    var installed = PackageFacts("dev.milo.minimal", 1, "0.1.1", setOf("aa"))
    var downloaded: PackageFacts? = installed.copy(versionCode = 2, versionName = "0.1.2")
    val updatesFolder = context.cacheDir.resolve("updates")
    private val savedState = SavedStateHandle()
    var updates = newUpdates()

    /** What the updates start from again after Android has ended the app. */
    fun newUpdates(): UpdateViewModel {
        val updater = Updater(latestUrl ?: NO_SERVER, updatesFolder, { installed }, { downloaded }, timeoutMillis = 60_000)
        return UpdateViewModel(updater, updatePrefs, Installer(context), savedState) { now }
    }

    private fun store(folder: TemporaryFolder, name: String) =
        PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("$name.preferences_pb") }

    init {
        runBlocking { registry.reload() }
    }
}

/** Waits until the settings list has a node that matches [node], and scrolls to it. */
fun ComposeTestRule.scrollSettingsTo(node: SemanticsMatcher) = waitUntil(10_000) {
    waitForIdle()
    runCatching { onNodeWithTag(SETTINGS_TAG).performScrollToNode(node) }.isSuccess
}
