package dev.milo.minimal.drawer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.FakeSource
import dev.milo.minimal.apps.sourceApp
import dev.milo.minimal.settings.UserPrefs
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DrawerViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val zoom = sourceApp("Zoom")
    private val secret = sourceApp("Secret")
    private val source = FakeSource(
        zoom, sourceApp("Maps"), secret, sourceApp("Éclair"), sourceApp("1Password"), sourceApp("Mail"),
    )

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    /** Over every app of [source], with Secret hidden. */
    private suspend fun TestScope.viewModel(): DrawerViewModel {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(folder.root, "settings.preferences_pb")
        }
        val repository = AppRepository(
            source,
            UserPrefs(store),
            backgroundScope,
            locale = { Locale.US },
            loadDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        repository.prefs.setHidden(secret.key, true)
        val viewModel = DrawerViewModel(repository, NoHomeActions, locale = { Locale.US })
        viewModel.list.first { it.apps.size == 5 }
        return viewModel
    }

    private suspend fun DrawerViewModel.search(query: String): DrawerList {
        setQuery(query)
        return list.first { it.query == query }
    }

    private val DrawerList.names get() = apps.map { it.displayName }

    @Test
    fun listsVisibleAppsByLetterWithTheRowOfEachLetter() = runTest(UnconfinedTestDispatcher()) {
        val list = viewModel().list.value

        assertEquals(listOf("1Password", "Éclair", "Mail", "Maps", "Zoom"), list.names)
        assertEquals(listOf("#" to 0, "E" to 1, "M" to 2, "Z" to 4), list.letterRows.toList())
        assertEquals("#ABCDEFGHIJKLMNOPQRSTUVWXYZ", list.letters.joinToString(""))
    }

    @Test
    fun filtersByNameIgnoringCaseAccentsAndHiddenApps() = runTest(UnconfinedTestDispatcher()) {
        val viewModel = viewModel()

        assertEquals(listOf("Mail", "Maps"), viewModel.search("MA").names)
        assertEquals(listOf("Éclair"), viewModel.search("e").names)
        assertEquals(listOf("1Password"), viewModel.search(" word ").names)
        assertEquals(emptyList<String>(), viewModel.search("secret").names)
        assertEquals(5, viewModel.search("").apps.size)
    }

    @Test
    fun letterRowsFollowTheFilteredList() = runTest(UnconfinedTestDispatcher()) {
        val list = viewModel().search("o")

        assertEquals(listOf("1Password", "Zoom"), list.names)
        assertEquals(listOf("#" to 0, "Z" to 1), list.letterRows.toList())
        assertEquals(listOf("#", "Z"), list.letters)
    }

    @Test
    fun submitLaunchesASingleMatch() = runTest(UnconfinedTestDispatcher()) {
        val viewModel = viewModel()
        viewModel.search("zo")

        assertTrue(viewModel.submit())
        assertEquals(listOf("launch ${zoom.key}"), source.actions)
    }

    @Test
    fun submitDoesNothingWithZeroOrTwoMatches() = runTest(UnconfinedTestDispatcher()) {
        val viewModel = viewModel()

        viewModel.search("ma")
        assertFalse(viewModel.submit())
        viewModel.search("xyz")
        assertFalse(viewModel.submit())

        assertEquals(emptyList<String>(), source.actions)
    }
}
