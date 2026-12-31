package dev.milo.minimal.apps

import android.graphics.drawable.Drawable
import kotlinx.coroutines.flow.Flow

/** An installed launchable activity, before the user's settings are applied. */
data class SourceApp(val key: AppKey, val label: String, val isWorkProfile: Boolean)

/** Where apps come from and go to: the phone, or a fake in tests. */
interface AppSource {
    /** Emits once as soon as it is listening, then after every change that can alter [load]. */
    val changes: Flow<Unit>

    fun load(): List<SourceApp>

    /** The actions return false when the app or its profile is gone. */
    fun launch(key: AppKey): Boolean

    /** Opens the phone's camera app. False when there is none. */
    fun launchCamera(): Boolean

    fun appInfo(key: AppKey): Boolean

    fun uninstall(key: AppKey): Boolean

    /** The app's icon with its profile's badge, or null when there is none. */
    fun icon(key: AppKey): Drawable? = null
}
