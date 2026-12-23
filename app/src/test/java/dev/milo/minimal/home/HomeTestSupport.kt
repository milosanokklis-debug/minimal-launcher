package dev.milo.minimal.home

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.AppSource
import dev.milo.minimal.drawer.DrawerViewModel
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.widgets.FakeWidgetHost
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder

typealias HomeRule = AndroidComposeTestRule<*, out ComponentActivity>

/** The real home screen parts over [source]; the settings live in [folder]. */
class HomeFixture(source: AppSource, folder: TemporaryFolder) {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val data = PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("settings.preferences_pb") }
    private val repository = AppRepository(source, UserPrefs(data), scope, { Locale.US })
    val store = HomeStore(data)
    val widgetHost = FakeWidgetHost()
    val viewModel by lazy { HomeViewModel(repository, store, widgetHost, SavedStateHandle()) }
    val drawer by lazy { DrawerViewModel(repository, store) { Locale.US } }

    fun edit(change: (HomeLayout) -> HomeLayout) = runBlocking { store.edit(change) }

    fun items() = runBlocking { store.layout.first() }.items
}

/** Waits until the stored items satisfy [done] and the rows show them. */
fun HomeRule.waitForItems(home: HomeFixture, done: (List<HomeItem>) -> Boolean) {
    waitUntil(10_000) {
        waitForIdle()
        val items = home.items()
        done(items) && home.viewModel.rows.value.map { it.item } == items.filterIsInstance<KnownItem>()
    }
    waitForIdle()
}

fun HomeRule.longPress(text: String) = onNodeWithText(text).performTouchInput { longClick() }

fun HomeRule.tap(text: String) {
    waitForText(text)
    onNodeWithText(text).performClick()
    waitForIdle()
}

/** Types [name] in the open name dialog and saves it. */
fun HomeRule.saveName(name: String) {
    val field = onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
    field.performTextClearance()
    field.performTextInput(name)
    tap("Save")
}

fun HomeRule.pressHome() {
    runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, Intent()) }
    waitForIdle()
}

fun HomeRule.pressBack() {
    runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
    waitForIdle()
}
