package dev.milo.minimal.home

import android.content.Context
import android.util.Log

/** Opens the phone's notification shade. */
fun interface NotificationShade {
    fun open()
}

/** Android has no public call for this; a phone that blocks it only gets a log line. */
class SystemNotificationShade(private val context: Context) : NotificationShade {
    override fun open() {
        try {
            val manager = Class.forName("android.app.StatusBarManager")
            manager.getMethod("expandNotificationsPanel").invoke(context.getSystemService(manager))
        } catch (error: Exception) {
            Log.w("NotificationShade", "cannot open the notification shade", error)
        }
    }
}
