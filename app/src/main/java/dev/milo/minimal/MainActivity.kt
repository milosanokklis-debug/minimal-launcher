package dev.milo.minimal

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.milo.minimal.drawer.DrawerHost
import dev.milo.minimal.drawer.DrawerViewModel
import dev.milo.minimal.home.HomeMenuHooks
import dev.milo.minimal.home.HomeScreen
import dev.milo.minimal.home.HomeViewModel
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.hasLightBackground
import dev.milo.minimal.widgets.WidgetFrame
import dev.milo.minimal.widgets.WidgetPicker
import dev.milo.minimal.widgets.WidgetPrompt
import java.util.Locale

private const val TAG = "MainActivity"
private const val CONFIGURE_WIDGET = 1

class MainActivity : ComponentActivity() {
    private val app get() = application as MinimalApp
    private val drawer: DrawerViewModel by viewModels {
        viewModelFactory { initializer { DrawerViewModel(app.apps, app.home, Locale::getDefault) } }
    }
    private val home: HomeViewModel by viewModels {
        viewModelFactory { initializer { HomeViewModel(app.apps, app.home, app.widgets, createSavedStateHandle()) } }
    }

    private val bindWidget = registerForActivityResult(StartActivityForResult()) {
        show(home.widgets.onBindResult(it.resultCode == RESULT_OK))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MinimalThemeProvider(app.themes) {
                val lightBackground = hasLightBackground(LocalMinimalTheme.current)
                SideEffect { drawBehindBars(lightBackground) }
                var isPicking by rememberSaveable { mutableStateOf(false) }
                if (isPicking) {
                    WidgetPicker(
                        app.widgets,
                        newIntents = this,
                        onPick = {
                            isPicking = false
                            show(home.widgets.pick(it))
                        },
                        onClose = { isPicking = false },
                    )
                } else {
                    DrawerHost(drawer, newIntents = this) {
                        HomeScreen(home, newIntents = this, HomeMenuHooks(addWidget = { isPicking = true })) {
                            WidgetFrame(it, app.widgets)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.widgets.startListening()
    }

    override fun onStop() {
        app.widgets.stopListening()
        super.onStop()
    }

    @Deprecated("The widget service sends the result of a setup screen only here.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CONFIGURE_WIDGET) home.widgets.onConfigureResult(resultCode == RESULT_OK)
    }

    /** Opens the screen that [prompt] asks for; one that does not open counts as cancelled. */
    private fun show(prompt: WidgetPrompt?) {
        when (prompt) {
            is WidgetPrompt.AskBind -> try {
                bindWidget.launch(app.widgets.bindIntent(prompt))
            } catch (error: ActivityNotFoundException) {
                Log.w(TAG, "cannot ask to allow $prompt", error)
                home.widgets.onBindResult(granted = false)
            }
            is WidgetPrompt.Configure -> try {
                app.widgets.startConfigure(this, prompt.id, CONFIGURE_WIDGET)
            } catch (error: RuntimeException) {
                Log.w(TAG, "cannot open the setup screen of $prompt", error)
                home.widgets.onConfigureResult(done = false)
            }
            null -> {}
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
