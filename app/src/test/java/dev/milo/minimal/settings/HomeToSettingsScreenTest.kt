package dev.milo.minimal.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import dev.milo.minimal.MainActivity
import dev.milo.minimal.MinimalApp
import dev.milo.minimal.home.HOME_TAG
import dev.milo.minimal.home.homeIntent
import dev.milo.minimal.home.pressBack
import dev.milo.minimal.home.pressHome
import dev.milo.minimal.home.tap
import kotlinx.coroutines.runBlocking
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
class HomeToSettingsScreenTest {
    @get:Rule
    val compose = AndroidComposeTestRule(
        ActivityScenarioRule<MainActivity>(homeIntent().setClassName("dev.milo.minimal", MainActivity::class.java.name)),
    ) { rule ->
        lateinit var home: MainActivity
        rule.scenario.onActivity { home = it }
        home
    }

    @Before
    fun makeNoUpdateCheck() = runBlocking { (compose.activity.application as MinimalApp).prefs.setChecksForUpdates(false) }

    @Test
    fun themesOpensFromTheHomeMenuAndBackReturns() {
        openFromMenu("Themes")
        compose.onNodeWithText("Import theme").assertIsDisplayed()

        compose.pressBack()

        compose.onNodeWithTag(HOME_TAG).assertExists()
        compose.onNodeWithTag(SETTINGS_TAG).assertDoesNotExist()
    }

    @Test
    fun settingsOpensFromTheHomeMenuAndHomeReturns() {
        openFromMenu("Settings")
        compose.onNodeWithText("Settings").assertIsDisplayed()

        compose.pressHome()

        compose.onNodeWithTag(HOME_TAG).assertExists()
        compose.onNodeWithTag(SETTINGS_TAG).assertDoesNotExist()
    }

    private fun openFromMenu(entry: String) {
        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.tap(entry)
        compose.onNodeWithTag(SETTINGS_TAG).assertExists()
        compose.onNodeWithTag(HOME_TAG).assertDoesNotExist()
    }
}
