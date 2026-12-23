package dev.milo.minimal.settings

import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A file that is not read or written; [message] says why and can be shown to the user. */
class RefusedFileException(override val message: String, cause: Throwable? = null) : IOException(message, cause)

/** The text of the picked file that [open] reads; no more than [maxKilobytes] and one byte are read of it. */
internal suspend fun readPickedFile(maxKilobytes: Int, open: () -> InputStream?): String = withContext(Dispatchers.IO) {
    val bytes = try {
        (open() ?: throw RefusedFileException("cannot be read")).use { it.readAtMost(maxKilobytes * 1024 + 1) }
    } catch (error: RefusedFileException) {
        throw error
    } catch (error: IOException) {
        throw RefusedFileException("cannot be read: ${error.message}", error)
    } catch (error: RuntimeException) {
        throw RefusedFileException("cannot be read: ${error.message}", error)
    }
    if (bytes.size > maxKilobytes * 1024) throw RefusedFileException("larger than $maxKilobytes KB")
    bytes.decodeToString()
}

private fun InputStream.readAtMost(count: Int): ByteArray {
    val bytes = ByteArray(count)
    var size = 0
    while (size < count) {
        val read = read(bytes, size, count - size)
        if (read < 0) break
        size += read
    }
    return bytes.copyOf(size)
}
