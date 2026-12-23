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

    /** Adds or replaces the themes [texts] by id and then runs [last]. When either throws, no theme has changed. */
    suspend fun putAll(texts: Map<String, String>, last: suspend () -> Unit) = change { store(texts, last) }

    /** One change at a time, and never half of one. */
    private suspend fun <T> change(action: suspend () -> T): T =
        withContext(ioDispatcher + NonCancellable) { changing.withLock { action() } }

    /** Swaps the files in and then runs [last]; when either fails, the old files are put back. */
    private suspend fun store(texts: Map<String, String>, last: suspend () -> Unit = {}) {
        val swaps = texts.keys.map { Swap(folder, it) }
        try {
            folder.mkdirs()
            swaps.forEach { it.prepare(texts.getValue(it.id)) }
            try {
                swaps.forEach(Swap::apply)
                last()
            } catch (error: Exception) {
                swaps.forEach(Swap::undo)
                throw error
            }
        } finally {
            swaps.forEach(Swap::cleanUp)
        }
        imported().filter { (id, file) -> id in texts && file.name != "$id.json" }
            .forEach { (_, file) -> folder.resolve(file.name).delete() }
        registry.reload()
    }

    /** Every usable file with its theme's id, in the order in which [ThemeRegistry] picks them. */
    private fun imported(): List<Pair<String, ThemeFile>> = FolderThemeSource(folder).files()
        .sortedBy { it.name }
        .mapNotNull { file -> (file.parse() as? ParsedTheme.Valid)?.let { it.theme.id to file } }
}

/** Replaces `<id>.json` in [folder] in steps; the new and the old text wait in files that are not read as themes. */
private class Swap(folder: File, val id: String) {
    private val file = folder.resolve("$id.json")
    private val new = folder.resolve("$id.tmp")
    private val old = folder.resolve("$id.old")

    fun prepare(text: String) {
        new.writeText(text)
        old.delete()
        if (file.isFile) file.copyTo(old)
    }

    fun apply() {
        if (!new.renameTo(file)) throw IOException("cannot replace ${file.name}")
    }

    fun undo() {
        when {
            new.exists() -> {}
            old.exists() -> old.renameTo(file)
            else -> file.delete()
        }
    }

    fun cleanUp() {
        new.delete()
        old.delete()
    }
}
