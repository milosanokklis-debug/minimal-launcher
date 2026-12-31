package dev.milo.minimal.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.OnNewIntentProvider
import dev.milo.minimal.R
import dev.milo.minimal.drawer.OnNewIntent
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.drawer.screenMargin
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.homeBackgroundOf
import dev.milo.minimal.theme.page
import dev.milo.minimal.theme.plate
import dev.milo.minimal.update.UpdateNotice
import dev.milo.minimal.update.UpdateSection
import dev.milo.minimal.update.UpdateViewModel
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
    updates: UpdateViewModel,
    newIntents: OnNewIntentProvider,
    startAtThemes: Boolean,
    onClose: () -> Unit,
) {
    val theme = LocalMinimalTheme.current
    val themes by viewModel.themes.collectAsState()
    val hiddenApps by viewModel.hiddenApps.collectAsState()
    val look by viewModel.look.collectAsState()
    val pickers = rememberFilePickers(viewModel)
    var showsLicenses by remember { mutableStateOf(false) }
    val close = {
        viewModel.closeDialog()
        onClose()
    }

    LaunchedEffect(updates) { updates.onSettingsOpened() }
    BackHandler(onBack = close)
    OnNewIntent(newIntents, close)
    LazyColumn(
        Modifier
            .fillMaxSize()
            .page(homeBackgroundOf(theme), isQuiet = true)
            .safeDrawingPadding()
            .padding(horizontal = screenMargin(theme))
            .testTag(SETTINGS_TAG),
        rememberLazyListState(if (startAtThemes) THEMES_INDEX else 0),
    ) {
        item {
            Section(R.string.home_settings) {
                UpdateNotice(updates)
                LookOptions(viewModel)
                SwipeOption(viewModel)
            }
        }
        item {
            Section(R.string.home_themes) {
                ActionButton(R.string.theme_import, pickers.importTheme)
                ActionButton(R.string.victoria_make, pickers.openVictoriaExport)
            }
        }
        items(themes) { info ->
            ThemeRow(
                info,
                isActive = info.id == theme.id,
                onPick = { viewModel.pickTheme(info.id) },
                onDelete = { viewModel.askToDelete(info) },
            )
            if (info.id == theme.id && theme.backdrop == ThemeBackdrop.WALLPAPER) {
                TextColor(look.textColorOn(theme), viewModel::setTextColor)
            }
        }
        item {
            Section(R.string.hidden_apps) {
                if (hiddenApps.isEmpty()) {
                    Line(stringResource(R.string.hidden_none), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(hiddenApps) { HiddenAppRow(it.displayName, onUnhide = { viewModel.unhide(it.key) }) }
        item {
            Section(R.string.backup) {
                ActionButton(R.string.backup_export, pickers.exportBackup)
                ActionButton(R.string.backup_restore, pickers.restoreBackup)
            }
        }
        item { Section(R.string.updates) { UpdateSection(updates) } }
        item { Section(R.string.licenses) { ActionButton(R.string.licenses_show) { showsLicenses = true } } }
    }
    SettingsDialogs(viewModel, pickers.saveVictoriaFile)
    if (showsLicenses) LicensesDialog(onDismiss = { showsLicenses = false })
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalMinimalTheme.current
    Column(
        Modifier.fillMaxWidth().padding(top = theme.spacing.rowDp.dp),
        horizontalAlignment = rowAlignment(theme),
    ) {
        Line(
            stringResource(title),
            MaterialTheme.colorScheme.onSurfaceVariant,
            Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
internal fun ActionButton(@StringRes name: Int, onClick: () -> Unit) =
    TextButton(onClick) { Text(stringResource(name), Modifier.plate()) }

@Composable
private fun HiddenAppRow(name: String, onUnhide: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val label = stringResource(R.string.hidden_unhide_named, name)
    Line(name, MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
    TextButton(onUnhide, Modifier.semantics { contentDescription = label }) {
        Text(stringResource(R.string.hidden_unhide), Modifier.plate())
    }
}
