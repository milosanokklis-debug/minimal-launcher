package dev.milo.minimal

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.graphics.Color
import android.os.Handler
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWallpaperManager

/** A phone wallpaper of one [color]; null is one that Android knows no colors of. */
@Implements(WallpaperManager::class)
class FakeWallpaper : ShadowWallpaperManager() {
    @Implementation
    protected fun getWallpaperColors(which: Int): WallpaperColors? =
        color?.let { WallpaperColors(Color.valueOf(it), null, null) }

    @Implementation
    protected fun addOnColorsChangedListener(
        listener: WallpaperManager.OnColorsChangedListener,
        handler: Handler?,
    ) {
        listeners += listener
    }

    @Implementation
    protected fun removeOnColorsChangedListener(listener: WallpaperManager.OnColorsChangedListener) {
        listeners -= listener
    }

    companion object {
        private var color: Int? = null
        val listeners = mutableSetOf<WallpaperManager.OnColorsChangedListener>()

        fun change(to: Int?) {
            color = to
            listeners.toList().forEach { it.onColorsChanged(null, WallpaperManager.FLAG_SYSTEM) }
        }
    }
}
