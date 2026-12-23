package dev.milo.minimal

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.milo.minimal.home.HOME_TAG
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DiagTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun openAndBack(entry: String) {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.onNodeWithText(entry).performClick()
        compose.waitForIdle()
        controller.get().onBackPressedDispatcher.onBackPressed()
        compose.onNodeWithTag(HOME_TAG).assertExists()
    }

    private fun full(first: String, second: String?, home: Boolean, check: Boolean) {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        for (entry in listOfNotNull(first, second)) {
            compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
            compose.onNodeWithText(entry).performClick()
            if (check) compose.onNodeWithTag("settings").assertExists()
            if (home) controller.newIntent(android.content.Intent()) else controller.get().onBackPressedDispatcher.onBackPressed()
            compose.onNodeWithTag(HOME_TAG).assertExists()
        }
    }

    @Test fun legacyThemes() = full("Themes", null, false, false)

    @Test fun legacyThemesCheck() = full("Themes", null, false, true)

    @Test fun legacySettingsCheck() = full("Settings", null, false, true)

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun nativeAll() = full("Themes", "Settings", false, true)

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun nativeAllHome() = full("Themes", "Settings", true, true)

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun nativeThemesCheck() = full("Themes", null, false, true)
}
