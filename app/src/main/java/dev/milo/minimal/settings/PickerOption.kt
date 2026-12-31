package dev.milo.minimal.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.drawer.ThemedDialog
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.plate

/** An option whose [choices] are too many to show beside it: it names the [current] one, and a tap lists them all. */
@Composable
internal fun PickerOption(
    @StringRes title: Int,
    current: String,
    choices: LazyListScope.(onPicked: () -> Unit) -> Unit,
) {
    var isPicking by remember { mutableStateOf(false) }
    val close = { isPicking = false }
    Options(title) { group ->
        val label = stringResource(R.string.option_choice, group, current)
        TextButton({ isPicking = true }, Modifier.semantics { contentDescription = label }) {
            Text(current, Modifier.plate(), style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (isPicking) {
        ThemedDialog(
            title,
            onDismiss = close,
            confirmButton = { TextButton(close) { Text(stringResource(R.string.rename_cancel)) } },
        ) { LazyColumn { choices(close) } }
    }
}

/** One choice of a [PickerOption], in the letters of [font] if it has one of its own. */
@Composable
internal fun PickerRow(name: String, isSelected: Boolean, font: FontFamily? = null, onClick: () -> Unit) {
    val gap = LocalMinimalTheme.current.spacing.rowDp.dp
    val style = MaterialTheme.typography.bodyLarge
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
        Text(name, color = MaterialTheme.colorScheme.onBackground, style = style.copy(fontFamily = font ?: style.fontFamily))
    }
}
