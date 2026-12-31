package dev.milo.minimal.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.theme.AppFont
import dev.milo.minimal.theme.Background
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.isThemeColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull

private val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
private const val RENAME_PREFIX = "rename:"
private val THEME_ID = stringPreferencesKey("theme_id")
private val THEME_FONT = stringPreferencesKey("theme_font")
private val THEME_FONT_SCALE = floatPreferencesKey("theme_font_scale")
private val THEME_TEXT_COLOR = stringPreferencesKey("theme_text_color")
private val WALLPAPER_TEXT_COLOR = stringPreferencesKey("wallpaper_text_color")
private val THEME_ALIGNMENT = stringPreferencesKey("theme_alignment")
private val BACKGROUND = stringPreferencesKey("background")
private val SWIPE_APP = stringPreferencesKey("swipe_app")
private val DAILY_UPDATE_CHECK = booleanPreferencesKey("daily_update_check")
private val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
private val FOUND_UPDATE = stringPreferencesKey("found_update")
private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/** Stored as the color for the Wallpaper theme when that follows the wallpaper although other themes have a color. */
private const val FOLLOWS_WALLPAPER = "auto"
private val ThemeAlignment.stored get() = name.lowercase()
private val Background.stored get() = name.lowercase()

val FONT_SCALES = 0.5f..2f

/** The file of the app's one [SettingsStore]; use it only through that. */
internal val Context.settingsFile: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { error ->
        Log.e("UserPrefs", "settings file is corrupt, starting empty", error)
        emptyPreferences()
    },
)

/** What the user changed about apps: hidden ones and new names, both by [AppKey] string. */
data class AppPrefs(val hidden: Set<String>, val names: Map<String, String>)

/** The chosen theme's id, null until the user picks one, and what goes on top of any theme. */
data class ThemePrefs(
    val id: String?,
    val fontScale: Float,
    val textColor: String?,
    val alignment: ThemeAlignment? = null,
    val background: Background = Background.WALLPAPER,
    val font: AppFont? = null,
    val wallpaperText: WallpaperText = WallpaperText.LikeOtherThemes,
) {
    /** What the user chose for the text of [theme], null for the theme's own. */
    fun textColorOn(theme: MinimalTheme): String? {
        if (theme.backdrop != ThemeBackdrop.WALLPAPER) return textColor
        return when (wallpaperText) {
            WallpaperText.LikeOtherThemes -> textColor
            WallpaperText.FollowsWallpaper -> null
            is WallpaperText.Own -> wallpaperText.color
        }
    }
}

/** The text color of themes that show the bare wallpaper, where a color can suit that is unreadable on other themes. */
sealed interface WallpaperText {
    /** Nothing chosen yet, so a color chosen for all themes counts, as it always did. */
    data object LikeOtherThemes : WallpaperText

    data object FollowsWallpaper : WallpaperText

    data class Own(val color: String) : WallpaperText
}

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
            val background = Background.entries.find { it.stored == prefs[BACKGROUND] } ?: Background.WALLPAPER
            ThemePrefs(
                prefs[THEME_ID],
                prefs[THEME_FONT_SCALE] ?: 1f,
                prefs[THEME_TEXT_COLOR],
                alignment,
                background,
                // A backup of a later version can name a font that this one does not have.
                AppFont.of(prefs[THEME_FONT]),
                when (val color = prefs[WALLPAPER_TEXT_COLOR]) {
                    null -> WallpaperText.LikeOtherThemes
                    FOLLOWS_WALLPAPER -> WallpaperText.FollowsWallpaper
                    else -> WallpaperText.Own(color)
                },
            )
        }
        .distinctUntilChanged()

    /** The app that a swipe to the right on home opens; null is the phone's camera app. */
    val swipeApp: Flow<AppKey?> = store.data.map { it[SWIPE_APP]?.let(AppKey::parse) }.distinctUntilChanged()

    /** Whether Settings looks for a new version once a day; on until the user turns it off. */
    val checksForUpdates: Flow<Boolean> = store.data.map { it[DAILY_UPDATE_CHECK] ?: true }.distinctUntilChanged()

    /** The version that the last check found, null when it found none. */
    val foundUpdate: Flow<String?> = store.data.map { it[FOUND_UPDATE] }.distinctUntilChanged()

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

    /** Replaces the theme's font; null brings it back. */
    suspend fun setThemeFont(font: AppFont?) {
        store.edit { if (font == null) it.remove(THEME_FONT) else it[THEME_FONT] = font.id }
    }

    /** Multiplies the theme's text sizes; kept within [FONT_SCALES]. Null brings them back. */
    suspend fun setThemeFontScale(scale: Float?) {
        require(scale == null || !scale.isNaN()) { "font scale is not a number" }
        store.edit { if (scale == null) it.remove(THEME_FONT_SCALE) else it[THEME_FONT_SCALE] = scale.coerceIn(FONT_SCALES) }
    }

    /** Replaces the text color of the themes that do not show the bare wallpaper; null brings it back. */
    suspend fun setThemeTextColor(color: String?) {
        requireColor(color)
        store.edit { if (color == null) it.remove(THEME_TEXT_COLOR) else it[THEME_TEXT_COLOR] = color }
    }

    /** Replaces the text color of the themes that show the bare wallpaper; null makes it follow the wallpaper. */
    suspend fun setWallpaperTextColor(color: String?) {
        requireColor(color)
        store.edit { it[WALLPAPER_TEXT_COLOR] = color ?: FOLLOWS_WALLPAPER }
    }

    private fun requireColor(color: String?) =
        require(color == null || isThemeColor(color)) { "$color is not #RRGGBB or #AARRGGBB" }

    /** Replaces the theme's alignment; null brings it back. */
    suspend fun setThemeAlignment(alignment: ThemeAlignment?) {
        store.edit { if (alignment == null) it.remove(THEME_ALIGNMENT) else it[THEME_ALIGNMENT] = alignment.stored }
    }

    suspend fun setBackground(background: Background) {
        store.edit { it[BACKGROUND] = background.stored }
    }

    /** Null brings the phone's camera app back. */
    suspend fun setSwipeApp(key: AppKey?) {
        store.edit { if (key == null) it.remove(SWIPE_APP) else it[SWIPE_APP] = key.toString() }
    }

    suspend fun setChecksForUpdates(on: Boolean) {
        store.edit { it[DAILY_UPDATE_CHECK] = on }
    }

    suspend fun setFoundUpdate(versionName: String?) {
        store.edit { if (versionName == null) it.remove(FOUND_UPDATE) else it[FOUND_UPDATE] = versionName }
    }

    /** Whether the daily check may be made at [now], in milliseconds; if so, it counts as made. */
    suspend fun claimDailyCheck(now: Long): Boolean {
        var isDue = false
        store.edit {
            val last = it[LAST_UPDATE_CHECK]
            isDue = it[DAILY_UPDATE_CHECK] != false && (last == null || now < last || now - last > DAY_MILLIS)
            if (isDue) it[LAST_UPDATE_CHECK] = now
        }
        return isDue
    }
}

private val SETTING_NAMES = setOf(
    HIDDEN_APPS,
    THEME_ID,
    THEME_FONT,
    THEME_FONT_SCALE,
    THEME_TEXT_COLOR,
    WALLPAPER_TEXT_COLOR,
    THEME_ALIGNMENT,
    BACKGROUND,
    SWIPE_APP,
    DAILY_UPDATE_CHECK,
).map { it.name }

private fun isUserSetting(name: String) = name in SETTING_NAMES || name.startsWith(RENAME_PREFIX)

/** What [UserPrefs] stored, by the stored names. */
internal fun Preferences.userSettings() = JsonObject(
    asMap().filterKeys { isUserSetting(it.name) }.entries.associate { (key, value) ->
        key.name to when (value) {
            is Set<*> -> JsonArray(value.map { JsonPrimitive(it as String) })
            is Float -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            else -> JsonPrimitive(value as String)
        }
    },
)

/** The settings that [json] has as [userSettings] wrote them. Other names are ignored, a bad value is refused. */
internal fun parseUserSettings(json: JsonObject): Preferences {
    val settings = mutablePreferencesOf()
    for ((name, value) in json) {
        if (isUserSetting(name) && !settings.put(name, value)) throw RefusedFileException("prefs: $name has a bad value")
    }
    return settings
}

internal fun MutablePreferences.replaceUserSettings(settings: Preferences) {
    asMap().keys.filter { isUserSetting(it.name) }.forEach { remove(it) }
    this += settings
}

/** False when the setting [name] cannot have the [value]. */
private fun MutablePreferences.put(name: String, value: JsonElement): Boolean {
    val text = value.textOrNull()
    when (name) {
        HIDDEN_APPS.name -> {
            val keys = (value as? JsonArray)?.map { it.textOrNull() ?: return false } ?: return false
            if (keys.any { AppKey.parse(it) == null }) return false
            this[HIDDEN_APPS] = keys.toSet()
        }
        THEME_ID.name -> this[THEME_ID] = text ?: return false
        THEME_FONT.name -> this[THEME_FONT] = text?.takeIf(String::isNotBlank) ?: return false
        THEME_FONT_SCALE.name -> {
            val scale = (value as? JsonPrimitive)?.takeUnless { it.isString }?.floatOrNull
            this[THEME_FONT_SCALE] = scale?.takeIf { it in FONT_SCALES } ?: return false
        }
        THEME_TEXT_COLOR.name -> this[THEME_TEXT_COLOR] = text?.takeIf(::isThemeColor) ?: return false
        WALLPAPER_TEXT_COLOR.name ->
            this[WALLPAPER_TEXT_COLOR] = text?.takeIf { it == FOLLOWS_WALLPAPER || isThemeColor(it) } ?: return false
        THEME_ALIGNMENT.name -> {
            val alignment = ThemeAlignment.entries.find { it.stored == text } ?: return false
            this[THEME_ALIGNMENT] = alignment.stored
        }
        BACKGROUND.name -> {
            val background = Background.entries.find { it.stored == text } ?: return false
            this[BACKGROUND] = background.stored
        }
        SWIPE_APP.name -> this[SWIPE_APP] = text?.takeIf { AppKey.parse(it) != null } ?: return false
        DAILY_UPDATE_CHECK.name -> {
            val isOn = (value as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
            this[DAILY_UPDATE_CHECK] = isOn ?: return false
        }
        else -> {
            if (text.isNullOrBlank() || AppKey.parse(name.removePrefix(RENAME_PREFIX)) == null) return false
            this[stringPreferencesKey(name)] = text
        }
    }
    return true
}

internal fun JsonElement.textOrNull() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
