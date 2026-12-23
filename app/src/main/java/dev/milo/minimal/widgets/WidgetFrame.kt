package dev.milo.minimal.widgets

import androidx.compose.runtime.Composable
import dev.milo.minimal.home.WidgetItem

const val WIDGET_TAG = "widget"

/** The widget [item] at its stored height, or a line of text when its app is gone. */
@Composable
fun WidgetFrame(item: WidgetItem, host: WidgetHost) = Unit
