package dev.milo.minimal.theme

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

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
    suspend fun import(text: String, replace: Boolean = false): ThemeImport = TODO()

    suspend fun delete(id: String): Unit = TODO()
}
