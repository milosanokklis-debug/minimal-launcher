package dev.milo.minimal.widgets

import dev.milo.minimal.apps.AppKey

/** A widget the user can add; [key] names its receiver and profile. */
data class WidgetProvider(val key: AppKey, val label: String, val appName: String)

/** The phone's widget service. An id is ours from [allocate] until [delete], also over a reboot. */
interface WidgetHost {
    fun providers(): List<WidgetProvider>

    fun allocate(): Int

    fun delete(id: Int)

    /** False when the user has to allow it first. */
    fun bindIfAllowed(id: Int, provider: AppKey): Boolean

    fun needsConfigure(id: Int): Boolean

    fun defaultHeightDp(id: Int): Int
}
