package dev.milo.minimal.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.TestTheme
import dev.milo.minimal.drawer.waitForText
import kotlinx.serialization.json.JsonPrimitive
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
class EditHomeTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val notes = sourceApp("Notes")
    private val maps = sourceApp("Maps")
    private val source = FakeSource(mail, notes, maps)
    private val unknown = UnknownItem(JsonPrimitive("later"))
    private val work = FolderItem("f", "Work", listOf(maps.key, notes.key))
    private val widget = WidgetItem(1, "p", 50)
    private val mailItem = AppItem(mail.key)
    private val notesItem = AppItem(notes.key)
    private lateinit var home: HomeFixture

    @Before
    fun editHome() {
        home = HomeFixture(source, folder)
        home.edit { HomeLayout(listOf(mailItem, unknown, notesItem, work, widget)) }
        compose.setContent { TestTheme { HomeScreen(home.viewModel, compose.activity) } }
        compose.waitForText("Mail")
        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.tap("Edit home")
        compose.onNodeWithText("Done").assertIsDisplayed()
    }

    private fun handle(name: String) = compose.onNodeWithContentDescription("Move $name")

    /** Drags the row [name] until its handle is where the one of [target] was. */
    private fun drag(name: String, target: String) {
        fun top(row: String) = handle(row).fetchSemanticsNode().positionInRoot.y
        val distance = top(target) - top(name)
        handle(name).performTouchInput {
            down(center)
            repeat(10) { moveBy(center.copy(x = 0f, y = distance / 10)) }
            up()
        }
        compose.waitForIdle()
    }

    private fun remove(name: String) = compose.onNodeWithContentDescription("Remove $name").performClick()

    @Test
    fun aDroppedRowTakesTheOtherOnesPlaceAndUnknownItemsStay() {
        drag("Mail", target = "Notes")
        compose.waitForItems(home) { it == listOf(notesItem, unknown, mailItem, work, widget) }
        compose.waitForIdle()

        drag("Widget", target = "Notes")
        compose.waitForItems(home) { it == listOf(widget, unknown, notesItem, mailItem, work) }
    }

    @Test
    fun aRowDroppedWhereItWasStays() {
        handle("Mail").performTouchInput {
            down(center)
            moveBy(center.copy(x = 0f, y = 30f))
            moveBy(center.copy(x = 0f, y = -30f))
            up()
        }
        compose.waitForIdle()

        assertEquals(listOf(mailItem, unknown, notesItem, work, widget), home.items())
    }

    @Test
    fun appsOfAnOpenFolderMoveInsideIt() {
        compose.tap("Work")

        drag("Maps", target = "Work")
        assertEquals(listOf(mailItem, unknown, notesItem, work, widget), home.items())

        handle("Maps").performTouchInput {
            down(center)
            repeat(10) { moveBy(center.copy(x = 0f, y = height / 10f)) }
            up()
        }
        val moved = work.copy(apps = listOf(notes.key, maps.key))
        compose.waitForItems(home) { it == listOf(mailItem, unknown, notesItem, moved, widget) }
    }

    @Test
    fun removeDeletesOnlyThatRow() {
        remove("Notes")
        compose.waitForItems(home) { it == listOf(mailItem, unknown, work, widget) }

        remove("Widget")
        compose.waitForItems(home) { it == listOf(mailItem, unknown, work) }
    }

    @Test
    fun aWidgetIsResizedAndRemovedByItsName() {
        val clock = WidgetItem(7, "clock/Provider#0", 120)
        home.widgetHost.labels[7] = "Clock"
        home.edit { HomeLayout(listOf(clock)) }
        compose.waitForText("Clock")

        compose.onNodeWithContentDescription("Make Clock taller").performClick()
        compose.waitForItems(home) { it == listOf(clock.copy(heightDp = 160)) }
        compose.onNodeWithText("160").assertIsDisplayed()

        compose.onNodeWithContentDescription("Make Clock shorter").performClick()
        compose.waitForItems(home) { it == listOf(clock) }

        remove("Clock")
        compose.waitForItems(home) { it.isEmpty() }
        compose.waitUntil(10_000) { home.widgetHost.deleted == listOf(7) }
    }

    @Test
    fun aScreenReaderCanMoveRows() {
        val actions = handle("Mail").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.single { it.label == "Move down" }.action() }

        compose.waitForItems(home) { it == listOf(notesItem, unknown, mailItem, work, widget) }
    }

    @Test
    fun backLeavesEditMode() {
        compose.pressBack()

        assertLeft()
    }

    @Test
    fun theHomeButtonLeavesEditMode() {
        compose.pressHome()

        assertLeft()
    }

    @Test
    fun doneLeavesEditMode() {
        compose.tap("Done")

        assertLeft()
        compose.tap("Mail")
        assertEquals(listOf("launch ${mail.key}"), source.actions)
    }

    private fun assertLeft() {
        compose.onNodeWithText("Done").assertDoesNotExist()
        compose.onNodeWithText("Widget").assertDoesNotExist()
        compose.onNodeWithText("Mail").assertIsDisplayed()
    }

    @Test
    fun theDropPlaceDependsOnTheHeightsPassed() {
        val heights = listOf(100, 40, 60)

        assertEquals(0, dropIndex(0, 20f, heights))
        assertEquals(1, dropIndex(0, 21f, heights))
        assertEquals(1, dropIndex(0, 70f, heights))
        assertEquals(2, dropIndex(0, 71f, heights))
        assertEquals(2, dropIndex(0, 900f, heights))
        assertEquals(1, dropIndex(2, -21f, heights))
        assertEquals(0, dropIndex(2, -900f, heights))
    }
}
