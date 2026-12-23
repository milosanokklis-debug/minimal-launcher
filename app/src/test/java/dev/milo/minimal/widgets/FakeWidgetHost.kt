package dev.milo.minimal.widgets

import android.content.Context
import android.view.View
import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.flow.MutableStateFlow

/** Hands out ids from 1 and remembers which are [live]. */
class FakeWidgetHost(private val installed: List<WidgetProvider> = emptyList()) : WidgetHost {
    var allowsBind = true
    var isDown = false
    var hasConfigure = false
    var heightDp = 100
    val live = mutableSetOf<Int>()
    val deleted = mutableListOf<Int>()
    val bound = mutableMapOf<Int, AppKey>()
    val labels = mutableMapOf<Int, String>()
    private var lastId = 0

    override fun providers() = installed

    override fun allocate() = (++lastId).also { live += it }

    override fun delete(id: Int) {
        failWhenDown()
        live -= id
        bound -= id
        deleted += id
    }

    override fun bindIfAllowed(id: Int, provider: AppKey): Boolean {
        if (allowsBind) bound[id] = provider
        return allowsBind
    }

    override fun provider(id: Int): AppKey? {
        failWhenDown()
        return bound[id]
    }

    private fun failWhenDown() {
        if (isDown) throw RuntimeException("system server is down")
    }

    override fun needsConfigure(id: Int) = hasConfigure

    override fun defaultHeightDp(id: Int) = heightDp

    override val changes = MutableStateFlow(0)

    override fun countChange() {
        changes.value++
    }

    override fun label(id: Int) = labels[id]

    override fun createView(context: Context, id: Int) = View(context)
}
