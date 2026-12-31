package dev.milo.minimal.widgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.milo.minimal.R
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.home.WidgetItem
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.plate

const val WIDGET_TAG = "widget"

/** The widget [item] at its stored height, or a line of text when its app is gone. */
@Composable
fun WidgetFrame(item: WidgetItem, host: WidgetHost) {
    val theme = LocalMinimalTheme.current
    val changes by host.changes.collectAsState()
    val isAvailable = remember(item.id, changes) { host.label(item.id) != null }
    Column(
        Modifier
            .padding(vertical = theme.spacing.rowDp.dp / 2)
            .fillMaxWidth()
            .height(item.heightDp.dp)
            .testTag(WIDGET_TAG),
        horizontalAlignment = rowAlignment(theme),
    ) {
        if (isAvailable) {
            // The gap in a drawing keeps the thin parts of a widget visible.
            AndroidView(factory = { host.createView(it, item.id) }, Modifier.fillMaxSize().plate(DpSize.Zero))
        } else {
            Text(
                stringResource(R.string.widget_unavailable),
                Modifier.plate(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
