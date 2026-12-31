package dev.milo.minimal.apps

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeSource(vararg initial: SourceApp) : AppSource {
    var installed = initial.toList()
        set(value) {
            field = value
            version.value++
        }
    private val version = MutableStateFlow(0)
    val actions = mutableListOf<String>()

    // A StateFlow emits once on collection, as AppSource.changes must.
    override val changes = version.map {}
    override fun load() = installed
    override fun launch(key: AppKey) = installed.any { it.key == key } && actions.add("launch $key")
    var hasCamera = true
    override fun launchCamera() = hasCamera.also { actions += "camera" }
    override fun appInfo(key: AppKey) = actions.add("info $key")
    override fun uninstall(key: AppKey) = actions.add("uninstall $key")
    override fun icon(key: AppKey) = ColorDrawable(Color.RED)
}

fun sourceApp(label: String) = SourceApp(AppKey(label.lowercase(), "Main", 0), label, isWorkProfile = false)
