package dev.milo.minimal.home

import android.appwidget.AppWidgetHost
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.MainActivity
import dev.milo.minimal.MinimalApp
import dev.milo.minimal.drawer.waitForNoText
import dev.milo.minimal.drawer.waitForText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers

private const val HINT = "Make Minimal your home app"

/** Only on API 26: on 35 the wallpaper's colors can arrive after a test, which hangs Compose in the next one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class HomeAppTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<MinimalApp>()
    private val packages = shadowOf(app.packageManager)
    private val other = ComponentName("com.other", "com.other.Home")
    private val opened = mutableListOf<ActivityController<MainActivity>>()

    /** Robolectric drops what still waits on the main thread, and Compose then waits for it in all later tests. */
    @After
    fun close() {
        compose.waitForIdle()
        opened.forEach { if (!it.get().isDestroyed) it.close() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun setOtherHomeApp() {
        packages.addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = other.packageName
                name = other.className
                applicationInfo = ApplicationInfo().apply { packageName = other.packageName }
            },
        )
        val filter = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addCategory(Intent.CATEGORY_DEFAULT)
            priority = 1
        }
        packages.addIntentFilterForActivity(other, filter)
    }

    private fun addScreen(settings: String) {
        val screen = ComponentName("com.android.settings", settings)
        packages.addActivityIfNotPresent(screen)
        packages.addIntentFilterForActivity(screen, IntentFilter(settings).apply { addCategory(Intent.CATEGORY_DEFAULT) })
    }

    private fun open(category: String) =
        Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN).addCategory(category)).also { opened += it }

    @Test
    fun theHintIsThereOnlyWhileAnotherAppIsTheHomeApp() {
        setOtherHomeApp()
        val activity = open(Intent.CATEGORY_LAUNCHER).setup()
        compose.waitForText(HINT)
        compose.onNodeWithText(HINT).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

        activity.pause()
        packages.removeActivity(other)
        activity.resume()
        compose.waitForNoText(HINT)

        activity.pause()
        setOtherHomeApp()
        activity.resume()
        compose.waitForText(HINT)
    }

    @Test
    fun backLeavesOnlyWhileAnotherAppIsTheHomeApp() {
        setOtherHomeApp()
        val activity = open(Intent.CATEGORY_LAUNCHER).setup().get()
        compose.waitForText(HINT)

        assertFalse(activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun theHintOpensTheHomeAppSettings() {
        setOtherHomeApp()
        addScreen(Settings.ACTION_HOME_SETTINGS)
        addScreen(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        shadowOf(app).checkActivities(true)
        open(Intent.CATEGORY_LAUNCHER).setup()
        compose.waitForText(HINT)

        compose.onNodeWithText(HINT).performClick()

        assertEquals(Settings.ACTION_HOME_SETTINGS, shadowOf(app).nextStartedActivity.action)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aPhoneWithoutThatScreenOpensTheDefaultAppsOrSaysSo() {
        setOtherHomeApp()
        shadowOf(app).checkActivities(true)
        open(Intent.CATEGORY_LAUNCHER).setup()
        compose.waitForText(HINT)

        compose.onNodeWithText(HINT).performClick()
        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals("This phone has no screen to choose the home app.", ShadowToast.getTextOfLatestToast())

        addScreen(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        compose.onNodeWithText(HINT).performClick()
        assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun theIconOfTheHomeAppLeadsToTheOpenHomeScreen() {
        val home = open(Intent.CATEGORY_HOME).setup().get()

        val byIcon = open(Intent.CATEGORY_LAUNCHER).create().get()

        assertTrue(byIcon.isFinishing)
        assertFalse(home.isFinishing)
        assertTrue(shadowOf(app).nextStartedActivity.hasCategory(Intent.CATEGORY_HOME))
    }

    @Test
    fun aNewHomeScreenClosesTheOneOpenedByTheIcon() {
        setOtherHomeApp()
        val byIcon = open(Intent.CATEGORY_LAUNCHER).setup().get()
        packages.removeActivity(other)

        val home = open(Intent.CATEGORY_HOME).setup().get()

        assertTrue(byIcon.isFinishing)
        assertFalse(home.isFinishing)
    }

    @Test
    fun widgetsStillUpdateWhenTheOldHomeScreenStopsAfterTheNewOneStarted() {
        setOtherHomeApp()
        val byIcon = open(Intent.CATEGORY_LAUNCHER).setup()
        val home = open(Intent.CATEGORY_HOME).setup()
        val host = shadowOf(ReflectionHelpers.getField<AppWidgetHost>(app.widgets, "host"))

        byIcon.pause().stop()
        assertTrue(host.isListening)

        home.pause().stop()
        assertFalse(host.isListening)
    }
}
