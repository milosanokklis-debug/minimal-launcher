package dev.milo.minimal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextClock
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.home.CLOCK_TAG
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.ThemeInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [FakeWallpaper::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeThemeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<MinimalApp>()
    private val home = Robolectric.buildActivity(MainActivity::class.java)

    /** Robolectric drops what still waits on the main thread, and Compose then waits for it in all later tests. */
    @After
    fun closeHome() {
        home.close()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun themeFilesAreLoadedAtStart() {
        runBlocking {
            withTimeout(10_000) {
                app.themes.themes.first { all -> all.single { it.id == "minimal" }.source == ThemeInfo.Source.BUNDLED }
            }
        }
    }

    @Test
    fun homeIsDrawnFromAnImportedTheme() {
        app.filesDir.resolve("themes").apply { mkdirs() }.resolve("minimal.json").writeText(
            """
            {
              "id": "minimal", "name": "Light",
              "colors": {"background": "#FAFAF5", "text": "#112233"},
              "font": {"clockSp": 40}
            }
            """,
        )
        runBlocking {
            app.prefs.setBackground(Background.THEME)
            app.themes.reload()
            withTimeout(10_000) { app.themes.active.first { it.name == "Light" } }
        }

        val activity = home.setup().get()
        val root = activity.window.decorView
        waitFor("the theme's color") { centerOf(root) == Color.parseColor("#FAFAF5") }
        val clock = root.descendants().filterIsInstance<TextClock>().single { it.tag == CLOCK_TAG }

        assertEquals(Color.parseColor("#112233"), clock.currentTextColor)
        assertEquals(40f * activity.resources.displayMetrics.density, clock.textSize)
        assertTrue(WindowCompat.getInsetsController(activity.window, root).isAppearanceLightStatusBars)
    }

    /** What the screen paints over the wallpaper, in the middle. */
    private fun centerOf(root: View): Int {
        val screen = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(screen))
        return screen.getPixel(root.width / 2, root.height / 2)
    }

    private fun waitFor(what: String, isTrue: () -> Boolean) = compose.waitUntil("no $what", 10_000, isTrue)

    @Test
    fun homeShowsTheWallpaperOrTheThemesColor() {
        FakeWallpaper.change(Color.WHITE)
        home.setup()
        val root = home.get().window.decorView
        waitFor("theme color by default") { centerOf(root) == Color.BLACK }

        runBlocking { app.prefs.setBackground(Background.WALLPAPER) }
        FakeWallpaper.change(Color.BLACK)
        waitFor("scrim as light as it gets") { Color.alpha(centerOf(root)) == 51 }

        FakeWallpaper.change(Color.WHITE)
        waitFor("darker scrim") { Color.alpha(centerOf(root)) in 100..179 }

        runBlocking { app.prefs.setBackground(Background.THEME) }
        waitFor("theme color") { centerOf(root) == Color.BLACK }

        runBlocking { app.prefs.setBackground(Background.WALLPAPER) }
        waitFor("wallpaper again") { Color.alpha(centerOf(root)) in 100..179 }

        home.pause().stop()
        waitFor("end of listening") { FakeWallpaper.listeners.isEmpty() }
    }

    private fun View.descendants(): Sequence<View> =
        sequenceOf(this) + (this as? ViewGroup)?.children.orEmpty().flatMap { it.descendants() }
}
