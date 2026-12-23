package dev.milo.minimal.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.visible
import dev.milo.minimal.drawer.AppActionsViewModel
import dev.milo.minimal.widgets.WidgetController
import dev.milo.minimal.widgets.WidgetHost
import java.util.UUID
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** An [item] of the layout that can be shown, with the apps it names. */
sealed interface HomeRow {
    val item: KnownItem

    /** Tells rows apart while their contents change. */
    val id: Any

    data class App(override val item: AppItem, val app: AppEntry) : HomeRow {
        override val id get() = item.app
    }

    data class Folder(override val item: FolderItem, val apps: List<AppEntry>) : HomeRow {
        override val id get() = item.id
    }

    data class Widget(override val item: WidgetItem) : HomeRow {
        override val id get() = item.id
    }
}

class HomeViewModel(
    repository: AppRepository,
    private val home: HomeStore,
    widgetHost: WidgetHost,
    saved: SavedStateHandle,
) : AppActionsViewModel(repository, home) {
    val widgets = WidgetController(widgetHost, home, saved, viewModelScope)

    /** The home column; apps that are hidden or not installed are left out. */
    val rows: StateFlow<List<HomeRow>> = combine(home.layout, repository.apps) { layout, apps ->
        rowsOf(layout, apps.visible())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val visibleApps: StateFlow<List<AppEntry>> = repository.apps
        .map { it.visible() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The app the user is choosing a folder for. */
    val pendingFolderPick get() = home.pendingFolderPick

    init {
        viewModelScope.launch { home.pruneUninstalled(repository.apps) }
    }

    fun clearFolderPick() = home.clearFolderPick()

    fun createFolder(name: String, apps: List<AppKey> = emptyList()) =
        edit { it.createFolder(UUID.randomUUID().toString(), name, apps) }

    fun renameFolder(id: String, name: String) = edit { it.renameFolder(id, name) }

    fun putInFolder(id: String, key: AppKey) = edit { it.addToFolder(id, key) }

    fun takeFromFolder(id: String, key: AppKey) = edit { it.removeFromFolder(id, key) }

    /** Puts [key] in the place of [target]. */
    fun moveInFolder(id: String, key: AppKey, target: AppKey) = edit { it.moveInFolder(id, key, target) }

    /** Puts [item] in the place of [target]. */
    fun move(item: KnownItem, target: KnownItem) = edit { it.move(item, target) }

    fun remove(item: KnownItem) = if (item is WidgetItem) widgets.remove(item.id) else edit { it.remove(item) }

    private fun edit(change: (HomeLayout) -> HomeLayout) {
        viewModelScope.launch { home.edit(change) }
    }
}

private fun rowsOf(layout: HomeLayout, visible: List<AppEntry>): List<HomeRow> {
    val byKey = visible.associateBy { it.key }
    return layout.items.mapNotNull { item ->
        when (item) {
            is AppItem -> byKey[item.app]?.let { HomeRow.App(item, it) }
            is FolderItem -> HomeRow.Folder(item, item.apps.mapNotNull(byKey::get))
            is WidgetItem -> HomeRow.Widget(item)
            is UnknownItem -> null
        }
    }
}
