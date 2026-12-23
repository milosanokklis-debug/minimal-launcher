package dev.milo.minimal.widgets

import androidx.lifecycle.SavedStateHandle
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.home.HomeStore
import kotlinx.coroutines.CoroutineScope

/** What has to be shown to the user before an add can go on. */
sealed interface WidgetPrompt {
    /** Android's own question; its answer goes to [WidgetController.onBindResult]. */
    data class AskBind(val id: Int, val provider: AppKey) : WidgetPrompt

    /** The widget's own setup screen; its answer goes to [WidgetController.onConfigureResult]. */
    data class Configure(val id: Int) : WidgetPrompt
}

/** Adds, removes and resizes the widgets of [home]. An unfinished add lives in [saved], so a new controller goes on with it. */
class WidgetController(
    private val host: WidgetHost,
    private val home: HomeStore,
    private val saved: SavedStateHandle,
    private val scope: CoroutineScope,
) {
    /** Starts adding [provider], unless another add is unfinished. */
    fun pick(provider: AppKey): WidgetPrompt? = null

    fun onBindResult(granted: Boolean): WidgetPrompt? = null

    fun onConfigureResult(done: Boolean) = Unit

    fun remove(id: Int) = Unit

    /** Makes the widget [steps] steps taller, or shorter when negative. */
    fun resize(id: Int, steps: Int) = Unit
}
