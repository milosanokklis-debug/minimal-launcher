package dev.milo.minimal.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.milo.minimal.R
import dev.milo.minimal.drawer.ThemedDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val FOLDER = "licenses"

/** Opens the licence texts of the fonts in the APK, which their authors ask to pass on. */
@Composable
internal fun Licenses() {
    var isOpen by remember { mutableStateOf(false) }
    ActionButton(R.string.licenses_show) { isOpen = true }
    if (isOpen) LicensesDialog(onDismiss = { isOpen = false })
}

@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    var texts by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(assets) {
        texts = withContext(Dispatchers.IO) {
            assets.list(FOLDER).orEmpty().sorted().map { file ->
                file.removeSuffix(".txt") + "\n\n" + assets.open("$FOLDER/$file").bufferedReader().use { it.readText() }
            }
        }
    }
    ThemedDialog(
        R.string.licenses,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.done)) } },
    ) {
        LazyColumn {
            items(texts) {
                Text(
                    it,
                    Modifier.padding(bottom = 24.dp),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 12.sp),
                )
            }
        }
    }
}
