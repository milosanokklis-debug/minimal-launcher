package dev.milo.minimal.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
private const val RENAME_PREFIX = "rename:"

/** The one settings store of the app; every section's settings go here. */
val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    // An unreadable file would otherwise crash the home screen on every start.
    corruptionHandler = ReplaceFileCorruptionHandler { error ->
        Log.e("UserPrefs", "settings file is corrupt, starting empty", error)
        emptyPreferences()
    },
)

/** What the user changed about apps: hidden ones and new names, both by [AppKey] string. */
data class AppPrefs(val hidden: Set<String>, val names: Map<String, String>)

class UserPrefs(private val store: DataStore<Preferences>) {
    val apps: Flow<AppPrefs> = store.data
        .map { prefs ->
            val names = prefs.asMap().entries
                .filter { it.key.name.startsWith(RENAME_PREFIX) }
                .associate { it.key.name.removePrefix(RENAME_PREFIX) to it.value as String }
            AppPrefs(prefs[HIDDEN_APPS].orEmpty(), names)
        }
        .distinctUntilChanged()

    suspend fun setHidden(key: AppKey, hidden: Boolean) {
        store.edit {
            val current = it[HIDDEN_APPS].orEmpty()
            it[HIDDEN_APPS] = if (hidden) current + key.toString() else current - key.toString()
        }
    }

    /** Shows [key] as [name]; a blank name brings the app's own label back. */
    suspend fun rename(key: AppKey, name: String) {
        val preference = stringPreferencesKey(RENAME_PREFIX + key)
        store.edit { if (name.isBlank()) it.remove(preference) else it[preference] = name.trim() }
    }
}
