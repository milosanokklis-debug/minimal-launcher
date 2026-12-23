package dev.milo.minimal.widgets

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.drawer.TestTheme
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.pressBack
import dev.milo.minimal.home.pressHome
import dev.milo.minimal.home.tap
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPickerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val digital = WidgetProvider(AppKey("clock", "Digital", 0), "Digital", "Clock")
    private val analog = WidgetProvider(AppKey("clock", "Analog", 0), "analog", "Clock")
    private val month = WidgetProvider(AppKey("calendar", "Month", 0), "Month", "Calendar")
    private val picked = mutableListOf<AppKey>()
    private var closed = 0

    @Before
    fun showPicker() {
        val host = FakeWidgetHost(listOf(digital, month, analog))
        compose.setContent {
            TestTheme { WidgetPicker(host, compose.activity, onPick = { picked += it }, onClose = { closed++ }) }
        }
    }

    @Test
    fun widgetsAreListedUnderTheirApp() {
        compose.waitForText("Clock")

        val shown = listOf("Calendar", "Month", "Clock", "analog", "Digital")
        assertEquals(shown, shown.sortedBy { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y })
    }

    @Test
    fun aTapReportsTheWidget() {
        compose.tap("Digital")

        assertEquals(listOf(digital.key), picked)
    }

    @Test
    fun backAndHomeCloseIt() {
        compose.pressBack()
        assertEquals(1, closed)

        compose.pressHome()
        assertEquals(2, closed)
    }
}
