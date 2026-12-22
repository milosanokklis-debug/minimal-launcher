package dev.milo.minimal.apps

import android.content.Context
import dev.milo.minimal.settings.UserPrefs
import dev.milo.minimal.settings.settingsStore
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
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
        // Changes that arrive during a load collapse into one more load.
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

    fun launch(key: AppKey) = source.launch(key)

    fun appInfo(key: AppKey) = source.appInfo(key)

    fun uninstall(key: AppKey) = source.uninstall(key)

    companion object {
        /** The repository over this phone's apps and settings, live as long as [scope]. */
        fun create(context: Context, scope: CoroutineScope) = AppRepository(
            LauncherAppSource(context),
            UserPrefs(context.applicationContext.settingsStore),
            scope,
            Locale::getDefault,
        )
    }
}

/** The apps the drawer and home screen show. */
fun List<AppEntry>.visible() = filterNot { it.hidden }
