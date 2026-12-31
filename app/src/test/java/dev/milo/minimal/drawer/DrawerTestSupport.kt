package dev.milo.minimal.drawer

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.AppSource
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.settings.settingsStore
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.colorSchemeOf
import dev.milo.minimal.theme.typographyOf
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import org.junit.rules.TemporaryFolder

/** A home screen where nothing is a favorite and the actions do nothing. */
object NoHomeActions : HomeActions {
    override fun isFavorite(key: AppKey) = flowOf(false)

    override suspend fun toggleFavorite(key: AppKey) = Unit

    override suspend fun addToFolder(key: AppKey) = Unit
}

/** The real apps and settings over [source]; the settings live in [folder]. */
fun appRepository(source: AppSource, folder: TemporaryFolder): AppRepository {
    val scope = CoroutineScope(Dispatchers.Default)
    val store = settingsStore(scope) { folder.root.resolve("settings.preferences_pb") }
    return AppRepository(source, UserPrefs(store), scope, { Locale.US })
}

fun drawerViewModel(source: AppSource, folder: TemporaryFolder, home: HomeActions = NoHomeActions) =
    DrawerViewModel(appRepository(source, folder), home, { Locale.US })

@Composable
fun TestTheme(theme: MinimalTheme = MinimalTheme.BuiltIn, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMinimalTheme provides theme) {
        MaterialTheme(colorSchemeOf(theme), typography = typographyOf(theme), content = content)
    }
}

fun ComposeTestRule.waitForText(text: String) =
    waitUntil(10_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

fun ComposeTestRule.waitForNoText(text: String) =
    waitUntil(10_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }
