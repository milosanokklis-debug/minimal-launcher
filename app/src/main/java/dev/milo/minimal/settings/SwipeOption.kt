package dev.milo.minimal.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.Swipe
import dev.milo.minimal.apps.SwipeApp
import dev.milo.minimal.drawer.displayName

/** Names the app that [swipe] on home opens; a tap asks for another, or for none. */
@Composable
internal fun SwipeOption(viewModel: SettingsViewModel, swipe: Swipe) {
    val current by viewModel.swipeApps.getValue(swipe).collectAsState()
    val apps by viewModel.installedApps.collectAsState()
    val note = if (swipe == Swipe.DOWN && current != SwipeApp.Default) stringResource(R.string.swipe_down_top) else null
    PickerOption(swipe.label, current.displayName(swipe), note) { onPicked ->
        fun pick(key: AppKey?) {
            viewModel.setSwipeApp(swipe, key)
            onPicked()
        }
        item {
            val name = stringResource(R.string.swipe_default, stringResource(swipe.defaultName))
            PickerRow(name, current == SwipeApp.Default) { pick(null) }
        }
        items(apps, key = { it.key.toString() }) { app ->
            PickerRow(app.displayName, (current as? SwipeApp.Chosen)?.app?.key == app.key) { pick(app.key) }
        }
    }
}
