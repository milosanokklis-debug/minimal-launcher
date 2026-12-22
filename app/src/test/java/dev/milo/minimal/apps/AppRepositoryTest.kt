package dev.milo.minimal.apps

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.milo.minimal.settings.UserPrefs
import java.io.File
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class AppRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val mail = SourceApp(AppKey("mail", "Main", 0), "Mail", isWorkProfile = false)
    private val notes = SourceApp(AppKey("notes", "Main", 0), "Notes", isWorkProfile = false)
    private val chat = SourceApp(AppKey("chat", "Main", 10), "Chat", isWorkProfile = true)

    private class FakeSource(vararg initial: SourceApp) : AppSource {
        var installed = initial.toList()
            set(value) {
                field = value
                version.value++
            }
        private val version = MutableStateFlow(0)
        val actions = mutableListOf<String>()

        // A StateFlow emits once on collection, as AppSource.changes must.
        override val changes = version.map {}
        override fun load() = installed
        override fun launch(key: AppKey) = actions.add("launch $key")
        override fun appInfo(key: AppKey) = actions.add("info $key")
        override fun uninstall(key: AppKey) = actions.add("uninstall $key")
    }

    private fun TestScope.repository(source: AppSource): AppRepository {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(folder.root, "settings.preferences_pb")
        }
        return AppRepository(
            source,
            UserPrefs(store),
            backgroundScope,
            locale = { Locale.US },
            loadDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
    }

    private suspend fun AppRepository.names(until: (List<AppEntry>) -> Boolean): List<String> =
        apps.first(until).map { it.displayName }

    @Test
    fun listsEveryProfileSorted() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository(FakeSource(notes, mail, chat))

        val apps = repository.apps.first { it.size == 3 }

        assertEquals(listOf("Chat", "Mail", "Notes"), apps.map { it.displayName })
        assertEquals(listOf(true, false, false), apps.map { it.isWorkProfile })
    }

    @Test
    fun hiddenAppsAreFlaggedAndNotVisible() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository(FakeSource(notes, mail, chat))

        repository.prefs.setHidden(mail.key, true)
        val apps = repository.apps.first { all -> all.any { it.hidden } }

        assertEquals(listOf(mail.key), apps.filter { it.hidden }.map { it.key })
        assertEquals(listOf("Chat", "Notes"), apps.visible().map { it.displayName })

        repository.prefs.setHidden(mail.key, false)
        assertEquals(3, repository.apps.first { all -> all.none { it.hidden } }.visible().size)
    }

    @Test
    fun renamingResortsAndABlankNameRestoresTheLabel() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository(FakeSource(notes, mail, chat))

        repository.prefs.rename(notes.key, "Agenda")
        assertEquals(listOf("Agenda", "Chat", "Mail"), repository.names { all -> all.any { it.customLabel != null } })

        repository.prefs.rename(notes.key, "  ")
        assertEquals(
            listOf("Chat", "Mail", "Notes"),
            repository.names { all -> all.size == 3 && all.none { it.customLabel != null } },
        )
    }

    @Test
    fun followsInstallsAndRemovals() = runTest(UnconfinedTestDispatcher()) {
        val source = FakeSource(mail)
        val repository = repository(source)
        assertEquals(listOf("Mail"), repository.names { it.size == 1 })

        source.installed = listOf(mail, notes)
        assertEquals(listOf("Mail", "Notes"), repository.names { it.size == 2 })

        source.installed = listOf(notes)
        assertEquals(listOf("Notes"), repository.names { it.size == 1 })
    }

    @Test
    fun passesActionsToTheSource() = runTest(UnconfinedTestDispatcher()) {
        val source = FakeSource(mail)
        val repository = repository(source)

        repository.launch(mail.key)
        repository.appInfo(mail.key)
        repository.uninstall(mail.key)

        assertEquals(listOf("launch ${mail.key}", "info ${mail.key}", "uninstall ${mail.key}"), source.actions)
    }
}
