package dev.milo.minimal.drawer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.ThemeIcons
import dev.milo.minimal.theme.plate

const val ICON_TAG = "appIcon"

private val GRAYSCALE = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The space beside rows: the theme's, but enough for the drawer's letters. */
internal fun screenMargin(theme: MinimalTheme) = maxOf(theme.spacing.edgeDp.dp, EDGE_WIDTH)

internal fun rowAlignment(theme: MinimalTheme) = when (theme.alignment) {
    ThemeAlignment.START -> Alignment.Start
    ThemeAlignment.CENTER -> Alignment.CenterHorizontally
    ThemeAlignment.END -> Alignment.End
}

/** The row of [app]; a long press opens its menu. [onRemoveFromFolder] is for a row in a folder. */
@Composable
internal fun AppRow(
    app: AppEntry,
    viewModel: AppActionsViewModel,
    onClick: () -> Unit,
    menuOpen: MutableState<Boolean> = remember { mutableStateOf(false) },
    onRemoveFromFolder: (() -> Unit)? = null,
) {
    val icons = LocalMinimalTheme.current.icons
    Box {
        ListRow(app.displayName, onClick, stringResource(R.string.menu_open), { menuOpen.value = true }) {
            if (icons != ThemeIcons.NONE) {
                AppIcon(app, viewModel, if (icons == ThemeIcons.MONO) GRAYSCALE else null)
            }
        }
        if (menuOpen.value) {
            val isFavorite by remember(app.key) { viewModel.isFavorite(app.key) }.collectAsState(false)
            AppMenu(
                app,
                isFavorite,
                onToggleFavorite = { viewModel.toggleFavorite(app.key) },
                onAddToFolder = { viewModel.addToFolder(app.key) },
                onRename = { viewModel.rename(app.key, it) },
                onHide = { viewModel.hide(app.key) },
                onAppInfo = { viewModel.appInfo(app.key) },
                onUninstall = { viewModel.uninstall(app.key) },
                onDismiss = { menuOpen.value = false },
                onRemoveFromFolder,
            )
        }
    }
}

/** A line of [text] as wide as the screen allows, after [icon]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListRow(
    text: String,
    onClick: () -> Unit,
    onLongClickLabel: String,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit = {},
) {
    val theme = LocalMinimalTheme.current
    val gap = theme.spacing.rowDp.dp
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onClick = onClick)
            .padding(vertical = gap / 2),
        horizontalArrangement = Arrangement.spacedBy(gap, rowAlignment(theme)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(
            text,
            Modifier.plate(),
            color = MaterialTheme.colorScheme.onBackground,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** As tall as the label's text. The space is kept while the icon loads, so rows do not jump. */
@Composable
private fun AppIcon(app: AppEntry, viewModel: AppActionsViewModel, filter: ColorFilter?) {
    val fontSize = MaterialTheme.typography.bodyLarge.fontSize
    val size = with(LocalDensity.current) { fontSize.toDp() }
    val sizePx = with(LocalDensity.current) { fontSize.roundToPx() }
    var icon by remember(app.key, sizePx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(app.key, sizePx) { icon = viewModel.icon(app.key, sizePx) }
    Box(Modifier.size(size).testTag(ICON_TAG)) {
        icon?.let { Image(it, contentDescription = null, colorFilter = filter) }
    }
}
