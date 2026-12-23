package dev.milo.minimal.widgets

import androidx.lifecycle.SavedStateHandle
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.home.HomeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
    private enum class Stage { BIND, CONFIGURE, STORE }

    private var stage: Stage?
        get() = saved.get<String>("widget_stage")?.let(Stage::valueOf)
        set(value) = saved.set("widget_stage", value?.name)
    private var pendingId: Int
        get() = checkNotNull(saved["widget_id"])
        set(value) = saved.set("widget_id", value)
    private var pendingProvider: String
        get() = checkNotNull(saved["widget_provider"])
        set(value) = saved.set("widget_provider", value)

    init {
        if (stage == Stage.STORE) store()
    }

    /** The widget's name, or null when its app is gone. */
    fun label(id: Int) = host.label(id)

    /** Starts adding [provider], unless another add is unfinished. */
    fun pick(provider: AppKey): WidgetPrompt? {
        if (stage != null) return null
        pendingId = host.allocate()
        pendingProvider = provider.toString()
        if (host.bindIfAllowed(pendingId, provider)) return configure()
        stage = Stage.BIND
        return WidgetPrompt.AskBind(pendingId, provider)
    }

    fun onBindResult(granted: Boolean): WidgetPrompt? {
        if (stage != Stage.BIND) return null
        if (granted) return configure()
        cancel()
        return null
    }

    fun onConfigureResult(done: Boolean) {
        if (stage != Stage.CONFIGURE) return
        if (done) store() else cancel()
    }

    fun remove(id: Int) {
        scope.launch {
            var removed = false
            home.edit { layout ->
                val widget = layout.widget(id)
                removed = widget != null
                if (widget == null) layout else layout.remove(widget)
            }
            if (removed) host.delete(id)
        }
    }

    /** Makes the widget [steps] steps taller, or shorter when negative. */
    fun resize(id: Int, steps: Int) {
        scope.launch { home.edit { it.resizeWidget(id, steps) } }
    }

    private fun configure(): WidgetPrompt? {
        if (host.needsConfigure(pendingId)) {
            stage = Stage.CONFIGURE
            return WidgetPrompt.Configure(pendingId)
        }
        store()
        return null
    }

    private fun store() {
        stage = Stage.STORE
        scope.launch {
            val id = pendingId
            val height = host.defaultHeightDp(id)
            home.edit { it.addWidget(id, pendingProvider, height) }
            if (home.layout.first().widget(id) == null) host.delete(id) else host.countChange()
            stage = null
        }
    }

    private fun cancel() {
        host.delete(pendingId)
        stage = null
    }
}
