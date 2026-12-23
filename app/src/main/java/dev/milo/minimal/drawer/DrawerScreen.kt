package dev.milo.minimal.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.ThemeIcons
import dev.milo.minimal.theme.homeBackgroundOf
import kotlinx.coroutines.launch

const val ICON_TAG = "appIcon"

private val GRAYSCALE = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The full-screen app list with its search. Asks to be closed on back and after launching an app. */
@Composable
fun DrawerScreen(viewModel: DrawerViewModel, side: DrawerSide, onClose: () -> Unit) {
    val theme = LocalMinimalTheme.current
    val query by viewModel.query.collectAsState()
    val list by viewModel.list.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var touchedLetter by remember { mutableStateOf<String?>(null) }
    val margin = maxOf(theme.spacing.edgeDp.dp, MIN_TOUCH_WIDTH)

    fun touch(letter: String?) {
        if (letter == touchedLetter) return
        touchedLetter = letter
        val row = list.letterRows[letter] ?: return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { listState.scrollToItem(row) }
    }

    BackHandler(onBack = onClose)
    DisposableEffect(viewModel) { onDispose { viewModel.setQuery("") } }
    LaunchedEffect(list.query) { listState.scrollToItem(0) }
    Column(
        Modifier
            .fillMaxSize()
            .background(homeBackgroundOf(theme))
            .safeDrawingPadding(),
    ) {
        SearchField(
            query,
            viewModel::setQuery,
            onSubmit = { if (viewModel.submit()) onClose() },
            Modifier.padding(horizontal = margin),
        )
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = margin), listState) {
                items(list.apps, key = { it.key.toString() }) { app ->
                    AppRow(app, viewModel, onClick = { if (viewModel.launch(app.key)) onClose() })
                }
            }
            if (list.letterRows.isNotEmpty()) {
                LetterStrip(
                    list.letterRows.keys.toList(),
                    touchedLetter,
                    ::touch,
                    Modifier.width(margin).align(
                        when (side) {
                            DrawerSide.LEFT -> AbsoluteAlignment.CenterLeft
                            DrawerSide.RIGHT -> AbsoluteAlignment.CenterRight
                        },
                    ),
                )
            }
            touchedLetter?.let { LetterBubble(it, Modifier.align(Alignment.Center)) }
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onSubmit: () -> Unit, modifier: Modifier) {
    val theme = LocalMinimalTheme.current
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleLarge.copy(
        color = colors.onBackground,
        textAlign = when (theme.alignment) {
            ThemeAlignment.START -> TextAlign.Start
            ThemeAlignment.CENTER -> TextAlign.Center
            ThemeAlignment.END -> TextAlign.End
        },
    )
    BasicTextField(
        query,
        onQuery,
        modifier.fillMaxWidth().padding(vertical = theme.spacing.rowDp.dp),
        textStyle = style,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onSubmit() }),
        singleLine = true,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { field ->
            Box {
                if (query.isEmpty()) {
                    Text(
                        stringResource(R.string.drawer_search),
                        Modifier.fillMaxWidth(),
                        color = colors.onSurfaceVariant,
                        style = style,
                    )
                }
                field()
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(app: AppEntry, viewModel: DrawerViewModel, onClick: () -> Unit) {
    val theme = LocalMinimalTheme.current
    val gap = theme.spacing.rowDp.dp
    val alignment = when (theme.alignment) {
        ThemeAlignment.START -> Alignment.Start
        ThemeAlignment.CENTER -> Alignment.CenterHorizontally
        ThemeAlignment.END -> Alignment.End
    }
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.menu_open),
                    onLongClick = { menuOpen = true },
                    onClick = onClick,
                )
                .padding(vertical = gap / 2),
            horizontalArrangement = Arrangement.spacedBy(gap, alignment),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (theme.icons != ThemeIcons.NONE) {
                AppIcon(app, viewModel, if (theme.icons == ThemeIcons.MONO) GRAYSCALE else null)
            }
            Text(
                app.displayName,
                color = MaterialTheme.colorScheme.onBackground,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (menuOpen) DrawerAppMenu(app, viewModel, onDismiss = { menuOpen = false })
    }
}

@Composable
private fun DrawerAppMenu(app: AppEntry, viewModel: DrawerViewModel, onDismiss: () -> Unit) {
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
        onDismiss,
    )
}

/** As tall as the label's text. The space is kept while the icon loads, so rows do not jump. */
@Composable
private fun AppIcon(app: AppEntry, viewModel: DrawerViewModel, filter: ColorFilter?) {
    val fontSize = MaterialTheme.typography.bodyLarge.fontSize
    val size = with(LocalDensity.current) { fontSize.toDp() }
    val sizePx = with(LocalDensity.current) { fontSize.roundToPx() }
    var icon by remember(app.key, sizePx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(app.key, sizePx) { icon = viewModel.icon(app.key, sizePx) }
    Box(Modifier.size(size).testTag(ICON_TAG)) {
        icon?.let { Image(it, contentDescription = null, colorFilter = filter) }
    }
}
