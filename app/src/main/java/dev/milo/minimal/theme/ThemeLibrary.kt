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
            store(theme.id, text)
        } catch (error: IOException) {
            return@change ThemeImport.Refused("cannot be saved: ${error.message}")
        }
        registry.reload()
        ThemeImport.Added(theme)
    }

    /** Removes the imported theme [id]; a bundled one it hid shows again. */
    suspend fun delete(id: String) = change {
        filesOf(id).forEach(File::delete)
        registry.reload()
    }

    /** One change at a time, and never half of one. */
    private suspend fun <T> change(action: suspend () -> T): T =
        withContext(ioDispatcher + NonCancellable) { changing.withLock { action() } }

    private fun store(id: String, text: String) {
        val target = folder.resolve("$id.json")
        val temporary = folder.resolve("$id.tmp")
        val replaced = filesOf(id) - target
        try {
            folder.mkdirs()
            temporary.writeText(text)
            if (!temporary.renameTo(target)) throw IOException("cannot rename ${temporary.name}")
        } finally {
            temporary.delete()
        }
        replaced.forEach(File::delete)
    }

    private fun filesOf(id: String) = FolderThemeSource(folder).files()
        .filter { (it.parse() as? ParsedTheme.Valid)?.theme?.id == id }
        .map { folder.resolve(it.name) }
}
