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

    @Test fun widgets() = openAndBack("Add widget")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun widgetsNative() = openAndBack("Add widget")

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun themesNative() = openAndBack("Themes")

    @Test fun settings() = openAndBack("Settings")
}
