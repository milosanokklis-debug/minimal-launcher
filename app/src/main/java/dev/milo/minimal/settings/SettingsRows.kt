package dev.milo.minimal.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.plate

private val MIN_ROW_HEIGHT = 56.dp

/** How large the chosen values are beside the names of the settings. */
private const val SMALL = 0.8f

/** A group of the settings page: a thin line, its name, and its rows. */
@Composable
internal fun Section(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalMinimalTheme.current
    val gap = theme.spacing.rowDp.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = rowAlignment(theme)) {
        HorizontalDivider(Modifier.padding(top = gap * 2, bottom = gap * 1.5f), color = MaterialTheme.colorScheme.outline)
        Text(
            stringResource(title),
            Modifier.padding(bottom = gap / 2).semantics { heading() }.plate(),
            MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
        )
        content()
    }
}

@Composable
internal fun SmallText(text: String, color: Color, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodyLarge
    Text(text, modifier.plate(), color = color, style = style.copy(fontSize = style.fontSize * SMALL))
}

/** A row as wide as the page that does [onClick]. */
@Composable
private fun TappableRow(modifier: Modifier, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = MIN_ROW_HEIGHT)
        .padding(vertical = LocalMinimalTheme.current.spacing.rowDp.dp / 2),
    Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    rowAlignment(LocalMinimalTheme.current),
    content,
)

/** A setting with its chosen [value] below its name, and a [note] below that. */
@Composable
internal fun ValueRow(@StringRes title: Int, value: String, note: String? = null, onClick: () -> Unit) {
    val name = stringResource(title)
    val label = stringResource(R.string.option_choice, name, value)
    val semantics = Modifier.semantics {
        contentDescription = label
        note?.let { stateDescription = it }
    }
    TappableRow(semantics, onClick) {
        Text(name, Modifier.plate(), MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyLarge)
        SmallText(value, MaterialTheme.colorScheme.onSurfaceVariant)
        note?.let { SmallText(it, MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
internal fun ActionButton(@StringRes name: Int, onClick: () -> Unit) = TappableRow(Modifier, onClick) {
    Text(
        stringResource(name),
        Modifier.plate(),
        MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** A setting with its choices below its name; [choices] gets the name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Options(@StringRes title: Int, choices: @Composable (String) -> Unit) {
    val theme = LocalMinimalTheme.current
    val gap = theme.spacing.rowDp.dp
    val name = stringResource(title)
    Column(Modifier.fillMaxWidth().padding(vertical = gap / 2), horizontalAlignment = rowAlignment(theme)) {
        Text(name, Modifier.plate(), MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodyLarge)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap, rowAlignment(theme)),
            verticalArrangement = Arrangement.Center,
        ) { choices(name) }
    }
}
