package dev.milo.minimal.widgets

import android.content.Context
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.makeMeasureSpec
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeWidgetViewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** A list over the lower half of a 100 x 200 widget, with rows of [contentHeight] together. */
    private fun widgetWithList(contentHeight: Int, visibility: Int = View.VISIBLE): View {
        val list = ScrollView(context).apply {
            addView(View(context).apply { minimumHeight = contentHeight })
            this.visibility = visibility
        }
        return FrameLayout(context).apply {
            addView(list, FrameLayout.LayoutParams(100, 100).apply { topMargin = 100 })
            measure(makeMeasureSpec(100, EXACTLY), makeMeasureSpec(200, EXACTLY))
            layout(0, 0, 100, 200)
        }
    }

    @Test
    fun aTouchOnAListScrollsIt() {
        val widget = widgetWithList(contentHeight = 500)

        assertTrue(widget.scrollsAt(50f, 150f))
        assertFalse("beside the list", widget.scrollsAt(50f, 50f))
    }

    @Test
    fun aListThatFitsOrIsHiddenDoesNotScroll() {
        assertFalse(widgetWithList(contentHeight = 50).scrollsAt(50f, 150f))
        assertFalse(widgetWithList(contentHeight = 500, View.INVISIBLE).scrollsAt(50f, 150f))
    }

    @Test
    fun onlyWhatScrollsLeftOrRightScrollsSideways() {
        val row = HorizontalScrollView(context).apply { addView(View(context).apply { minimumWidth = 500 }) }
        val widget = FrameLayout(context).apply {
            addView(row, FrameLayout.LayoutParams(100, 100).apply { topMargin = 100 })
            measure(makeMeasureSpec(100, EXACTLY), makeMeasureSpec(200, EXACTLY))
            layout(0, 0, 100, 200)
        }

        assertTrue(widget.scrollsSidewaysAt(50f, 150f))
        assertFalse("beside the row", widget.scrollsSidewaysAt(50f, 50f))
        assertFalse("a vertical list", widgetWithList(contentHeight = 500).scrollsSidewaysAt(50f, 150f))
    }
}
