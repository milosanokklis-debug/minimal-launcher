package dev.milo.minimal.home

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.drawer.HomeActions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val HOME_LAYOUT = stringPreferencesKey("home_layout")
private val HOME_LAYOUT_BROKEN = stringPreferencesKey("home_layout_broken")

/** The stored home layout and its edits. */
class HomeStore(private val store: DataStore<Preferences>) : HomeActions {
    val layout: Flow<HomeLayout> = store.data
        .map { it[HOME_LAYOUT] }
        .distinctUntilChanged()
        .map { parseHomeLayout(it).layout }

    private val folderPick = MutableStateFlow<AppKey?>(null)

    /** The app the user is choosing a folder for. */
    val pendingFolderPick: StateFlow<AppKey?> = folderPick.asStateFlow()

    override fun isFavorite(key: AppKey) = layout.map { it.isFavorite(key) }.distinctUntilChanged()

    override suspend fun toggleFavorite(key: AppKey) = edit { it.toggleFavorite(key) }

    override suspend fun addToFolder(key: AppKey) {
        folderPick.value = key
    }

    fun clearFolderPick() {
        folderPick.value = null
    }

    /** Stores what [change] makes of the layout; see [editHomeLayout]. */
    suspend fun edit(change: (HomeLayout) -> HomeLayout) {
        store.edit { it.editHomeLayout(change) }
    }

    /** Drops uninstalled apps from the layout whenever [apps] changes, for as long as it is collected. */
    suspend fun pruneUninstalled(apps: StateFlow<List<AppEntry>>) {
        apps.collect { edit { it.prune(apps.value) } }
    }
}

/**
 * Stores what [change] makes of the layout. A document of a newer version is left alone, a broken one is backed up.
 * Returns what the document was.
 */
internal fun MutablePreferences.editHomeLayout(change: (HomeLayout) -> HomeLayout): StoredLayout.State {
    val text = this[HOME_LAYOUT]
    val stored = parseHomeLayout(text)
    val changed = change(stored.layout)
    when {
        changed == stored.layout -> return stored.state
        stored.state == StoredLayout.State.NEWER -> {
            Log.w("HomeStore", "the home layout is from a newer version of the app, not changing it")
            return stored.state
        }
        stored.state == StoredLayout.State.BROKEN -> this[HOME_LAYOUT_BROKEN] = checkNotNull(text)
    }
    this[HOME_LAYOUT] = changed.encode()
    return stored.state
}
