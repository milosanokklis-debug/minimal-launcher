package dev.milo.minimal.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.isThemeColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
private const val RENAME_PREFIX = "rename:"
private val THEME_ID = stringPreferencesKey("theme_id")
private val THEME_FONT_SCALE = floatPreferencesKey("theme_font_scale")
private val THEME_TEXT_COLOR = stringPreferencesKey("theme_text_color")
private val THEME_ALIGNMENT = stringPreferencesKey("theme_alignment")
private val ThemeAlignment.stored get() = name.lowercase()

val FONT_SCALES = 0.5f..2f

/** The one settings store of the app; every section's settings go here. */
val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { error ->
        Log.e("UserPrefs", "settings file is corrupt, starting empty", error)
        emptyPreferences()
    },
)

/** What the user changed about apps: hidden ones and new names, both by [AppKey] string. */
data class AppPrefs(val hidden: Set<String>, val names: Map<String, String>)

/** The chosen theme's id, null until the user picks one, and what goes on top of any theme. */
data class ThemePrefs(val id: String?, val fontScale: Float, val textColor: String?, val alignment: ThemeAlignment? = null)

class UserPrefs(private val store: DataStore<Preferences>) {
    val apps: Flow<AppPrefs> = store.data
        .map { prefs ->
            val names = prefs.asMap().entries
                .filter { it.key.name.startsWith(RENAME_PREFIX) }
                .associate { it.key.name.removePrefix(RENAME_PREFIX) to it.value as String }
            AppPrefs(prefs[HIDDEN_APPS].orEmpty(), names)
        }
        .distinctUntilChanged()

    val theme: Flow<ThemePrefs> = store.data
        .map { prefs ->
            val alignment = ThemeAlignment.entries.find { it.stored == prefs[THEME_ALIGNMENT] }
            ThemePrefs(prefs[THEME_ID], prefs[THEME_FONT_SCALE] ?: 1f, prefs[THEME_TEXT_COLOR], alignment)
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

    suspend fun setThemeId(id: String) {
        store.edit { it[THEME_ID] = id }
    }

    /** Multiplies the theme's text sizes; kept within [FONT_SCALES]. Null brings them back. */
    suspend fun setThemeFontScale(scale: Float?) {
        require(scale == null || !scale.isNaN()) { "font scale is not a number" }
        store.edit { if (scale == null) it.remove(THEME_FONT_SCALE) else it[THEME_FONT_SCALE] = scale.coerceIn(FONT_SCALES) }
    }

    /** Replaces the theme's text color; null brings it back. */
    suspend fun setThemeTextColor(color: String?) {
        require(color == null || isThemeColor(color)) { "$color is not #RRGGBB or #AARRGGBB" }
        store.edit { if (color == null) it.remove(THEME_TEXT_COLOR) else it[THEME_TEXT_COLOR] = color }
    }

    /** Replaces the theme's alignment; null brings it back. */
    suspend fun setThemeAlignment(alignment: ThemeAlignment?) {
        store.edit { if (alignment == null) it.remove(THEME_ALIGNMENT) else it[THEME_ALIGNMENT] = alignment.stored }
    }
}
