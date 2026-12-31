package dev.milo.minimal.drawer

import androidx.lifecycle.viewModelScope
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.fullIndex
import dev.milo.minimal.apps.groupByLetter
import dev.milo.minimal.apps.visible
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The rows that match [query], and the first row of each index letter in the order of the rows. [letters] are those to
 * draw: all of them, or only the ones with a match during a search.
 */
data class DrawerList(
    val query: String,
    val apps: List<AppEntry>,
    val letterRows: Map<String, Int>,
    val letters: List<String>,
)

class DrawerViewModel(
    repository: AppRepository,
    home: HomeActions,
    private val locale: () -> Locale,
) : AppActionsViewModel(repository, home) {
    private val typed = MutableStateFlow("")
    val query: StateFlow<String> = typed.asStateFlow()

    val list: StateFlow<DrawerList> = combine(repository.apps, typed) { apps, query ->
        drawerListOf(apps, query, locale())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DrawerList("", emptyList(), emptyMap(), emptyList()))

    fun setQuery(query: String) {
        typed.value = query
    }

    val swipeApp get() = repository.swipeApp

    /** Opens the app for a swipe to the right. When it does not open, [tell] gets the text that says why. */
    fun openSwipeApp(tell: (Int) -> Unit) {
        viewModelScope.launch {
            // Read here, because [swipeApp] may not have the stored choice yet right after a start.
            val key = repository.prefs.swipeApp.first()
            if (key == null) {
                if (!repository.launchCamera()) tell(R.string.swipe_no_camera)
            } else {
                if (!launch(key)) tell(R.string.swipe_app_gone)
            }
        }
    }

    /** Launches the app when exactly one matches the query as typed now, which [list] may not show yet. */
    fun submit(): Boolean {
        val match = repository.apps.value.matching(typed.value).singleOrNull() ?: return false
        return launch(match.key)
    }
}

private fun drawerListOf(apps: List<AppEntry>, query: String, locale: Locale): DrawerList {
    val groups = groupByLetter(apps.matching(query), locale)
    var row = 0
    val letterRows = groups.mapValues { (_, group) -> row.also { row += group.size } }
    val letters = if (query.isBlank()) fullIndex(groups.keys, locale) else groups.keys.toList()
    return DrawerList(query, groups.values.flatten(), letterRows, letters)
}

private fun List<AppEntry>.matching(query: String): List<AppEntry> {
    val wanted = searchForm(query.trim())
    return visible().filter { wanted in searchForm(it.displayName) }
}

private val ACCENTS = Regex("\\p{Mn}+")

private fun searchForm(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)
