package dev.milo.minimal.theme

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ThemeImport {
    data class Added(val theme: MinimalTheme) : ThemeImport

    /** Nothing was written: [theme] would hide or replace the listed one with its id. */
    data class NeedsConfirm(val theme: MinimalTheme) : ThemeImport

    /** [reason] can be shown to the user. */
    data class Refused(val reason: String) : ThemeImport
}

/** Changes the imported themes in [folder], and has [registry] read them again. */
class ThemeLibrary(
    private val folder: File,
    private val registry: ThemeRegistry,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val changing = Mutex()

    /** Stores the theme file [text]. An id that is already listed is only stored with [replace]. */
    suspend fun import(text: String, replace: Boolean = false): ThemeImport = change {
        val theme = when (val parsed = ThemeParser.parse(text)) {
            is ParsedTheme.Refused -> return@change ThemeImport.Refused(parsed.reason)
            is ParsedTheme.Valid -> parsed.theme
        }
        registry.reload()
        if (!replace && registry.themes.value.any { it.id == theme.id }) return@change ThemeImport.NeedsConfirm(theme)
        try {
            store(mapOf(theme.id to text))
        } catch (error: IOException) {
            return@change ThemeImport.Refused("cannot be saved: ${error.message}")
        }
        ThemeImport.Added(theme)
    }

    /** Removes the imported theme [id]; a bundled one it hid shows again. */
    suspend fun delete(id: String) = change {
        imported().filter { it.first == id }.forEach { (_, file) -> folder.resolve(file.name).delete() }
        registry.reload()
    }

    /** The files of the imported themes, one per id. */
    suspend fun texts(): List<String> = change { imported().distinctBy { it.first }.map { (_, file) -> file.read() } }

    /** Adds or replaces the themes [texts] by id, once [first] is done. When either throws, no theme has changed. */
    suspend fun putAll(texts: Map<String, String>, first: suspend () -> Unit) = change { store(texts, first) }

    /** One change at a time, and never half of one. */
    private suspend fun <T> change(action: suspend () -> T): T =
        withContext(ioDispatcher + NonCancellable) { changing.withLock { action() } }

    private suspend fun store(texts: Map<String, String>, first: suspend () -> Unit = {}) {
        val temporary = texts.mapValues { (id, _) -> folder.resolve("$id.tmp") }
        try {
            folder.mkdirs()
            first()
            temporary.forEach { (id, file) -> file.writeText(texts.getValue(id)) }
            val replaced = imported().filter { (id, file) -> id in texts && file.name != "$id.json" }
            temporary.forEach { (id, file) ->
                if (!file.renameTo(folder.resolve("$id.json"))) throw IOException("cannot rename ${file.name}")
            }
            replaced.forEach { (_, file) -> folder.resolve(file.name).delete() }
        } finally {
            temporary.values.forEach(File::delete)
        }
        registry.reload()
    }

    /** Every usable file with its theme's id, in the order in which [ThemeRegistry] picks them. */
    private fun imported(): List<Pair<String, ThemeFile>> = FolderThemeSource(folder).files()
        .sortedBy { it.name }
        .mapNotNull { file -> (file.parse() as? ParsedTheme.Valid)?.let { it.theme.id to file } }
}
