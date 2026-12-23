package dev.milo.minimal.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.SourceApp
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.DrawerScreen
import dev.milo.minimal.drawer.DrawerSide
import dev.milo.minimal.drawer.TestTheme
import dev.milo.minimal.drawer.waitForNoText
import dev.milo.minimal.drawer.waitForText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class HomeFolderTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val notes = sourceApp("Notes")
    private lateinit var home: HomeFixture
    private var hooks by mutableStateOf(HomeMenuHooks())
    private var drawerShown by mutableStateOf(false)

    @Before
    fun showHome() {
        home = HomeFixture(FakeSource(mail, notes), folder)
        compose.setContent {
            TestTheme {
                HomeScreen(home.viewModel, compose.activity, hooks)
                if (drawerShown) DrawerScreen(home.drawer, DrawerSide.LEFT, onClose = {})
            }
        }
        compose.waitUntil(10_000) { home.drawer.list.value.apps.size == 2 }
    }

    private fun openHomeMenu() {
        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.waitForText("New folder")
    }

    private fun storeFolder(vararg apps: SourceApp) {
        home.edit { it.createFolder("f", "Work", apps.map { app -> app.key }) }
        compose.waitForText("Work")
    }

    private fun folders() = home.items().filterIsInstance<FolderItem>()

    private fun checkbox(app: String) =
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox) and hasText(app))

    @Test
    fun aNewFolderShowsOnHome() {
        openHomeMenu()
        compose.tap("New folder")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.saveName(" Games ")

        compose.waitForText("Games")
        compose.onNodeWithText("Save").assertDoesNotExist()
        assertEquals("Games", folders().single().name)
    }

    @Test
    fun menuEntriesWithoutAnOwnerAreDisabled() {
        openHomeMenu()
        listOf("Add widget", "Themes", "Settings").forEach { compose.onNodeWithText(it).assertIsNotEnabled() }
        compose.onNodeWithText("Edit home").assertIsEnabled()

        val calls = mutableListOf<String>()
        hooks = HomeMenuHooks({ calls += "widget" }, { calls += "themes" }, { calls += "settings" })
        compose.tap("Themes")

        assertEquals(listOf("themes"), calls)
        compose.onNodeWithText("Themes").assertDoesNotExist()
    }

    @Test
    fun appsAreCheckedInAndOutOfAFolder() {
        storeFolder(notes)
        compose.longPress("Work")
        compose.tap("Add apps")
        checkbox("Notes").assertIsOn()
        checkbox("Mail").assertIsOff()

        checkbox("Mail").performClick()
        compose.waitForItems(home) { folders().single().apps == listOf(notes.key, mail.key) }
        checkbox("Notes").performClick()
        compose.waitForItems(home) { folders().single().apps == listOf(mail.key) }

        compose.tap("Done")
        compose.tap("Work")
        compose.onNodeWithText("Mail").assertIsDisplayed()
    }

    @Test
    fun aFolderIsRenamedAndDeleted() {
        storeFolder(mail)
        compose.longPress("Work")
        compose.tap("Rename")
        compose.saveName("Fun")
        compose.waitForText("Fun")
        assertEquals(listOf(FolderItem("f", "Fun", listOf(mail.key))), folders())

        compose.longPress("Fun")
        compose.tap("Delete folder")
        compose.waitForNoText("Fun")
        assertEquals(emptyList<HomeItem>(), home.items())
    }

    @Test
    fun anAppIsRemovedFromItsFolder() {
        storeFolder(mail, notes)
        compose.tap("Work")

        compose.longPress("Mail")
        compose.tap("Remove from folder")

        compose.waitForNoText("Mail")
        assertEquals(listOf(notes.key), folders().single().apps)
    }

    @Test
    fun theDrawerPutsAnAppInAnExistingFolder() {
        storeFolder()
        drawerShown = true
        compose.waitForText("Mail")

        compose.longPress("Mail")
        compose.tap("Add to folder")
        compose.onNodeWithTag(FOLDER_PICK_TAG).assertIsDisplayed()
        compose.onNode(hasText("Work") and hasAnyAncestor(isDialog())).performClick()

        compose.waitForItems(home) { folders().single().apps == listOf(mail.key) }
        compose.waitForIdle()
        assertNull(home.store.pendingFolderPick.value)
        compose.onNodeWithTag(FOLDER_PICK_TAG).assertDoesNotExist()
    }

    @Test
    fun theDrawerPutsAnAppInANewFolder() {
        drawerShown = true
        compose.waitForText("Mail")

        compose.longPress("Mail")
        compose.tap("Add to folder")
        compose.tap("New folder")
        compose.saveName("Post")

        compose.waitForItems(home) { folders().map { it.name to it.apps } == listOf("Post" to listOf(mail.key)) }
        assertNull(home.store.pendingFolderPick.value)
    }

    @Test
    fun aDrawerFavoriteShowsOnHome() {
        drawerShown = true
        compose.waitForText("Mail")
        compose.longPress("Mail")
        compose.tap("Add to favorites")
        compose.waitForItems(home) { it == listOf(AppItem(mail.key)) }

        drawerShown = false

        compose.waitForText("Mail")
    }

    @Test
    fun cancelAndTheHomeButtonDropThePick() {
        drawerShown = true
        compose.waitForText("Mail")
        compose.longPress("Mail")
        compose.tap("Add to folder")
        compose.tap("Cancel")
        assertNull(home.store.pendingFolderPick.value)

        compose.longPress("Mail")
        compose.tap("Add to folder")
        compose.pressHome()
        assertNull(home.store.pendingFolderPick.value)
        compose.onNodeWithTag(FOLDER_PICK_TAG).assertDoesNotExist()
    }

    @Test
    fun theHomeButtonClosesMenus() {
        storeFolder(mail)
        compose.longPress("Work")
        compose.onNodeWithText("Delete folder").assertIsDisplayed()

        compose.pressHome()
        compose.onNodeWithText("Delete folder").assertDoesNotExist()

        openHomeMenu()
        compose.pressHome()
        compose.onNodeWithText("New folder").assertDoesNotExist()
    }
}
