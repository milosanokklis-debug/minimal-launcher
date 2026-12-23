package dev.milo.minimal.widgets

import android.content.Context
import android.view.View
import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.flow.StateFlow

/** A widget the user can add; [key] names its receiver and profile. */
data class WidgetProvider(val key: AppKey, val label: String, val appName: String)

/** The phone's widget service. An id is ours from [allocate] until [delete], also over a reboot. */
interface WidgetHost {
    fun providers(): List<WidgetProvider>

    fun allocate(): Int

    fun delete(id: Int)

    /** False when the user has to allow it first. */
    fun bindIfAllowed(id: Int, provider: AppKey): Boolean

    /** What [id] shows, or null when this host does not hold it. */
    fun provider(id: Int): AppKey?

    fun needsConfigure(id: Int): Boolean

    fun defaultHeightDp(id: Int): Int

    /** Counts up when what [label] says may have changed. */
    val changes: StateFlow<Int>

    fun countChange()

    /** The widget's name, or null when its app is gone. */
    fun label(id: Int): String?

    fun createView(context: Context, id: Int): View
}
