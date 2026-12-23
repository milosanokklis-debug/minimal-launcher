package dev.milo.minimal.home

import android.content.Context
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/** Opens the phone's notification shade. */
fun interface NotificationShade {
    fun open()
}

/** Android has no public call for this; a phone that blocks it only gets a log line. */
class SystemNotificationShade(private val context: Context) : NotificationShade {
    override fun open() {
        try {
            val statusBar = checkNotNull(context.getSystemService(Context.STATUS_BAR_SERVICE)) { "no status bar service" }
            statusBar.javaClass.getMethod("expandNotificationsPanel").invoke(statusBar)
        } catch (error: Exception) {
            Log.w("NotificationShade", "cannot open the notification shade", error)
        }
    }
}

/** Calls [open] once for each drag that goes [distance] pixels down past the top without scrolling the list. */
internal class ShadeSwipe(private val distance: Float, private val open: () -> Unit) : NestedScrollConnection {
    private var pulled = 0f
    private var isSpent = false

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f) isSpent = true
        pulled += available.y
        if (!isSpent && pulled >= distance) {
            isSpent = true
            open()
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        pulled = 0f
        isSpent = false
        return Velocity.Zero
    }
}
