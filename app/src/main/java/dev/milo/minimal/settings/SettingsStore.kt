package dev.milo.minimal.settings

import androidx.datastore.core.DataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [store], in which no flow starts during a write. In DataStore 1.1.1 such a flow can take the old data for the new and
 * never show the write, or fail with a FileNotFoundException on the first write. Newer versions still have the first fault.
 *
 * The lock is never held while waiting for the caller's thread, so a blocked main thread cannot keep it.
 * A transform must not collect [data]: it would wait for itself.
 */
class SettingsStore<T>(private val store: DataStore<T>) : DataStore<T> {
    private val startOrWrite = Mutex()

    override val data: Flow<T> = flow {
        var isStarting = true
        startOrWrite.lock()
        try {
            store.data.collect { value ->
                if (isStarting) {
                    isStarting = false
                    startOrWrite.unlock()
                }
                emit(value)
            }
        } finally {
            if (isStarting) startOrWrite.unlock()
        }
    }.flowOn(Dispatchers.Unconfined)

    /** Runs [transform] on a thread of [store]. Also ends a write whose caller is cancelled, because DataStore does not stop it either. */
    override suspend fun updateData(transform: suspend (T) -> T): T =
        withContext(NonCancellable + Dispatchers.Unconfined) { startOrWrite.withLock { store.updateData(transform) } }
}
