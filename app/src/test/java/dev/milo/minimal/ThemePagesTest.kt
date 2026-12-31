package dev.milo.minimal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.DrawerScreen
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.AppItem
import dev.milo.minimal.home.CLOCK_TAG
import dev.milo.minimal.home.DATE_TAG
import dev.milo.minimal.home.HomeFixture
import dev.milo.minimal.home.HomeLayout
import dev.milo.minimal.home.HomeScreen
import dev.milo.minimal.theme.BackdropProvider
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.HomeThemeProvider
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.ParsedTheme
import dev.milo.minimal.theme.READABLE
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.ThemeParser
import dev.milo.minimal.theme.contrast
import dev.milo.minimal.theme.themeColor
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The checks that docs/themes.md asks for, of every file in `themes/` on many screens. The pictures of home and the app
 * list are in `app/build/theme-pictures` afterwards.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemePagesTest(private val file: String, private val screen: String, private val fontScale: Float) {
    private val folder = TemporaryFolder()
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers(screen)
                RuntimeEnvironment.setFontScale(fontScale)
            }
        })
        .around(folder)
        .around(compose)

    private val theme = (ThemeParser.parse(File("../themes/$file").readText()) as ParsedTheme.Valid).theme
    private val apps = listOf("Mail", "Maps", "A rather long name of an app").map { sourceApp(it) }

    private fun takePicture(page: String) {
        compose.waitForIdle()
        val root: View = compose.activity.window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(picture))
        val folder = File("build/theme-pictures").apply { mkdirs() }
        File(folder, "${theme.id}-$screen-font-$fontScale-$page.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun homeAndTheAppListFitTheScreen() {
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        val home = HomeFixture(FakeSource(*apps.toTypedArray()), folder)
        home.edit { HomeLayout(apps.map { AppItem(it.key) }) }
        var showsHome by mutableStateOf(true)
        compose.setContent {
            MinimalThemeProvider(theme) {
                BackdropProvider(ownText = null, wallpaper = null) {
                    HomeThemeProvider(Background.THEME, wallpaper = null) {
                        if (showsHome) HomeScreen(home.viewModel, compose.activity) else DrawerScreen(home.drawer, onClose = {})
                    }
                }
            }
        }
        compose.waitForText("Mail")
        takePicture("home")
        val width = compose.activity.window.decorView.width
        val texts = listOf(compose.onNodeWithTag(CLOCK_TAG), compose.onNodeWithTag(DATE_TAG), compose.onNodeWithText("Mail"))
        for (box in texts.map { it.fetchSemanticsNode().boundsInRoot }) {
            assertTrue("$box is not on a screen $width wide", !box.isEmpty && box.left >= 0 && box.right <= width)
        }

        showsHome = false
        compose.waitForText("Search")
        takePicture("app-list")
    }

    @Test
    fun theTextIsReadable() {
        if (theme.backdrop == ThemeBackdrop.WALLPAPER) return
        val background = themeColor(theme.colors.background).copy(alpha = 1f)
        fun contrastOf(color: String) = contrast(themeColor(color), background)
        for ((name, color) in listOf("text" to theme.colors.text, "accent" to theme.colors.accent)) {
            assertTrue("colors.$name has a contrast of ${contrastOf(color)}, less than $READABLE", contrastOf(color) >= READABLE)
        }
        assertTrue("colors.dimText has a contrast of ${contrastOf(theme.colors.dimText)}, less than 3", contrastOf(theme.colors.dimText) >= 3)
    }

    companion object {
        private val SCREENS = listOf(
            "w320dp-h480dp-mdpi" to 1f,
            "w360dp-h640dp-xhdpi" to 0.85f,
            "w360dp-h640dp-xhdpi" to 2f,
            "w640dp-h360dp-land-xhdpi" to 1f,
            "w411dp-h1005dp-xhdpi" to 1f,
            "w411dp-h280dp-land-xhdpi" to 1f,
            "w690dp-h829dp-xhdpi" to 1f,
            "w800dp-h1280dp-xhdpi" to 1f,
            "w1280dp-h800dp-land-xhdpi" to 2f,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} on {1}, font scale {2}")
        fun themesAndScreens() = File("../themes").listFiles { file -> file.extension == "json" }.orEmpty().sorted()
            .flatMap { file -> SCREENS.map { (screen, fontScale) -> arrayOf(file.name, screen, fontScale) } }
    }
}
