package dev.milo.minimal.home

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val LAYOUT = stringPreferencesKey("home_layout")
private val BROKEN = stringPreferencesKey("home_layout_broken")

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val mail = AppKey("mail", "Main", 0)
    private val notes = AppKey("notes", "Main", 0)
    private val chat = AppKey("chat", "Main", 10)

    private fun TestScope.dataStore() = PreferenceDataStoreFactory.create(scope = backgroundScope) {
        folder.root.resolve("settings.preferences_pb")
    }

    private suspend fun DataStore<Preferences>.text() = data.first()[LAYOUT]

    private suspend fun HomeStore.favorites() = layout.first().items.map { (it as AppItem).app }

    private fun entry(key: AppKey, hidden: Boolean = false) = AppEntry(key, key.packageName, null, hidden, false)

    private fun storeTest(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    @Test
    fun toggleFlipsAFavoriteAndStoresIt() = storeTest {
        val data = dataStore()
        val home = HomeStore(data)
        assertFalse(home.isFavorite(mail).first())

        home.toggleFavorite(mail)
        assertTrue(home.isFavorite(mail).first())
        assertEquals("""{"layoutVersion":1,"items":[{"type":"app","app":"mail/Main#0"}]}""", data.text())

        home.toggleFavorite(mail)
        assertFalse(home.isFavorite(mail).first())
    }

    @Test
    fun addToFolderAsksForAFolder() = storeTest {
        val home = HomeStore(dataStore())
        assertNull(home.pendingFolderPick.value)

        home.addToFolder(mail)
        assertEquals(mail, home.pendingFolderPick.value)

        home.clearFolderPick()
        assertNull(home.pendingFolderPick.value)
    }

    @Test
    fun onlyAnUninstalledPackageIsPruned() = storeTest {
        val home = HomeStore(dataStore())
        listOf(mail, notes, chat).forEach { home.toggleFavorite(it) }
        val installed = MutableStateFlow(emptyList<AppEntry>())
        backgroundScope.launch { home.pruneUninstalled(installed) }
        assertEquals("not loaded yet", listOf(mail, notes, chat), home.favorites())

        installed.value = listOf(entry(mail, hidden = true), entry(notes))
        assertEquals("work profile absent, mail hidden", listOf(mail, notes, chat), home.favorites())

        installed.value = listOf(entry(mail, hidden = true), entry(chat))
        assertEquals("notes is gone", listOf(mail, chat), home.layout.first { it.items.size == 2 }.items.map { (it as AppItem).app })
    }

    @Test
    fun aNewerDocumentIsNeverOverwritten() = storeTest {
        val newer = """{"layoutVersion":2,"items":[]}"""
        val data = dataStore()
        data.edit { it[LAYOUT] = newer }

        HomeStore(data).toggleFavorite(mail)

        assertEquals(newer, data.text())
    }

    @Test
    fun aBrokenDocumentIsCopiedBeforeTheFirstEdit() = storeTest {
        val data = dataStore()
        data.edit { it[LAYOUT] = "{oops" }
        val home = HomeStore(data)
        assertEquals(emptyList<AppKey>(), home.favorites())
        assertNull(data.data.first()[BROKEN])

        home.toggleFavorite(mail)
        home.toggleFavorite(notes)

        assertEquals("{oops", data.data.first()[BROKEN])
        assertEquals(listOf(mail, notes), home.favorites())
    }
}
