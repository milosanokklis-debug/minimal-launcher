package dev.milo.minimal.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.SwipeApp
import dev.milo.minimal.drawer.ThemedDialog
import dev.milo.minimal.drawer.displayName
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.plate

/** Names the app that a swipe to the right on home opens; a tap asks for another. */
@Composable
internal fun SwipeOption(viewModel: SettingsViewModel) {
    val swipeApp by viewModel.swipeApp.collectAsState()
    var isPicking by remember { mutableStateOf(false) }
    Options(R.string.option_swipe) { group ->
        val name = swipeApp.displayName()
        val label = stringResource(R.string.option_choice, group, name)
        TextButton({ isPicking = true }, Modifier.semantics { contentDescription = label }) {
            Text(name, Modifier.plate(), style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (isPicking) SwipeAppDialog(viewModel, swipeApp, onDismiss = { isPicking = false })
}

@Composable
private fun SwipeAppDialog(viewModel: SettingsViewModel, current: SwipeApp, onDismiss: () -> Unit) {
    val apps by viewModel.installedApps.collectAsState()

    fun pick(key: AppKey?) {
        viewModel.setSwipeApp(key)
        onDismiss()
    }

    ThemedDialog(
        R.string.option_swipe,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.rename_cancel)) } },
    ) {
        LazyColumn {
            item { AppChoice(stringResource(R.string.swipe_camera_default), current == SwipeApp.Camera) { pick(null) } }
            items(apps, key = { it.key.toString() }) { app ->
                AppChoice(app.displayName, (current as? SwipeApp.Chosen)?.app?.key == app.key) { pick(app.key) }
            }
        }
    }
}

@Composable
private fun AppChoice(name: String, isSelected: Boolean, onClick: () -> Unit) {
    val gap = LocalMinimalTheme.current.spacing.rowDp.dp
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(isSelected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = gap / 2),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(isSelected, onClick = null)
        Text(name, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyLarge)
    }
}
