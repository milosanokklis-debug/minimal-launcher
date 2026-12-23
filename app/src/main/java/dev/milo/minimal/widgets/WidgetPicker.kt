package dev.milo.minimal.widgets

import androidx.compose.runtime.Composable
import androidx.core.app.OnNewIntentProvider
import dev.milo.minimal.apps.AppKey

/** The full-screen list of the phone's widgets by app. Back and a new intent, as Home sends, ask to close it. */
@Composable
fun WidgetPicker(host: WidgetHost, newIntents: OnNewIntentProvider, onPick: (AppKey) -> Unit, onClose: () -> Unit) = Unit
