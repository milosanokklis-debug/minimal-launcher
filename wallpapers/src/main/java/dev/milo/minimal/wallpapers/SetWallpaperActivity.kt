package dev.milo.minimal.wallpapers

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.util.Log
import kotlin.random.Random

/** Sets the wallpaper that the text extra `name` asks for, `dark`, `light` or `busy`, logs that and closes. */
class SetWallpaperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = resources.displayMetrics
        val bitmap = Bitmap.createBitmap(screen.widthPixels, screen.heightPixels, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val name = intent.getStringExtra("name")
        when (name) {
            "dark" -> canvas.drawGradient("#0A1030", "#401030")
            "light" -> canvas.drawGradient("#FFF6D8", "#BFE0F0")
            "busy" -> canvas.drawConfetti()
            else -> error("no wallpaper $name")
        }
        WallpaperManager.getInstance(this).setBitmap(bitmap)
        Log.i("TestWallpapers", "$name is set")
        finish()
    }
}

private fun Canvas.drawGradient(top: String, bottom: String) = drawPaint(
    Paint().apply {
        shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(), Color.parseColor(top), Color.parseColor(bottom), Shader.TileMode.CLAMP,
        )
    },
)

/** Black, white and saturated discs side by side, the hardest background for text. */
private fun Canvas.drawConfetti() {
    val random = Random(4)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    repeat(600) {
        paint.color = when (it % 4) {
            0 -> Color.WHITE
            1 -> Color.BLACK
            else -> Color.HSVToColor(floatArrayOf(random.nextFloat() * 360, 0.8f, random.nextFloat()))
        }
        val radius = width * (0.03f + 0.1f * random.nextFloat())
        drawCircle(random.nextFloat() * width, random.nextFloat() * height, radius, paint)
    }
}
