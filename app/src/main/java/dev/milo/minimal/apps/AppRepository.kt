package dev.milo.minimal.apps

import dev.milo.minimal.settings.UserPrefs
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The live app list of every profile. Hide and rename through [prefs]. */
class AppRepository(
    private val source: AppSource,
    val prefs: UserPrefs,
    scope: CoroutineScope,
    locale: () -> Locale,
    loadDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Every app sorted by display name, hidden ones included; see [visible]. Empty until the first load. */
    val apps: StateFlow<List<AppEntry>> = combine(
        source.changes.conflate().map { source.load() }.flowOn(loadDispatcher),
        prefs.apps,
    ) { installed, settings ->
        installed
            .map {
                val key = it.key.toString()
                AppEntry(it.key, it.label, settings.names[key], key in settings.hidden, it.isWorkProfile)
            }
            .sortedByName(locale())
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val swipeApps: Map<Swipe, StateFlow<SwipeApp>> = Swipe.entries.associateWith { swipe ->
        combine(apps.filter { it.isNotEmpty() }, prefs.swipeApp(swipe)) { apps, key ->
            if (key == null) SwipeApp.Default else apps.find { it.key == key }?.let(SwipeApp::Chosen) ?: SwipeApp.Missing
        }.stateIn(scope, SharingStarted.Eagerly, SwipeApp.Default)
    }

    fun launch(key: AppKey) = source.launch(key)

    fun launchCamera() = source.launchCamera()

    fun appInfo(key: AppKey) = source.appInfo(key)

    fun uninstall(key: AppKey) = source.uninstall(key)

    /** Reads from the phone: not for the main thread. */
    fun icon(key: AppKey) = source.icon(key)
}

/** The apps the drawer and home screen show. */
fun List<AppEntry>.visible() = filterNot { it.hidden }
