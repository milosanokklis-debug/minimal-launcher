package dev.milo.minimal.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import dev.milo.minimal.R
import dev.milo.minimal.apps.SwipeApp
import dev.milo.minimal.drawer.displayName

/** Names the app that a swipe to the right on home opens; a tap asks for another. */
@Composable
internal fun SwipeOption(viewModel: SettingsViewModel) {
    val current by viewModel.swipeApp.collectAsState()
    val apps by viewModel.installedApps.collectAsState()
    PickerOption(R.string.option_swipe, current.displayName()) { onPicked ->
        item {
            PickerRow(stringResource(R.string.swipe_camera_default), current == SwipeApp.Camera) {
                viewModel.setSwipeApp(null)
                onPicked()
            }
        }
        items(apps, key = { it.key.toString() }) { app ->
            PickerRow(app.displayName, (current as? SwipeApp.Chosen)?.app?.key == app.key) {
                viewModel.setSwipeApp(app.key)
                onPicked()
            }
        }
    }
}
