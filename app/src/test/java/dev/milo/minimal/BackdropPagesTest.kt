package dev.milo.minimal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.drawer.DrawerScreen
import dev.milo.minimal.drawer.LETTER_STRIP_TAG
import dev.milo.minimal.drawer.waitForText
import dev.milo.minimal.home.AppItem
import dev.milo.minimal.home.CLOCK_TAG
import dev.milo.minimal.home.DATE_TAG
import dev.milo.minimal.home.FolderItem
import dev.milo.minimal.home.HOME_TAG
import dev.milo.minimal.home.HomeFixture
import dev.milo.minimal.home.HomeLayout
import dev.milo.minimal.home.HomeScreen
import dev.milo.minimal.home.WidgetItem
import dev.milo.minimal.home.tap
import dev.milo.minimal.settings.SettingsFixture
import dev.milo.minimal.settings.SettingsScreen
import dev.milo.minimal.settings.THEME_PREVIEW_TAG
import dev.milo.minimal.settings.scrollSettingsTo
import dev.milo.minimal.theme.BackdropProvider
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.HomeThemeProvider
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.ParsedTheme
import dev.milo.minimal.theme.READABLE
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.ThemeParser
import dev.milo.minimal.theme.contrast
import dev.milo.minimal.theme.page
import dev.milo.minimal.widgets.FakeWidgetHost
import dev.milo.minimal.widgets.WIDGET_TAG
import dev.milo.minimal.widgets.WidgetFrame
import dev.milo.minimal.widgets.WidgetPicker
import dev.milo.minimal.widgets.WidgetProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The bitmaps are see-through where a page shows the phone's wallpaper. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackdropPagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val mail = sourceApp("Mail")
    private val maps = sourceApp("Maps")
    private val home by lazy { HomeFixture(FakeSource(mail, maps), folder) }
    private var background by mutableStateOf(Background.THEME)
    private var wallpaper by mutableStateOf<Color?>(null)

    private fun themeFile(id: String) = File("../themes/$id.json").readText()

    private fun show(id: String, ownText: Color? = null, page: @Composable () -> Unit) {
        val theme = (ThemeParser.parse(themeFile(id)) as ParsedTheme.Valid).theme
        compose.setContent {
            MinimalThemeProvider(theme) {
                BackdropProvider(ownText, wallpaper) { HomeThemeProvider(background, wallpaper, page) }
            }
        }
    }

    /** The page without the title bar of the test activity, so that places on it are those of the nodes. */
    private fun draw(): Bitmap {
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.waitForIdle()
        val root: View = compose.activity.window.decorView
        root.background = null
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }

    private val isPageText = SemanticsMatcher("shows text") {
        SemanticsProperties.Text in it.config || SemanticsProperties.EditableText in it.config || it.isTagged(PLATED_TAGS)
    }

    private fun SemanticsNode.isTagged(tags: Set<String>) = config.getOrNull(SemanticsProperties.TestTag) in tags

    /** Checks that each of [expected] and all other text has a plate just beside it, and the page itself has none. */
    private fun assertPlatesOverTheWallpaper(vararg expected: String) {
        expected.forEach { compose.waitForText(it) }
        val screen = draw()
        val nodes = compose.onAllNodes(isPageText, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("only ${nodes.size} texts", nodes.size >= expected.size)
        for (node in nodes) {
            val box = node.boundsInRoot
            if (box.isEmpty || box.bottom > screen.height) continue
            val x = if (node.isTagged(setOf(LETTER_STRIP_TAG))) box.left + 1 else box.left - 2
            val alpha = android.graphics.Color.alpha(screen.getPixel(x.toInt(), box.center.y.toInt()))
            assertTrue("${node.config} has $alpha of 255 behind it", alpha >= 178)
        }
        val edge = (0 until screen.height).count { screen.getPixel(1, it) == 0 }
        assertTrue("the edge shows the wallpaper in $edge of ${screen.height} rows", edge > screen.height * 9 / 10)
    }

    @Test
    fun theHomeAppHint() {
        show("wallpaper") { HomeScreen(home.viewModel, compose.activity, chooseHomeApp = {}) }

        assertPlatesOverTheWallpaper("Make Minimal your home app")
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp", fontScale = 2f)
    fun theHomeAppHintFitsOnASmallPhoneWithLargeText() {
        show("wallpaper") { HomeScreen(home.viewModel, compose.activity, chooseHomeApp = {}) }
        val hint = compose.onNodeWithText("Make Minimal your home app").performScrollTo()

        val results = mutableListOf<TextLayoutResult>()
        hint.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertFalse(results.single().hasVisualOverflow)
        val shown = hint.fetchSemanticsNode()
        assertEquals(shown.size.width.toFloat(), shown.boundsInRoot.width)
        assertEquals(shown.size.height.toFloat(), shown.boundsInRoot.height)
    }

    @Test
    fun homeAndItsEditMode() {
        home.edit { HomeLayout(listOf(AppItem(mail.key), FolderItem("f", "Work", emptyList()))) }
        show("wallpaper") { HomeScreen(home.viewModel, compose.activity) }
        compose.tap("Work")
        assertPlatesOverTheWallpaper("Mail", "Work", "Empty folder")

        compose.onNodeWithTag(HOME_TAG).performTouchInput { longClick(bottomCenter.copy(y = height - 10f)) }
        compose.tap("Edit home")
        assertPlatesOverTheWallpaper("Done", "Mail", "Work")
    }

    @Test
    fun appList() {
        show("wallpaper") { DrawerScreen(home.drawer, onClose = {}) }

        assertPlatesOverTheWallpaper("Search", "Mail", "Maps")
        val name = compose.onNodeWithText("Mail", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val alpha = android.graphics.Color.alpha(draw().getPixel(name.left.toInt() + 1, name.top.toInt() + 1))
        assertTrue("the plate of the letters covers the name: $alpha", alpha <= 180)
    }

    @Test
    fun widgetList() {
        val host = FakeWidgetHost(listOf(WidgetProvider(AppKey("clock", "Digital", 0), "Digital", "Clock")))
        show("wallpaper") { WidgetPicker(host, compose.activity, onPick = {}, onClose = {}) }

        assertPlatesOverTheWallpaper("Clock", "Digital")
    }

    @Test
    fun settingsAndThemes() {
        val settings = SettingsFixture(folder, themeFile("wallpaper"))
        show("wallpaper") { SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = false, onClose = {}) }

        assertPlatesOverTheWallpaper("Settings", "Font size", "Import theme", "This theme has its own background")

        compose.scrollSettingsTo(hasText("Check once a day"))
        assertPlatesOverTheWallpaper("Updates", "Installed version: ${BuildConfig.VERSION_NAME}", "Update Minimal", "Check once a day")
    }

    @Test
    fun theDrawingLeavesRoomAroundEachTextAlsoAfterScrolling() {
        val settings = SettingsFixture(folder, themeFile("aquatic"))
        show("aquatic") { SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = false, onClose = {}) }
        val water = android.graphics.Color.parseColor("#04203D")
        fun assertRoomAround(text: String) {
            val screen = draw()
            val box = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            for (y in box.top.toInt()..box.bottom.toInt()) for (x in listOf(box.left.toInt() - 4, box.right.toInt() + 4)) {
                assertEquals("beside $text at $x, $y", water, screen.getPixel(x, y))
            }
        }

        compose.waitForText("Font size")
        assertRoomAround("Font size")
        compose.scrollSettingsTo(hasText("Check once a day"))
        assertRoomAround("Installed version: ${BuildConfig.VERSION_NAME}")
    }

    @Test
    fun aTextColorThatIsHardToReadOnTheWaterGetsALightRoom() {
        show("aquatic", ownText = Color.Black) { DrawerScreen(home.drawer, onClose = {}) }
        compose.waitForText("Mail")

        val screen = draw()
        val box = compose.onNodeWithText("Mail", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val beside = screen.getPixel(box.left.toInt() - 4, box.center.y.toInt())
        assertEquals(android.graphics.Color.WHITE, beside)
    }

    @Test
    fun theDrawingLeavesRoomForAWidget() {
        show("aquatic") {
            Column(Modifier.fillMaxSize().page(Color.Black)) {
                WidgetFrame(WidgetItem(1, "clock/Analog", 300), FakeWidgetHost().apply { labels[1] = "Clock" })
            }
        }
        compose.waitForIdle()

        val water = android.graphics.Color.parseColor("#04203D")
        fun letters(screen: Bitmap, rows: IntRange) = rows.sumOf { y -> (0 until screen.width).count { screen.getPixel(it, y) != water } }
        val screen = draw()
        val box = compose.onNodeWithTag(WIDGET_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(0, letters(screen, box.top.toInt() until box.bottom.toInt()))
        assertTrue("no drawing below the widget", letters(screen, box.bottom.toInt() + 30 until screen.height) > 0)
    }

    @Test
    fun pickingAThemeKeepsThePageOpen() {
        var theme by mutableStateOf(MinimalTheme.BuiltIn)
        var starts = 0
        compose.setContent {
            MinimalThemeProvider(theme) { BackdropProvider(ownText = null, wallpaper) { LaunchedEffect(Unit) { starts++ } } }
        }
        for (backdrop in ThemeBackdrop.entries + ThemeBackdrop.NONE) {
            theme = MinimalTheme.BuiltIn.copy(backdrop = backdrop)
            compose.waitForIdle()
        }

        assertEquals(1, starts)
    }

    @Test
    fun thePreviewShowsTheWallpaperEvenOnAnOpaquePage() {
        val settings = SettingsFixture(folder, themeFile("wallpaper"))
        show("paper") { SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = true, onClose = {}) }
        compose.waitForText("Wallpaper")
        val screen = draw()

        val previews = compose.onAllNodes(hasTestTag(THEME_PREVIEW_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val seeThrough = previews.map { screen.getPixel(it.right.toInt() - 9, it.center.y.toInt()) == 0 }
        assertEquals(1, seeThrough.count { it })
    }

    @Test
    fun theBackgroundSettingChangesNothingAndTheWallpaperDoesAtOnce() {
        show("wallpaper") { HomeScreen(home.viewModel, compose.activity) }
        val dark = draw()
        background = Background.WALLPAPER
        assertTrue(dark.sameAs(draw()))

        wallpaper = Color.White
        assertTrue(!dark.sameAs(draw()))
    }

    @Test
    fun theDrawingIsBehindHomeWithEitherBackground() {
        show("aquatic") { HomeScreen(home.viewModel, compose.activity) }
        val water = android.graphics.Color.parseColor("#04203D")
        val screens = Background.entries.map {
            background = it
            draw()
        }

        assertTrue(screens[0].sameAs(screens[1]))
        val lowerHalf = IntArray(screens[0].width * screens[0].height / 2)
        screens[0].getPixels(lowerHalf, 0, screens[0].width, 0, screens[0].height / 2, screens[0].width, screens[0].height / 2)
        assertTrue("water", lowerHalf.count { it == water } > lowerHalf.size / 2)
        assertTrue("art", lowerHalf.count { it != water } > lowerHalf.size / 100)
        compose.onNodeWithTag(CLOCK_TAG).assertIsDisplayed()
    }

    @Test
    fun aCheckMarkIsReadableInItsBox() {
        lateinit var colors: ColorScheme
        var id by mutableStateOf("wallpaper")
        compose.setContent {
            MinimalThemeProvider((ThemeParser.parse(themeFile(id)) as ParsedTheme.Valid).theme) {
                BackdropProvider(ownText = null, wallpaper) { colors = MaterialTheme.colorScheme }
            }
        }
        for (theme in listOf("wallpaper", "aquatic")) {
            for (main in listOf(null, Color.Black, Color.White)) {
                id = theme
                wallpaper = main
                compose.waitForIdle()
                val contrast = contrast(colors.onPrimary, colors.primary)
                assertTrue("$theme over $main: $contrast", contrast >= READABLE)
            }
        }
    }

    @Test
    fun theFontSizeButtonsHaveAFrameOnlyOverADrawing() {
        val settings = SettingsFixture(folder)
        var id by mutableStateOf("aquatic")
        compose.setContent {
            MinimalThemeProvider((ThemeParser.parse(themeFile(id)) as ParsedTheme.Valid).theme) {
                BackdropProvider(ownText = null, wallpaper) {
                    SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = false, onClose = {})
                }
            }
        }
        for ((theme, framed) in listOf("aquatic" to true, "paper" to false)) {
            id = theme
            val screen = draw()
            for (label in listOf("Smaller font", "Larger font")) {
                val box = compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot
                val x = box.center.x.toInt()
                val above = (box.top.toInt()..box.center.y.toInt()).map { screen.getPixel(x - 10, it) }
                val frame = (ThemeParser.parse(themeFile(id)) as ParsedTheme.Valid).theme.colors.dimText
                assertEquals("$label in $theme", framed, android.graphics.Color.parseColor(frame) in above)
            }
        }
    }

    private companion object {
        val PLATED_TAGS = setOf(CLOCK_TAG, DATE_TAG, LETTER_STRIP_TAG)
    }
}
