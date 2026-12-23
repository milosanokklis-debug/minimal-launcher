package dev.milo.minimal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.milo.minimal.drawer.DrawerHost
import dev.milo.minimal.drawer.DrawerViewModel
import dev.milo.minimal.home.HomeScreen
import dev.milo.minimal.home.HomeViewModel
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.hasLightBackground
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val app get() = application as MinimalApp
    private val drawer: DrawerViewModel by viewModels {
        viewModelFactory { initializer { DrawerViewModel(app.apps, app.home, Locale::getDefault) } }
    }
    private val home: HomeViewModel by viewModels {
        viewModelFactory { initializer { HomeViewModel(app.apps, app.home, app.widgets, createSavedStateHandle()) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MinimalThemeProvider(app.themes) {
                val lightBackground = hasLightBackground(LocalMinimalTheme.current)
                SideEffect { drawBehindBars(lightBackground) }
                DrawerHost(drawer, newIntents = this) { HomeScreen(home, newIntents = this) }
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
