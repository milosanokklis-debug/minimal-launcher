package dev.milo.minimal.home

import android.content.Intent
import android.provider.AlarmClock
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.SourceApp
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.DRAWER_TAG
import dev.milo.minimal.drawer.DrawerHost
import dev.milo.minimal.drawer.ICON_TAG
import dev.milo.minimal.drawer.TestTheme
import dev.milo.minimal.drawer.waitForNoText
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.ThemeIcons
import dev.milo.minimal.widgets.WIDGET_TAG
import dev.milo.minimal.widgets.WidgetFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val notes = sourceApp("Notes")
    private val chat = SourceApp(AppKey("chat", "Main", 10), "Chat", isWorkProfile = true)
    private val source = FakeSource(mail, notes, chat)
    private lateinit var home: HomeFixture

    @Before
    fun storeLayout() {
        home = HomeFixture(source, folder)
        home.edit {
            HomeLayout(
                listOf(
                    AppItem(mail.key),
                    FolderItem("work", "Work", listOf(notes.key, chat.key)),
                    WidgetItem(1, "p", 50),
                ),
            )
        }
    }

    private fun showHome(theme: MinimalTheme = MinimalTheme.BuiltIn) {
        compose.setContent { TestTheme(theme) { HomeScreen(home.viewModel, compose.activity) } }
        compose.waitForText("Work")
    }

    @Test
    fun tappingAFolderShowsAndHidesItsApps() {
        showHome()
        compose.onNodeWithText("Notes").assertDoesNotExist()

        compose.tap("Work")
        compose.onNodeWithText("Notes").assertIsDisplayed()
        compose.onNodeWithText("Chat").assertIsDisplayed()

        compose.tap("Work")
        compose.onNodeWithText("Notes").assertDoesNotExist()
    }

    @Test
    fun tappingAnAppLaunchesIt() {
        showHome()

        compose.tap("Mail")
        compose.tap("Work")
        compose.tap("Chat")

        assertEquals(listOf("launch ${mail.key}", "launch ${chat.key}"), source.actions)
    }

    @Test
    fun theHomeButtonClosesAnOpenFolder() {
        showHome()
        compose.tap("Work")

        compose.pressHome()

        compose.onNodeWithText("Notes").assertDoesNotExist()
    }

    @Test
    fun tappingTheClockOpensTheAlarms() {
        showHome()

        compose.onNodeWithTag(CLOCK_TAG).performClick()

        assertEquals(AlarmClock.ACTION_SHOW_ALARMS, shadowOf(compose.activity).nextStartedActivity.action)
    }

    @Test
    fun tappingTheDateOpensTheCalendar() {
        showHome()

        compose.onNodeWithTag(DATE_TAG).performClick()

        val started = shadowOf(compose.activity).nextStartedActivity
        assertEquals(setOf(Intent.CATEGORY_APP_CALENDAR), started.selector?.categories)
    }

    @Test
    fun aMissingClockOrCalendarAppIsNoCrash() {
        shadowOf(compose.activity.application).checkActivities(true)
        showHome()

        compose.onNodeWithTag(CLOCK_TAG).performClick()
        compose.onNodeWithTag(DATE_TAG).performClick()

        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun longPressOpensTheAppMenu() {
        showHome()

        compose.longPress("Mail")
        compose.tap("Remove from favorites")

        compose.waitForNoText("Mail")
    }

    @Test
    fun hiddenAppsAreNotShownButStayStored() {
        showHome()
        val stored = home.items()
        compose.longPress("Mail")
        compose.tap("Hide")
        compose.waitForNoText("Mail")

        compose.tap("Work")
        compose.longPress("Notes")
        compose.tap("Hide")
        compose.waitForNoText("Notes")

        compose.onNodeWithText("Chat").assertIsDisplayed()
        assertEquals(stored, home.items())
    }

    @Test
    fun aWidgetItemIsDrawnByItsSlot() {
        compose.setContent {
            TestTheme {
                HomeScreen(home.viewModel, compose.activity) { Text("Widget ${it.id} of ${it.provider}") }
            }
        }

        compose.waitForText("Widget 1 of p")
    }

    private fun showWidgets() = compose.setContent {
        TestTheme { HomeScreen(home.viewModel, compose.activity) { WidgetFrame(it, home.widgetHost) } }
    }

    @Test
    fun aWidgetHasItsStoredHeight() {
        home.widgetHost.labels[1] = "Clock"
        showWidgets()
        compose.waitForText("Work")

        compose.onNodeWithTag(WIDGET_TAG).assertHeightIsEqualTo(50.dp)
        compose.onNodeWithText("Widget unavailable").assertDoesNotExist()
    }

    @Test
    fun aWidgetWhoseAppIsGoneSaysSo() {
        home.widgetHost.labels[1] = "Clock"
        showWidgets()
        compose.waitForText("Work")

        home.widgetHost.labels.clear()
        home.widgetHost.changes.value++

        compose.waitForText("Widget unavailable")
        compose.onNodeWithTag(WIDGET_TAG).assertHeightIsEqualTo(50.dp)
    }

    @Test
    fun aRestoredWidgetIsDrawnOnceItIsAllowedAgain() {
        val clock = AppKey("clock", "Provider", 0)
        home.edit { HomeLayout(listOf(WidgetItem(1, clock.toString(), 100))) }
        home.widgetHost.allowsBind = false
        showWidgets()
        compose.waitForText("Widget unavailable")

        compose.runOnUiThread { home.viewModel.widgets.pick(clock) }
        home.widgetHost.labels[1] = "Clock"
        compose.runOnUiThread { home.viewModel.widgets.onBindResult(granted = true) }

        compose.waitForNoText("Widget unavailable")
        compose.onNodeWithTag(WIDGET_TAG).assertIsDisplayed()
    }

    @Test
    fun anUninstalledAppDisappears() {
        showHome()

        source.installed = listOf(notes, chat)

        compose.waitForNoText("Mail")
        compose.waitForItems(home) { items -> items.none { it is AppItem } }
        compose.onNodeWithText("Work").assertIsDisplayed()
    }

    @Test
    fun iconsShowOnlyWhenTheThemeHasThem() {
        showHome(MinimalTheme.BuiltIn.copy(icons = ThemeIcons.ORIGINAL))

        assertEquals(1, compose.onAllNodesWithTag(ICON_TAG, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun test_873d0296_homeGesturesStillWork() {
        home.edit { HomeLayout(listOf(AppItem(mail.key), AppItem(notes.key))) }
        var shades = 0
        compose.setContent {
            TestTheme {
                DrawerHost(home.drawer, compose.activity) {
                    HomeScreen(home.viewModel, compose.activity, shade = { shades++ })
                }
            }
        }

        compose.tap("Mail")
        assertEquals(listOf("launch ${mail.key}"), source.actions)

        compose.onNodeWithTag(HOME_TAG).performTouchInput { swipe(center, bottomCenter) }
        compose.waitForIdle()
        assertEquals(1, shades)

        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter - Offset(0f, 5f)) }
        compose.tap("Edit home")
        compose.onNodeWithContentDescription("Move Mail").performTouchInput {
            swipe(center, center + Offset(0f, 1.2f * height), 500)
        }
        compose.waitForItems(home) { it == listOf(AppItem(notes.key), AppItem(mail.key)) }
        compose.onNodeWithTag(DRAWER_TAG).assertDoesNotExist()
    }
}
