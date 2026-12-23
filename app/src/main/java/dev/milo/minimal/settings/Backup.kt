package dev.milo.minimal.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.widgets.WidgetHost

internal const val MAX_BACKUP_KILOBYTES = 4 * 1024

/** The whole setup as one JSON document: the settings and home layout in [store], and the imported themes. */
class Backup(
    private val store: DataStore<Preferences>,
    private val library: ThemeLibrary,
    private val widgets: WidgetHost,
) {
    /** The document. Throws a [RefusedFileException] when the setup cannot be saved. */
    suspend fun export(): String = TODO()

    /**
     * Replaces the settings and home layout by those of [text], and adds or replaces its themes. Throws a
     * [RefusedFileException] when it cannot; nothing has changed then.
     *
     * @return how many widgets were left out because this phone does not have them
     */
    suspend fun restore(text: String): Int = TODO()
}
