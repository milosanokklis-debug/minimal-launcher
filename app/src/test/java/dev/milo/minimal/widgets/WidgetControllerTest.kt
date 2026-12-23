package dev.milo.minimal.widgets

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.SavedStateHandle
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.home.AppItem
import dev.milo.minimal.home.HomeItem
import dev.milo.minimal.home.HomeLayout
import dev.milo.minimal.home.HomeStore
import dev.milo.minimal.home.WidgetItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val LAYOUT = stringPreferencesKey("home_layout")

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetControllerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = AppKey("clock", "Provider", 0)
    private val mail = AppKey("mail", "Main", 0)
    private val host = FakeWidgetHost()
    private val saved = SavedStateHandle()

    private inner class Fixture(private val test: TestScope) {
        val data = PreferenceDataStoreFactory.create(scope = test.backgroundScope) {
            folder.root.resolve("settings.preferences_pb")
        }
        val home = HomeStore(data)

        fun controller(scope: CoroutineScope = test) = WidgetController(host, home, saved, scope)

        suspend fun items(): List<HomeItem> {
            test.advanceUntilIdle()
            return home.layout.first().items
        }
    }

    private fun widgetTest(body: suspend Fixture.() -> Unit) =
        runTest(UnconfinedTestDispatcher()) { Fixture(this).body() }

    @Test
    fun anAllowedWidgetIsStoredAtTheEnd() = widgetTest {
        home.toggleFavorite(mail)

        assertNull(controller().pick(clock))

        assertEquals(listOf(AppItem(mail), WidgetItem(1, clock.toString(), 100)), items())
        assertEquals(setOf(1), host.live)
    }

    @Test
    fun aWidgetIsStoredAfterPermissionAndConfigure() = widgetTest {
        host.allowsBind = false
        host.hasConfigure = true
        val controller = controller()

        assertEquals(WidgetPrompt.AskBind(1, clock), controller.pick(clock))
        assertEquals(WidgetPrompt.Configure(1), controller.onBindResult(granted = true))
        assertEquals(emptyList<HomeItem>(), items())
        controller.onConfigureResult(done = true)

        assertEquals(listOf(WidgetItem(1, clock.toString(), 100)), items())
        assertEquals(setOf(1), host.live)
    }

    @Test
    fun aDeniedPermissionStoresNothingAndFreesTheId() = widgetTest {
        host.allowsBind = false
        val controller = controller()
        controller.pick(clock)

        assertNull(controller.onBindResult(granted = false))

        assertEquals(emptyList<HomeItem>(), items())
        assertEquals(listOf(1), host.deleted)
    }

    @Test
    fun aCancelledConfigureStoresNothingAndFreesTheId() = widgetTest {
        host.hasConfigure = true
        val controller = controller()
        assertEquals(WidgetPrompt.Configure(1), controller.pick(clock))

        controller.onConfigureResult(done = false)

        assertEquals(emptyList<HomeItem>(), items())
        assertEquals(listOf(1), host.deleted)
    }

    @Test
    fun aSecondPickIsIgnoredUntilTheFirstEnds() = widgetTest {
        host.hasConfigure = true
        val controller = controller()
        controller.pick(clock)

        assertNull(controller.pick(clock))
        assertEquals(setOf(1), host.live)

        controller.onConfigureResult(done = false)
        assertEquals(WidgetPrompt.Configure(2), controller.pick(clock))
    }

    @Test
    fun anAnswerNobodyWaitsForIsIgnored() = widgetTest {
        host.allowsBind = false
        val controller = controller()
        assertNull(controller.onBindResult(granted = true))
        controller.pick(clock)

        controller.onConfigureResult(done = true)

        assertEquals(emptyList<HomeItem>(), items())
        assertEquals(setOf(1), host.live)
        controller.onBindResult(granted = true)
        assertEquals(1, items().size)
    }

    @Test
    fun aNewControllerFinishesTheAdd() = widgetTest {
        host.allowsBind = false
        host.hasConfigure = true
        controller().pick(clock)

        assertEquals(WidgetPrompt.Configure(1), controller().onBindResult(granted = true))
        controller().onConfigureResult(done = true)

        assertEquals(listOf(WidgetItem(1, clock.toString(), 100)), items())
    }

    @Test
    fun aNewControllerStoresWhatWasNotStoredYet() = widgetTest {
        controller(CoroutineScope(Job().apply { cancel() })).pick(clock)
        assertEquals(emptyList<HomeItem>(), items())

        controller()

        assertEquals(listOf(WidgetItem(1, clock.toString(), 100)), items())
    }

    @Test
    fun aRefusedEditFreesTheId() = widgetTest {
        data.edit { it[LAYOUT] = """{"layoutVersion":2,"items":[]}""" }
        val controller = controller()

        controller.pick(clock)

        assertEquals(emptyList<HomeItem>(), items())
        assertEquals(listOf(1), host.deleted)
    }

    @Test
    fun aWidgetReplacesAnItemRestoredFromAnotherPhoneWithItsId() = widgetTest {
        home.edit { HomeLayout(listOf(WidgetItem(1, "old", 200), AppItem(mail))) }

        controller().pick(clock)

        assertEquals(listOf(AppItem(mail), WidgetItem(1, clock.toString(), 100)), items())
        assertEquals(setOf(1), host.live)
    }

    @Test
    fun removingFreesTheId() = widgetTest {
        val controller = controller()
        controller.pick(clock)
        controller.pick(clock)

        controller.remove(1)

        assertEquals(listOf(WidgetItem(2, clock.toString(), 100)), items())
        assertEquals(listOf(1), host.deleted)
    }

    @Test
    fun aRefusedRemoveKeepsTheId() = widgetTest {
        val controller = controller()
        controller.pick(clock)
        items()
        data.edit { it[LAYOUT] = """{"layoutVersion":2,"items":[{"type":"widget","id":1}]}""" }

        controller.remove(1)

        items()
        assertEquals(setOf(1), host.live)
    }

    @Test
    fun resizingAddsUpAndStaysInBounds() = widgetTest {
        val controller = controller()
        suspend fun height() = (items().single() as WidgetItem).heightDp
        controller.pick(clock)

        controller.resize(1, steps = 1)
        controller.resize(1, steps = 1)
        assertEquals(180, height())

        controller.resize(1, steps = -9)
        assertEquals(40, height())

        controller.resize(1, steps = 99)
        assertEquals(600, height())
    }

    @Test
    fun theFirstHeightIsClamped() = widgetTest {
        val controller = controller()
        host.heightDp = 5
        controller.pick(clock)
        items()
        host.heightDp = 5000
        controller.pick(clock)

        assertEquals(listOf(40, 600), items().map { (it as WidgetItem).heightDp })
    }
}
