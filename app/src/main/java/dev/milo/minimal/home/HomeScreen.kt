package dev.milo.minimal.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.OnNewIntentProvider
import dev.milo.minimal.R
import dev.milo.minimal.apps.Swipe
import dev.milo.minimal.drawer.AppRow
import dev.milo.minimal.drawer.ListRow
import dev.milo.minimal.drawer.MenuItem
import dev.milo.minimal.drawer.NameDialog
import dev.milo.minimal.drawer.OnNewIntent
import dev.milo.minimal.drawer.ThemedMenu
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.drawer.screenMargin
import dev.milo.minimal.drawer.tell
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.page
import dev.milo.minimal.theme.plate

const val HOME_TAG = "home"
const val CLOCK_TAG = "clock"
const val DATE_TAG = "date"

private val SWIPE_LENGTH = 64.dp

private enum class HomePopup { MENU, NEW_FOLDER }

private enum class FolderPopup { MENU, RENAME, APPS }

/**
 * The clock, the date and the home column, which can be edited. A new intent, as Home sends, closes everything that is
 * open on it. Swipes down and up open the apps chosen for them; without one, or from the top of the screen, a swipe down
 * opens [shade]. [widget] draws a widget item. [chooseHomeApp] leads to Android's choice of the home app; it is null while
 * Minimal is the home app, and only then back stays on this screen.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    newIntents: OnNewIntentProvider,
    hooks: HomeMenuHooks = HomeMenuHooks(),
    shade: NotificationShade = LocalContext.current.let { remember(it) { SystemNotificationShade(it) } },
    chooseHomeApp: (() -> Unit)? = null,
    widget: @Composable (WidgetItem) -> Unit = {},
) {
    val theme = LocalMinimalTheme.current
    val haptic = LocalHapticFeedback.current
    val rows by viewModel.rows.collectAsState()
    val pendingFolderPick by viewModel.pendingFolderPick.collectAsState()
    var homePresses by remember { mutableIntStateOf(0) }
    var popup by remember(homePresses) { mutableStateOf<HomePopup?>(null) }
    val openFolders = remember(homePresses) { mutableStateListOf<String>() }
    var isEditing by remember(homePresses) { mutableStateOf(false) }
    val currentShade by rememberUpdatedState(shade)
    val context = LocalContext.current
    val swipeLength = with(LocalDensity.current) { SWIPE_LENGTH.toPx() }
    val verticalSwipe = remember(swipeLength, viewModel, context) {
        VerticalSwipe(
            swipeLength,
            onDown = { fromTop ->
                if (fromTop) currentShade.open()
                else viewModel.openSwipeApp(Swipe.DOWN, context::tell, nothingChosen = { currentShade.open() })
            },
            onUp = { viewModel.openSwipeApp(Swipe.UP, context::tell) },
        )
    }
    val menuLabel = stringResource(R.string.home_menu_open)

    OnNewIntent(newIntents) {
        homePresses++
        viewModel.clearFolderPick()
    }
    BackHandler(enabled = isEditing || chooseHomeApp == null) { isEditing = false }

    fun toggleFolder(id: String) {
        if (!openFolders.remove(id)) openFolders += id
    }

    fun Modifier.homeGestures() = this
        .pointerInput(homePresses) {
            detectTapGestures(
                onLongPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    popup = HomePopup.MENU
                },
            )
        }
        .semantics {
            onLongClick(menuLabel) {
                popup = HomePopup.MENU
                true
            }
        }

    Box(Modifier.fillMaxSize().page(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalSwipeStart(verticalSwipe, WindowInsets.safeDrawing)
                .then(if (isEditing) Modifier else Modifier.nestedScroll(verticalSwipe))
                .verticalScroll(rememberScrollState())
                .testTag(HOME_TAG)
                .then(if (isEditing) Modifier else Modifier.homeGestures())
                .padding(horizontal = screenMargin(theme)),
            horizontalAlignment = rowAlignment(theme),
        ) {
            ClockAndDate()
            Spacer(Modifier.height(theme.spacing.edgeDp.dp))
            if (isEditing) {
                EditHome(rows, viewModel, openFolders, ::toggleFolder, onDone = { isEditing = false })
            } else {
                chooseHomeApp?.let { HomeAppHint(it) }
                rows.forEach { row ->
                    key(row.id) {
                        when (row) {
                            is HomeRow.App -> AppRow(
                                row.app,
                                viewModel,
                                onClick = { viewModel.launch(row.app.key) },
                                menuOpen = remember(homePresses) { mutableStateOf(false) },
                            )
                            is HomeRow.Folder -> FolderRow(
                                row,
                                viewModel,
                                isOpen = row.item.id in openFolders,
                                onToggle = { toggleFolder(row.item.id) },
                                homePresses,
                            )
                            is HomeRow.Widget -> widget(row.item)
                        }
                    }
                }
            }
        }
        when (popup) {
            HomePopup.MENU -> Box(Modifier.align(Alignment.Center)) {
                HomeMenu(
                    hooks,
                    onNewFolder = { popup = HomePopup.NEW_FOLDER },
                    onEdit = { isEditing = true },
                    onDismiss = { popup = null },
                )
            }
            HomePopup.NEW_FOLDER -> NameDialog(
                R.string.home_new_folder,
                name = "",
                blankAllowed = false,
                onSave = { viewModel.createFolder(it) },
                onDismiss = { popup = null },
            )
            null -> {}
        }
        pendingFolderPick?.let { app ->
            FolderPickDialog(
                app,
                rows.filterIsInstance<HomeRow.Folder>().map { it.item },
                viewModel,
                onDismiss = viewModel::clearFolderPick,
            )
        }
    }
}

@Composable
private fun FolderRow(
    row: HomeRow.Folder,
    viewModel: HomeViewModel,
    isOpen: Boolean,
    onToggle: () -> Unit,
    homePresses: Int,
) {
    var popup by remember(homePresses) { mutableStateOf<FolderPopup?>(null) }
    val gap = LocalMinimalTheme.current.spacing.rowDp.dp
    val folder = row.item

    Box {
        ListRow(
            folder.name,
            onToggle,
            stringResource(R.string.folder_menu_open),
            { popup = FolderPopup.MENU },
            Modifier.expandable(isOpen, onToggle),
        )
        when (popup) {
            FolderPopup.MENU -> ThemedMenu(onDismiss = { popup = null }) {
                MenuItem(R.string.menu_rename, { popup = FolderPopup.RENAME })
                MenuItem(R.string.folder_add_apps, { popup = FolderPopup.APPS })
                MenuItem(
                    R.string.folder_delete,
                    {
                        popup = null
                        viewModel.remove(folder)
                    },
                )
            }
            FolderPopup.RENAME -> NameDialog(
                R.string.menu_rename,
                folder.name,
                blankAllowed = false,
                onSave = { viewModel.renameFolder(folder.id, it) },
                onDismiss = { popup = null },
            )
            FolderPopup.APPS -> FolderAppsDialog(folder, viewModel, onDismiss = { popup = null })
            null -> {}
        }
    }
    if (isOpen) {
        Column(Modifier.padding(horizontal = gap)) {
            row.apps.forEach { app ->
                key(app.key) {
                    AppRow(
                        app,
                        viewModel,
                        onClick = { viewModel.launch(app.key) },
                        menuOpen = remember(homePresses) { mutableStateOf(false) },
                        onRemoveFromFolder = { viewModel.takeFromFolder(folder.id, app.key) },
                    )
                }
            }
            if (row.apps.isEmpty()) {
                Text(
                    stringResource(R.string.folder_empty),
                    Modifier.padding(vertical = gap / 2).plate(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

/** Tells screen readers whether a folder is open, and lets them change it. */
internal fun Modifier.expandable(isOpen: Boolean, onToggle: () -> Unit) = semantics {
    val toggle = {
        onToggle()
        true
    }
    if (isOpen) collapse(action = toggle) else expand(action = toggle)
}

@Composable
private fun ClockAndDate() {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    ClockText(
        CLOCK_TAG,
        MaterialTheme.typography.displayLarge,
        MaterialTheme.colorScheme.onBackground,
        pattern = null,
        stringResource(R.string.clock_open),
    ) { context.startOrLog(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
    ClockText(
        DATE_TAG,
        MaterialTheme.typography.headlineLarge,
        MaterialTheme.colorScheme.onSurfaceVariant,
        pattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd") },
        stringResource(R.string.date_open),
    ) {
        context.startOrLog(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
    }
}

/** The current time as [pattern] has it; null is the phone's own 12 or 24 hour time. */
@Composable
private fun ClockText(
    tag: String,
    style: TextStyle,
    color: Color,
    pattern: String?,
    onClickLabel: String,
    onClick: () -> Unit,
) {
    val typeface by LocalFontFamilyResolver.current.resolve(style.fontFamily, style.fontWeight ?: FontWeight.Normal)
    val density = LocalDensity.current
    AndroidView(
        factory = { FittingClock(it).apply { this.tag = tag } },
        Modifier.testTag(tag).clickable(onClickLabel = onClickLabel, onClick = onClick).plate(),
        update = {
            it.setTextColor(color.toArgb())
            it.typeface = typeface as Typeface
            it.largestSize = with(density) { style.fontSize.toPx() }
            val shadow = style.shadow ?: Shadow.None
            it.setShadowLayer(shadow.blurRadius, shadow.offset.x, shadow.offset.y, shadow.color.toArgb())
            if (pattern != null) {
                it.format12Hour = pattern
                it.format24Hour = pattern
            }
        },
    )
}

private fun Context.startOrLog(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (error: ActivityNotFoundException) {
        Log.w("HomeScreen", "no app for $intent", error)
    } catch (error: SecurityException) {
        Log.w("HomeScreen", "not allowed to open $intent", error)
    }
}
