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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color as PageColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.milo.minimal.drawer.DrawerHost
import dev.milo.minimal.drawer.DrawerViewModel
import dev.milo.minimal.home.HomeMenuHooks
import dev.milo.minimal.home.HomeScreen
import dev.milo.minimal.home.HomeViewModel
import dev.milo.minimal.home.homeIntent
import dev.milo.minimal.home.isHomeApp
import dev.milo.minimal.home.openHomeAppChoice
import dev.milo.minimal.settings.SettingsScreen
import dev.milo.minimal.settings.SettingsViewModel
import dev.milo.minimal.theme.BackdropProvider
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.HomeThemeProvider
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.hasLightPage
import dev.milo.minimal.theme.themeColor
import dev.milo.minimal.theme.wallpaperColors
import dev.milo.minimal.update.Installer
import dev.milo.minimal.update.UpdateViewModel
import dev.milo.minimal.widgets.WidgetFrame
import dev.milo.minimal.widgets.WidgetPicker
import dev.milo.minimal.widgets.WidgetPrompt
import java.util.Locale

private const val TAG = "MainActivity"
private const val CONFIGURE_WIDGET = 1

private enum class Screen { HOME, WIDGETS, THEMES, SETTINGS }

class MainActivity : ComponentActivity() {
    private val app get() = application as MinimalApp
    private val drawer: DrawerViewModel by viewModels {
        viewModelFactory { initializer { DrawerViewModel(app.apps, app.home, Locale::getDefault) } }
    }
    private val home: HomeViewModel by viewModels {
        viewModelFactory { initializer { HomeViewModel(app.apps, app.home, app.widgets, createSavedStateHandle()) } }
    }

    private val settings: SettingsViewModel by viewModels {
        viewModelFactory { initializer { SettingsViewModel(app.apps, app.themes, app.themeLibrary, app.backup) } }
    }

    private val updates: UpdateViewModel by viewModels {
        viewModelFactory {
            initializer {
                UpdateViewModel(app.updater, app.prefs, Installer(app), createSavedStateHandle(), System::currentTimeMillis)
            }
        }
    }

    private val bindWidget = registerForActivityResult(StartActivityForResult()) {
        show(home.widgets.onBindResult(it.resultCode == RESULT_OK))
    }

    private var isHome by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isHome = isHomeApp()
        if (isHome && savedInstanceState == null && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            startActivity(homeIntent())
            finishAndRemoveTask()
            return
        }
        replaceOpenHome()
        setContent {
            PageTheme { background, wallpaper ->
                var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
                val goHome = { screen = Screen.HOME }
                when (screen) {
                    Screen.WIDGETS -> WidgetPicker(
                        app.widgets,
                        newIntents = this,
                        onPick = {
                            goHome()
                            show(home.widgets.pick(it))
                        },
                        onClose = goHome,
                    )
                    Screen.THEMES, Screen.SETTINGS ->
                        SettingsScreen(
                            settings,
                            updates,
                            newIntents = this,
                            startAtThemes = screen == Screen.THEMES,
                            onClose = goHome,
                        )
                    Screen.HOME -> HomeThemeProvider(background, wallpaper) {
                        DrawerHost(drawer, newIntents = this) {
                            val hooks = HomeMenuHooks(
                                addWidget = { screen = Screen.WIDGETS },
                                themes = { screen = Screen.THEMES },
                                settings = { screen = Screen.SETTINGS },
                            )
                            HomeScreen(
                                home,
                                newIntents = this,
                                hooks,
                                chooseHomeApp = if (isHome) null else ::openHomeAppChoice,
                            ) { WidgetFrame(it, app.widgets) }
                        }
                    }
                }
            }
        }
    }

    /**
     * Android keeps the home screen opened by the Home button apart from the one opened by the icon. Both would draw the
     * same widgets, and a widget only updates in one place, so the newest one stays.
     */
    private fun replaceOpenHome() {
        app.openHome?.finishAndRemoveTask()
        app.openHome = this
    }

    /** Draws [content], any page, in the active theme. It gets the user's background and the wallpaper's main color. */
    @Composable
    private fun PageTheme(content: @Composable (Background, PageColor?) -> Unit) = MinimalThemeProvider(app.themes) {
        val look by app.look.collectAsState()
        val wallpaper by remember { wallpaperColors(app) }.collectAsStateWithLifecycle(null)
        BackdropProvider(look.textColorOn(LocalMinimalTheme.current)?.let(::themeColor), wallpaper) {
            val lightPage = hasLightPage()
            SideEffect { drawBehindBars(lightPage) }
            content(look.background, wallpaper)
        }
    }

    override fun onStart() {
        super.onStart()
        app.widgets.startListening()
    }

    override fun onResume() {
        super.onResume()
        isHome = isHomeApp()
        updates.onResume()
    }

    override fun onStop() {
        app.widgets.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        if (app.openHome === this) app.openHome = null
        super.onDestroy()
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

    private fun drawBehindBars(lightPage: Boolean) {
        val style = if (lightPage) {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
