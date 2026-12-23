package dev.milo.minimal.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.OnNewIntentProvider
import dev.milo.minimal.R
import dev.milo.minimal.drawer.OnNewIntent
import dev.milo.minimal.drawer.screenMargin
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.homeBackgroundOf
import dev.milo.minimal.widgets.Line

const val SETTINGS_TAG = "settings"

/** Everything above the theme list is one item of the screen's list. */
private const val THEMES_INDEX = 1

/**
 * The full-screen settings, scrolled to the theme list when [startAtThemes]. Back and a new intent, as Home sends, ask
 * to close it.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    newIntents: OnNewIntentProvider,
    startAtThemes: Boolean,
    onClose: () -> Unit,
) {
    val theme = LocalMinimalTheme.current
    val themes by viewModel.themes.collectAsState()

    BackHandler(onBack = onClose)
    OnNewIntent(newIntents, onClose)
    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(homeBackgroundOf(theme))
            .safeDrawingPadding()
            .padding(horizontal = screenMargin(theme))
            .testTag(SETTINGS_TAG),
        rememberLazyListState(if (startAtThemes) THEMES_INDEX else 0),
    ) {
        item { Heading(R.string.home_settings) }
        item { Heading(R.string.home_themes) }
        items(themes) { info ->
            ThemeRow(info, isActive = info.id == theme.id, onPick = { viewModel.pickTheme(info.id) })
        }
    }
}

@Composable
private fun Heading(text: Int) = Line(
    stringResource(text),
    MaterialTheme.colorScheme.onSurfaceVariant,
    Modifier.padding(top = LocalMinimalTheme.current.spacing.rowDp.dp).semantics { heading() },
)
