package dev.milo.minimal.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.Swipe
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.TestTheme
import dev.milo.minimal.drawer.waitForText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VerticalSwipeTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val down = sourceApp("Down")
    private val up = sourceApp("Up")
    private val source = FakeSource(down, up)
    private lateinit var home: HomeFixture
    private var shades = 0

    /** Shows a home screen with [favorites] apps, more than fit when there are many. */
    private fun showHome(favorites: Int = 1) {
        val apps = List(favorites) { sourceApp("App$it") }
        source.installed = apps + down + up
        home = HomeFixture(source, folder)
        home.edit { HomeLayout(apps.map { AppItem(it.key) }) }
        compose.setContent {
            TestTheme { HomeScreen(home.viewModel, compose.activity, shade = { shades++ }) }
        }
        compose.waitForText("App0")
    }

    private fun choose(swipe: Swipe, key: AppKey?) = runBlocking { home.prefs.setSwipeApp(swipe, key) }

    private fun chooseBoth() {
        choose(Swipe.DOWN, down.key)
        choose(Swipe.UP, up.key)
    }

    /** Swipes vertically along the middle; [from] and [to] are parts of the screen's height. */
    private fun swipe(from: Float, to: Float) {
        compose.onRoot().performTouchInput {
            swipe(Offset(centerX, from * height), Offset(centerX, to * height), 400)
        }
        compose.waitForIdle()
    }

    /** Waits for what the swipes did since the last call: opened apps, and "shade". */
    private fun assertDid(vararg expected: String) {
        fun done() = source.actions + List(shades) { "shade" }
        if (expected.isEmpty()) {
            // The choice is read in the background, so give a mistake the time to show.
            Thread.sleep(300)
            compose.waitForIdle()
        } else {
            compose.waitUntil(10_000) { compose.waitForIdle(); done().size >= expected.size }
        }
        assertEquals(expected.toList(), done())
        source.actions.clear()
        shades = 0
    }

    private val opensDown = "launch ${down.key}"
    private val opensUp = "launch ${up.key}"

    @Test
    fun withoutAppsDownOpensTheShadeFromAnywhereAndUpDoesNothing() {
        showHome()

        for (from in listOf(0.1f, 0.3f, 0.6f)) {
            swipe(from, 0.95f)
            assertDid("shade")
        }
        swipe(0.9f, 0.3f)
        assertDid()
    }

    @Test
    fun aSwipeDownOpensItsAppOnlyFromBelowTheTopQuarter() {
        showHome()
        chooseBoth()

        for (from in listOf(0.1f, 0.24f)) {
            swipe(from, 0.9f)
            assertDid("shade")
        }
        for (from in listOf(0.26f, 0.7f)) {
            swipe(from, 0.95f)
            assertDid(opensDown)
        }
    }

    @Test
    fun aSwipeUpOpensItsAppFromAnywhere() {
        showHome()
        chooseBoth()

        for ((from, to) in listOf(0.95f to 0.5f, 0.24f to 0.02f)) {
            swipe(from, to)
            assertDid(opensUp)
        }
    }

    @Test
    fun clearedChoicesGoBackToTheShadeAndNothing() {
        showHome()
        chooseBoth()
        choose(Swipe.DOWN, null)
        choose(Swipe.UP, null)

        swipe(0.5f, 0.9f)
        assertDid("shade")
        swipe(0.9f, 0.5f)
        assertDid()
    }

    @Test
    fun anAppThatIsGoneGivesAMessage() {
        showHome()
        for ((swipe, from, to) in listOf(Triple(Swipe.DOWN, 0.5f, 0.9f), Triple(Swipe.UP, 0.9f, 0.5f))) {
            ShadowToast.reset()
            choose(swipe, sourceApp("Gone").key)

            swipe(from, to)

            compose.waitUntil(10_000) {
                compose.waitForIdle()
                ShadowToast.getTextOfLatestToast() == "The app for this swipe is gone. Choose another in Settings."
            }
        }
        swipe(0.1f, 0.9f)
        assertDid("shade")
    }

    @Test
    fun aShortSwipeDoesNothing() {
        showHome()
        chooseBoth()

        swipe(0.5f, 0.55f)
        swipe(0.55f, 0.5f)
        swipe(0.1f, 0.15f)

        assertDid()
    }

    @Test
    fun aLongHomeScrollsFirstAndOpensNothingInTheSameSwipe() {
        showHome(favorites = 14)
        chooseBoth()

        repeat(4) { swipe(0.95f, 0.05f) }
        source.actions.clear()
        swipe(0.6f, 0.3f)
        assertDid(opensUp)

        swipe(0.5f, 0.6f)
        swipe(0.95f, 0.1f)
        assertDid()
        swipe(0.95f, 0.5f)
        assertDid(opensUp)

        for ((from, opens) in listOf(0.13f to "shade", 0.3f to opensDown)) {
            repeat(3) { swipe(0.3f, 0.95f) }
            swipe(0.6f, 0.5f)
            source.actions.clear()
            swipe(from, 0.95f)
            assertDid()
            swipe(from, 0.95f)
            assertDid(opens)
        }
    }

    @Test
    fun editModeDoesNotOpenThem() {
        showHome()
        chooseBoth()
        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.tap("Edit home")

        swipe(0.1f, 0.95f)
        swipe(0.5f, 0.95f)
        swipe(0.95f, 0.5f)

        assertDid()
    }
}
