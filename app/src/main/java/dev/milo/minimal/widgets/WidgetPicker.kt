package dev.milo.minimal.widgets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.OnNewIntentProvider
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.drawer.OnNewIntent
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.drawer.screenMargin
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.homeBackgroundOf
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.milo.minimal.theme.page
import dev.milo.minimal.theme.plate

/** The full-screen list of the phone's widgets by app. Back and a new intent, as Home sends, ask to close it. */
@Composable
fun WidgetPicker(host: WidgetHost, newIntents: OnNewIntentProvider, onPick: (AppKey) -> Unit, onClose: () -> Unit) {
    val theme = LocalMinimalTheme.current
    val colors = MaterialTheme.colorScheme
    var apps by remember { mutableStateOf(emptyList<List<WidgetProvider>>()) }
    LaunchedEffect(host) { apps = withContext(Dispatchers.IO) { byApp(host.providers()) } }

    BackHandler(onBack = onClose)
    OnNewIntent(newIntents, onClose)
    LazyColumn(
        Modifier
            .fillMaxSize()
            .page(homeBackgroundOf(theme), isQuiet = true)
            .safeDrawingPadding()
            .padding(horizontal = screenMargin(theme)),
    ) {
        apps.forEach { widgets ->
            item {
                Line(
                    widgets.first().appName,
                    colors.onSurfaceVariant,
                    Modifier.padding(top = theme.spacing.rowDp.dp).semantics { heading() },
                )
            }
            items(widgets) { Line(it.label, colors.onBackground, Modifier.clickable { onPick(it.key) }) }
        }
    }
}

/** A line of [text] as wide as the screen allows, aligned as the theme says. */
@Composable
internal fun Line(text: String, color: Color, modifier: Modifier = Modifier) {
    val theme = LocalMinimalTheme.current
    Column(
        modifier.fillMaxWidth().padding(vertical = theme.spacing.rowDp.dp / 2),
        horizontalAlignment = rowAlignment(theme),
    ) {
        Text(text, Modifier.plate(), color = color, style = MaterialTheme.typography.bodyLarge)
    }
}

/** [providers] in one list per app and profile; the lists are sorted by app name, and each by widget name. */
private fun byApp(providers: List<WidgetProvider>): List<List<WidgetProvider>> {
    val collator = Collator.getInstance()
    return providers
        .sortedWith(compareBy(collator) { it.label })
        .groupBy { it.key.packageName to it.key.userSerial }
        .values
        .sortedWith(compareBy(collator) { it.first().appName })
}
