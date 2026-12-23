package dev.milo.minimal

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.TextClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.milo.minimal.drawer.DrawerHost
import dev.milo.minimal.drawer.DrawerViewModel
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.hasLightBackground
import dev.milo.minimal.theme.homeBackgroundOf
import dev.milo.minimal.theme.themeColor
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val app get() = application as MinimalApp
    private val drawer: DrawerViewModel by viewModels {
        viewModelFactory { initializer { DrawerViewModel(app.apps, app.homeActions, Locale::getDefault) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MinimalThemeProvider(app.themes) {
                val lightBackground = hasLightBackground(LocalMinimalTheme.current)
                SideEffect { drawBehindBars(lightBackground) }
                DrawerHost(drawer, newIntents = this) { Home() }
            }
        }
    }

    private fun drawBehindBars(lightBackground: Boolean) {
        val style = if (lightBackground) {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

@Composable
private fun Home() {
    BackHandler {}
    val theme = LocalMinimalTheme.current
    val clockStyle = MaterialTheme.typography.displayLarge
    val clockTypeface by LocalFontFamilyResolver.current
        .resolve(clockStyle.fontFamily, clockStyle.fontWeight ?: FontWeight.Normal)
    Box(
        Modifier.fillMaxSize().background(homeBackgroundOf(theme)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        AndroidView(
            factory = { TextClock(it) },
            update = {
                it.setTextColor(themeColor(theme.colors.text).toArgb())
                it.textSize = theme.font.clockSp
                it.typeface = clockTypeface as Typeface
            },
        )
    }
}
