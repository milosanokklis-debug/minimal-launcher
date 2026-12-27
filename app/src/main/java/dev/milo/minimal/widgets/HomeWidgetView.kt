package dev.milo.minimal.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.isVisible

/** Tells the widget how large it is drawn, and keeps a drag on a list in it from moving the home column. */
internal class HomeWidgetView(context: Context) : AppWidgetHostView(context) {
    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        val density = resources.displayMetrics.density
        val widthDp = width / density
        val heightDp = height / density
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
        } else {
            updateAppWidgetSize(Bundle(), widthDp.toInt(), heightDp.toInt(), widthDp.toInt(), heightDp.toInt())
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && scrollsAt(event.x, event.y)) {
            parent.requestDisallowInterceptTouchEvent(true)
        }
        return super.onInterceptTouchEvent(event)
    }
}

/** Whether this view is or holds a list that can scroll up or down where it is touched. */
internal fun View.scrollsAt(x: Float, y: Float) =
    isAnyAt(x, y) { it.canScrollVertically(1) || it.canScrollVertically(-1) }

/** Whether this view is or holds something that can scroll left or right where it is touched. */
internal fun View.scrollsSidewaysAt(x: Float, y: Float) =
    isAnyAt(x, y) { it.canScrollHorizontally(1) || it.canScrollHorizontally(-1) }

/** Whether [matches] a visible view group under [x], [y], this one or one in it. */
private fun View.isAnyAt(x: Float, y: Float, matches: (ViewGroup) -> Boolean): Boolean {
    if (this !is ViewGroup) return false
    if (matches(this)) return true
    return children.any {
        val childX = x + scrollX - it.left
        val childY = y + scrollY - it.top
        it.isVisible && childX in 0f..it.width.toFloat() && childY in 0f..it.height.toFloat() &&
            it.isAnyAt(childX, childY, matches)
    }
}
