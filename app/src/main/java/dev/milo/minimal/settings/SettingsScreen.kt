package dev.milo.minimal.settings

import androidx.compose.runtime.Composable
import androidx.core.app.OnNewIntentProvider

const val SETTINGS_TAG = "settings"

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
}
