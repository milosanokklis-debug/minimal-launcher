package dev.milo.minimal.settings

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A file that is not read or written; [message] says why and can be shown to the user. */
class RefusedFileException(override val message: String, cause: Throwable? = null) : IOException(message, cause)

/** The text of the picked file that [open] reads; no more than [maxKilobytes] and one byte are read of it. */
internal suspend fun readPickedFile(maxKilobytes: Int, open: () -> InputStream?): String = withContext(Dispatchers.IO) {
    val bytes = open.use("cannot be read") { it.readAtMost(maxKilobytes * 1024 + 1) }
    if (bytes.size > maxKilobytes * 1024) throw RefusedFileException("larger than $maxKilobytes KB")
    bytes.decodeToString()
}

/** Replaces the content of the picked file that [open] opens with [text]. */
internal suspend fun writePickedFile(text: String, open: () -> OutputStream?) = withContext(Dispatchers.IO) {
    open.use("cannot be written") { it.write(text.encodeToByteArray()) }
}

/** Runs [action] on the opened stream; whatever a file app does wrong is refused as [failure]. */
private fun <S : Closeable, T> (() -> S?).use(failure: String, action: (S) -> T): T = try {
    (this() ?: throw RefusedFileException(failure)).use(action)
} catch (error: RefusedFileException) {
    throw error
} catch (error: IOException) {
    throw RefusedFileException("$failure: ${error.message}", error)
} catch (error: RuntimeException) {
    throw RefusedFileException("$failure: ${error.message}", error)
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
