package dev.milo.minimal.drawer

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.groupByLetter
import dev.milo.minimal.apps.visible
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The rows that match [query], and the first row of each index letter in the order of the rows. */
data class DrawerList(val query: String, val apps: List<AppEntry>, val letterRows: Map<String, Int>)

class DrawerViewModel(
    private val repository: AppRepository,
    private val home: HomeActions,
    private val locale: () -> Locale,
) : ViewModel() {
    private val typed = MutableStateFlow("")
    val query: StateFlow<String> = typed.asStateFlow()

    val list: StateFlow<DrawerList> = combine(repository.apps, typed) { apps, query ->
        drawerListOf(apps, query, locale())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DrawerList("", emptyList(), emptyMap()))

    fun setQuery(query: String) {
        typed.value = query
    }

    /** False when the app is gone. */
    fun launch(key: AppKey) = repository.launch(key)

    /** Launches the app when exactly one matches the query as typed now, which [list] may not show yet. */
    fun submit(): Boolean {
        val match = repository.apps.value.matching(typed.value).singleOrNull() ?: return false
        return launch(match.key)
    }

    fun isFavorite(key: AppKey) = home.isFavorite(key)

    fun toggleFavorite(key: AppKey) {
        viewModelScope.launch { home.toggleFavorite(key) }
    }

    fun addToFolder(key: AppKey) {
        viewModelScope.launch { home.addToFolder(key) }
    }

    /** A blank [name] brings the app's own label back. */
    fun rename(key: AppKey, name: String) {
        viewModelScope.launch { repository.prefs.rename(key, name) }
    }

    fun hide(key: AppKey) {
        viewModelScope.launch { repository.prefs.setHidden(key, true) }
    }

    fun appInfo(key: AppKey) = repository.appInfo(key)

    fun uninstall(key: AppKey) = repository.uninstall(key)

    suspend fun icon(key: AppKey, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        repository.icon(key)?.toBitmap(sizePx, sizePx)?.asImageBitmap()
    }
}

private fun drawerListOf(apps: List<AppEntry>, query: String, locale: Locale): DrawerList {
    val groups = groupByLetter(apps.matching(query), locale)
    var row = 0
    val letterRows = groups.mapValues { (_, group) -> row.also { row += group.size } }
    return DrawerList(query, groups.values.flatten(), letterRows)
}

private fun List<AppEntry>.matching(query: String): List<AppEntry> {
    val wanted = searchForm(query.trim())
    return visible().filter { wanted in searchForm(it.displayName) }
}

private val ACCENTS = Regex("\\p{Mn}+")

private fun searchForm(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)
