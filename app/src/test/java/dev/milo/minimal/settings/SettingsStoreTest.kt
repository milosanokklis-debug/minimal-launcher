package dev.milo.minimal.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val writing = CountDownLatch(1)
    private val mayWrite = CountDownLatch(1)

    /** Writes stop halfway until [mayWrite]. */
    private val slowWrites = object : Serializer<String> {
        override val defaultValue = "old"

        override suspend fun readFrom(input: InputStream) = input.readBytes().decodeToString()

        override suspend fun writeTo(t: String, output: OutputStream) {
            writing.countDown()
            mayWrite.await()
            output.write(t.encodeToByteArray())
        }
    }
    private val dataStore = DataStoreFactory.create(slowWrites, scope = scope) { folder.root.resolve("settings") }

    @After
    fun tearDown() {
        mayWrite.countDown()
        scope.cancel()
    }

    /** What a flow of [store] that starts during the write of "new" shows within [millis]; null when it does not show it. */
    private fun newSeenByAFlowStartedDuringTheWrite(store: DataStore<String>, millis: Long): String? = runBlocking(Dispatchers.Default) {
        store.data.first()
        launch { store.updateData { "new" } }
        writing.await()
        val seen = async { withTimeoutOrNull(millis) { store.data.first { it == "new" } } }
        delay(500)
        mayWrite.countDown()
        seen.await()
    }

    @Test
    fun aFlowThatStartsDuringAWriteShowsIt() {
        assertEquals("new", newSeenByAFlowStartedDuringTheWrite(SettingsStore(dataStore), 30_000))
    }

    /** When this fails after an update of DataStore, [SettingsStore] may have become needless. */
    @Test
    fun withoutItTheFlowNeverShowsTheWrite() {
        assertNull(newSeenByAFlowStartedDuringTheWrite(dataStore, 3_000))
    }

    @Test
    fun aFlowOrWriteThatIsCancelledHoldsNothingUp() = runBlocking(Dispatchers.Default) {
        val store = SettingsStore(dataStore)
        val write = launch { store.updateData { "new" } }
        writing.await()
        val waiting = launch { store.data.first() }
        delay(100)
        waiting.cancel()
        write.cancel()
        mayWrite.countDown()

        assertEquals("new", withTimeout(30_000) { store.data.first() })
        assertEquals("newer", withTimeout(30_000) { store.updateData { "newer" } })
    }

    @Test
    fun aBlockedCallerDoesNotKeepOthersFromReading() {
        mayWrite.countDown()
        val store = SettingsStore(dataStore)
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { main ->
            runBlocking(main) {
                val reader = launch { store.data.collect {} }
                val writer = launch { store.updateData { "new" } }
                yield()

                val seen = runBlocking { withTimeoutOrNull(30_000) { store.data.first() } }

                assertNotNull("blocked", seen)
                writer.join()
                reader.cancel()
            }
        }
    }
}
