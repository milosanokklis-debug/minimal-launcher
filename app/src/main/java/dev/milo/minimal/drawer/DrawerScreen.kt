package dev.milo.minimal.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.homeBackgroundOf

/** The full-screen app list with its search. Asks to be closed on back and after launching an app. */
@Composable
fun DrawerScreen(viewModel: DrawerViewModel, side: DrawerSide, onClose: () -> Unit) {
    val theme = LocalMinimalTheme.current
    val query by viewModel.query.collectAsState()
    val list by viewModel.list.collectAsState()
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    var touched by remember { mutableStateOf<LetterTouch?>(null) }
    val margin = screenMargin(theme)

    fun touch(touch: LetterTouch?) {
        val isNewLetter = touch?.letter != touched?.letter
        touched = touch
        val row = list.letterRows[touch?.letter] ?: return
        if (!isNewLetter) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        listState.requestScrollToItem(row)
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
        val withApps = list.letterRows.keys
        val hasLetters = withApps.isNotEmpty()
        Box(
            Modifier
                .fillMaxSize()
                .then(if (hasLetters) Modifier.letterTouches(list.letters, withApps, side, margin, ::touch) else Modifier),
        ) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = margin), listState) {
                items(list.apps, key = { it.key.toString() }) { app ->
                    AppRow(app, viewModel, onClick = { if (viewModel.launch(app.key)) onClose() })
                }
            }
            if (hasLetters) LetterStrip(list.letters, withApps, touched?.letter, side, margin)
            touched?.let { LetterBubble(it, side, margin) }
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
