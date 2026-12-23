package dev.milo.minimal.settings

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.AppSource
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.home.HomeStore
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeFile
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.theme.ThemeSource
import dev.milo.minimal.widgets.FakeWidgetHost
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder

/** The real settings parts with [bundled] theme files; everything is stored in [folder]. */
class SettingsFixture(folder: TemporaryFolder, vararg bundled: String, source: AppSource = FakeSource()) {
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
    val widgets = FakeWidgetHost()
    val home = HomeStore(data)
    val viewModel by lazy {
        val library = ThemeLibrary(themesFolder, registry)
        val apps = AppRepository(source, prefs, scope, { Locale.US })
        SettingsViewModel(apps, registry, library, Backup(data, library, widgets))
    }

    init {
        runBlocking { registry.reload() }
    }
}

/** Waits until the settings list has a node that matches [node], and scrolls to it. */
fun ComposeTestRule.scrollSettingsTo(node: SemanticsMatcher) = waitUntil(10_000) {
    waitForIdle()
    runCatching { onNodeWithTag(SETTINGS_TAG).performScrollToNode(node) }.isSuccess
}
