package dev.milo.minimal.drawer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppMenuTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val source = FakeSource(mail, sourceApp("Notes"))
    private val home = FakeHomeActions()

    private class FakeHomeActions : HomeActions {
        val favorites = MutableStateFlow(emptySet<AppKey>())
        val foldered = mutableListOf<AppKey>()

        override fun isFavorite(key: AppKey) = favorites.map { key in it }
        override suspend fun toggleFavorite(key: AppKey) =
            favorites.update { if (key in it) it - key else it + key }

        override suspend fun addToFolder(key: AppKey) {
            foldered += key
        }
    }

    @Before
    fun showDrawer() {
        val viewModel = drawerViewModel(source, folder, home)
        compose.setContent { TestTheme { DrawerScreen(viewModel, DrawerSide.LEFT, onClose = {}) } }
        compose.waitForText("Mail")
    }

    /** Long-presses the row of [app] and picks [item]. */
    private fun choose(item: String, app: String = "Mail") {
        compose.onNodeWithText(app).performTouchInput { longClick() }
        compose.onNodeWithText(item).performClick()
        compose.waitForIdle()
    }

    /** Types [name] in the rename dialog and saves it. */
    private fun renameTo(name: String) {
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        field.performTextClearance()
        field.performTextInput(name)
        compose.onNodeWithText("Save").performClick()
    }

    @Test
    fun favoriteIsAddedAndThenRemoved() {
        choose("Add to favorites")
        assertEquals(setOf(mail.key), home.favorites.value)
        compose.onNodeWithText("Add to favorites").assertDoesNotExist()

        choose("Remove from favorites")
        assertEquals(emptySet<AppKey>(), home.favorites.value)
    }

    @Test
    fun folderInfoAndUninstallReachTheirOwners() {
        choose("Add to folder")
        choose("App info")
        choose("Uninstall")

        assertEquals(listOf(mail.key), home.foldered)
        assertEquals(listOf("info ${mail.key}", "uninstall ${mail.key}"), source.actions)
    }

    @Test
    fun renameChangesTheNameAndABlankOneRestoresIt() {
        choose("Rename")
        renameTo("Post")
        compose.waitForText("Post")
        compose.onNodeWithText("Mail").assertDoesNotExist()

        choose("Rename", app = "Post")
        renameTo(" ")
        compose.waitForText("Mail")
    }

    @Test
    fun hideRemovesTheRow() {
        choose("Hide")

        compose.waitForNoText("Mail")
        compose.onNodeWithText("Notes").assertIsDisplayed()
    }
}
