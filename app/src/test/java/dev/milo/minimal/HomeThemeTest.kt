package dev.milo.minimal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextClock
import androidx.core.view.WindowCompat
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.home.CLOCK_TAG
import dev.milo.minimal.theme.ThemeInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeThemeTest {
    private val app = ApplicationProvider.getApplicationContext<MinimalApp>()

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
            app.themes.reload()
            withTimeout(10_000) { app.themes.active.first { it.name == "Light" } }
        }

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.window.decorView
        val clock = root.descendants().filterIsInstance<TextClock>().single { it.tag == CLOCK_TAG }
        val screen = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(screen))

        assertEquals(Color.parseColor("#112233"), clock.currentTextColor)
        assertEquals(40f * activity.resources.displayMetrics.density, clock.textSize)
        assertTrue(WindowCompat.getInsetsController(activity.window, root).isAppearanceLightStatusBars)
        assertEquals(Color.parseColor("#FAFAF5"), screen.getPixel(root.width / 2, root.height / 2))
    }

    private fun View.descendants(): Sequence<View> =
        sequenceOf(this) + (this as? ViewGroup)?.children.orEmpty().flatMap { it.descendants() }
}
