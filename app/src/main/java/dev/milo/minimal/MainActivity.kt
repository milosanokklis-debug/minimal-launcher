package dev.milo.minimal

import android.graphics.Color
import android.os.Bundle
import android.widget.TextClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** Colors and sizes of the placeholder home, until the theme engine replaces them. */
private object HomeStyle {
    const val CLOCK_COLOR = Color.WHITE
    const val CLOCK_SIZE_SP = 64f
    const val CLOCK_SHADOW_COLOR = Color.BLACK
    const val CLOCK_SHADOW_RADIUS = 8f
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light system bar icons, to match the light clock over the wallpaper.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent { MaterialTheme { Home() } }
    }
}

@Composable
private fun Home() {
    // A home screen has nowhere to go back to.
    BackHandler {}
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        AndroidView(factory = { context ->
            TextClock(context).apply {
                setTextColor(HomeStyle.CLOCK_COLOR)
                textSize = HomeStyle.CLOCK_SIZE_SP
                setShadowLayer(HomeStyle.CLOCK_SHADOW_RADIUS, 0f, 0f, HomeStyle.CLOCK_SHADOW_COLOR)
            }
        })
    }
}
