package dev.milo.minimal.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import dev.milo.minimal.home.HOME_LAYOUT
import dev.milo.minimal.home.HomeLayout
import dev.milo.minimal.home.StoredLayout
import dev.milo.minimal.home.WidgetItem
import dev.milo.minimal.home.editHomeLayout
import dev.milo.minimal.home.parseHomeLayout
import dev.milo.minimal.theme.ParsedTheme
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeParser
import dev.milo.minimal.widgets.WidgetHost
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

internal const val MAX_BACKUP_KILOBYTES = 4 * 1024
private const val BACKUP_VERSION = 1
private const val APP = "dev.milo.minimal"
private const val MAX_DEPTH = 100
private const val MAX_SHOWN = 40
private const val NEWER_HOME = "the home screen of this phone is from a newer version of this app"

/** The whole setup as one JSON document: the settings and home layout in [store], and the imported themes. */
class Backup(
    private val store: DataStore<Preferences>,
    private val library: ThemeLibrary,
    private val widgets: WidgetHost,
) {
    /** The document. Throws a [RefusedFileException] when the setup cannot be saved. */
    suspend fun export(): String = refusing("cannot read the settings") {
        val prefs = store.data.first()
        val home = parseHomeLayout(prefs[HOME_LAYOUT])
        if (home.state == StoredLayout.State.NEWER) refuse(NEWER_HOME)
        val text = buildJsonObject {
            put("backupVersion", BACKUP_VERSION)
            put("app", APP)
            put("prefs", prefs.userSettings())
            put("homeLayout", Json.parseToJsonElement(home.layout.encode()))
            put("themes", JsonArray(library.texts().map(::JsonPrimitive)))
        }.toString()
        if (text.encodeToByteArray().size > MAX_BACKUP_KILOBYTES * 1024) refuse("larger than $MAX_BACKUP_KILOBYTES KB")
        text
    }

    /**
     * Replaces the settings and home layout by those of [text], and adds or replaces its themes. Throws a
     * [RefusedFileException] when it cannot; nothing has changed then.
     *
     * @return how many widgets were left out because this phone does not have them
     */
    suspend fun restore(text: String): Int = refusing("cannot be saved") {
        val document = parseDocument(text)
        val settings = parseUserSettings(document["prefs"] as? JsonObject ?: refuse("prefs is not an object"))
        val layout = parseLayout(document["homeLayout"])
        val themes = parseThemes(document["themes"])

        val restored = widgets.keepHeld(layout)
        library.putAll(themes) {
            var replaced = HomeLayout()
            store.edit { prefs ->
                prefs.replaceUserSettings(settings)
                val state = prefs.editHomeLayout {
                    replaced = it
                    restored
                }
                if (state == StoredLayout.State.NEWER) refuse(NEWER_HOME)
            }
            (replaced.widgetIds() - restored.widgetIds()).forEach(widgets::free)
        }
        layout.items.size - restored.items.size
    }
}

private fun HomeLayout.widgetIds() = items.filterIsInstance<WidgetItem>().map { it.id }.toSet()

/** [layout] without the widgets that this host does not hold. */
private fun WidgetHost.keepHeld(layout: HomeLayout): HomeLayout = try {
    HomeLayout(
        layout.items.filter { it !is WidgetItem || provider(it.id)?.toString() == it.provider }
            .map { if (it is WidgetItem) it.withHeight(it.heightDp) else it },
    )
} catch (error: RuntimeException) {
    throw RefusedFileException("cannot look up the widgets: ${error.message}", error)
}

/** Deletes the widget [id]; the setup is already restored, so a failure is only logged. */
private fun WidgetHost.free(id: Int) {
    try {
        delete(id)
    } catch (error: RuntimeException) {
        Log.w("Backup", "cannot free widget $id", error)
    }
}

private fun parseDocument(text: String): JsonObject {
    val json = try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        refuse("not a backup: not JSON")
    } catch (_: StackOverflowError) {
        refuse("not a backup: not JSON")
    }
    if (json.isDeeperThan(MAX_DEPTH)) refuse("not a backup: nested too deeply")
    val document = json as? JsonObject
    if (document?.get("app")?.textOrNull() != APP) refuse("not a backup of this app")
    val given = document["backupVersion"]
    val version = (given as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull ?: 0
    if (version < 1) refuse("backupVersion: ${given.toString().take(MAX_SHOWN)} is not a whole number from 1")
    if (version > BACKUP_VERSION) {
        refuse("backupVersion $version is newer than $BACKUP_VERSION, the newest this app reads")
    }
    return document
}

private fun JsonElement.isDeeperThan(levels: Int): Boolean = when (this) {
    is JsonPrimitive -> false
    is JsonArray -> levels == 0 || any { it.isDeeperThan(levels - 1) }
    is JsonObject -> levels == 0 || values.any { it.isDeeperThan(levels - 1) }
}

private fun parseLayout(json: JsonElement?): HomeLayout {
    val stored = parseHomeLayout(json.toString())
    return when (stored.state) {
        StoredLayout.State.READABLE -> stored.layout
        StoredLayout.State.NEWER -> refuse("homeLayout is from a newer version of this app")
        StoredLayout.State.BROKEN -> refuse("homeLayout is not a home layout")
    }
}

/** The theme files in [json] by id; the last of an id counts. */
private fun parseThemes(json: JsonElement?): Map<String, String> {
    val texts = json as? JsonArray ?: refuse("themes is not a list")
    return texts.mapIndexed { index, element ->
        val text = element.textOrNull() ?: refuse("theme ${index + 1} is not a text")
        when (val parsed = ThemeParser.parse(text)) {
            is ParsedTheme.Valid -> parsed.theme.id to text
            is ParsedTheme.Refused -> refuse("theme ${index + 1}: ${parsed.reason}")
        }
    }.toMap()
}

private fun refuse(reason: String): Nothing = throw RefusedFileException(reason)

/** Runs [action] off the main thread; a failed read or write in it is refused as [failure]. */
private suspend fun <T> refusing(failure: String, action: suspend () -> T): T = withContext(Dispatchers.IO) {
    try {
        action()
    } catch (error: IOException) {
        throw RefusedFileException("$failure: ${error.message}", error)
    }
}
