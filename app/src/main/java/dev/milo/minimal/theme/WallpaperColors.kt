package dev.milo.minimal.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The least contrast of text that is easy to read: https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum */
internal const val READABLE = 4.5f

private val SCRIM_PERCENTS = 20..70

/** The main color of the phone's wallpaper, again after each change; null while Android does not tell it. */
fun wallpaperColors(context: Context): Flow<Color?> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return flowOf(null)
    val manager = WallpaperManager.getInstance(context)
    return callbackFlow {
        val listener = WallpaperManager.OnColorsChangedListener { _, _ -> trySend(Unit) }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        send(Unit)
        awaitClose { manager.removeOnColorsChangedListener(listener) }
    }
        .conflate()
        .map {
            val colors = withContext(Dispatchers.IO) { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }
            colors?.let { Color(it.primaryColor.toArgb()) }
        }
}

/** The least opaque [background] over [wallpaper] that makes [text] readable, or the most readable one if none does. */
internal fun scrimAlpha(background: Color, text: Color, wallpaper: Color): Float {
    fun contrastAt(percent: Int) = contrast(text, background.copy(alpha = percent / 100f).compositeOver(wallpaper))
    val percent = SCRIM_PERCENTS.firstOrNull { contrastAt(it) >= READABLE } ?: SCRIM_PERCENTS.maxBy(::contrastAt)
    return percent / 100f
}

/** From 1, the same, to 21, black and white; [back] is opaque. */
internal fun contrast(text: Color, back: Color): Float {
    val one = text.compositeOver(back).luminance() + 0.05f
    val other = back.luminance() + 0.05f
    return maxOf(one, other) / minOf(one, other)
}

/** Black or white, whichever [text] is easier to read on. */
internal fun oppositeOf(text: Color) = if (contrast(text, Color.Black) >= contrast(text, Color.White)) Color.Black else Color.White

/** Black or white, whichever [text] is harder to read on. */
internal fun worstBehind(text: Color) = if (oppositeOf(text) == Color.Black) Color.White else Color.Black
