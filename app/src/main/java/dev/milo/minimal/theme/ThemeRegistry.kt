package dev.milo.minimal.theme

import dev.milo.minimal.settings.ThemePrefs
import dev.milo.minimal.settings.UserPrefs
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ThemeInfo(val id: String, val name: String, val source: Source, val theme: MinimalTheme) {
    enum class Source { IMPORTED, BUNDLED, BUILTIN }
}

/** A theme file that was skipped; [reason] can be shown to the user. */
data class ThemeProblem(val file: String, val reason: String)

/** Every usable theme and the one in use. Only the built-in theme is there until the first [reload]. */
class ThemeRegistry(
    private val imported: ThemeSource,
    private val bundled: ThemeSource,
    prefs: UserPrefs,
    scope: CoroutineScope,
    private val loadDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val builtIn = MinimalTheme.BuiltIn.info(ThemeInfo.Source.BUILTIN)
    private val loading = Mutex()
    private val _themes = MutableStateFlow(listOf(builtIn))
    private val _problems = MutableStateFlow(emptyList<ThemeProblem>())

    /** One theme per id: an imported one hides a bundled one, which hides the built-in one. */
    val themes: StateFlow<List<ThemeInfo>> = _themes.asStateFlow()

    /** The files the last [reload] skipped. */
    val problems: StateFlow<List<ThemeProblem>> = _problems.asStateFlow()

    /** The chosen theme with the user's overrides; `minimal` when the chosen one is gone. */
    val active: StateFlow<MinimalTheme> = combine(themes, prefs.theme) { all, chosen ->
        val info = all.find { it.id == chosen.id } ?: all.first { it.id == builtIn.id }
        info.theme.withOverrides(chosen)
    }.stateIn(scope, SharingStarted.Eagerly, builtIn.theme)

    /** Reads the theme files again. */
    suspend fun reload() = withContext(loadDispatcher) {
        loading.withLock {
            val problems = mutableListOf<ThemeProblem>()
            val found = imported.load(ThemeInfo.Source.IMPORTED, problems) +
                bundled.load(ThemeInfo.Source.BUNDLED, problems) +
                builtIn
            _themes.value = found.distinctBy { it.id }
            _problems.value = problems
        }
    }
}

private fun ThemeSource.load(source: ThemeInfo.Source, problems: MutableList<ThemeProblem>): List<ThemeInfo> =
    files().sortedBy { it.name }.mapNotNull { file ->
        when (val parsed = file.parse()) {
            is ParsedTheme.Valid -> parsed.theme.info(source)
            is ParsedTheme.Refused -> {
                problems += ThemeProblem(file.name, parsed.reason)
                null
            }
        }
    }

internal fun ThemeFile.parse(): ParsedTheme = try {
    ThemeParser.parse(read())
} catch (e: IOException) {
    ParsedTheme.Refused("cannot be read: ${e.message}")
}

private fun MinimalTheme.info(source: ThemeInfo.Source) = ThemeInfo(id, name, source, this)

private fun MinimalTheme.withOverrides(overrides: ThemePrefs) = copy(
    colors = colors.copy(text = overrides.textColorOn(this) ?: colors.text),
    alignment = overrides.alignment ?: alignment,
    font = font.copy(
        family = overrides.font?.id ?: font.family,
        labelSp = font.labelSp * overrides.fontScale,
        headerSp = font.headerSp * overrides.fontScale,
        clockSp = font.clockSp * overrides.fontScale,
        dateSp = font.dateSp * overrides.fontScale,
    ),
)
