package dev.milo.minimal.update

import dev.milo.minimal.settings.readAtMost
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val MAX_ANSWER_BYTES = 1024 * 1024

/**
 * Finds, downloads and checks newer builds. Failures are thrown as an [UpdateException].
 *
 * @param latestUrl answers with the newest release as GitHub's API does
 * @param folder holds the downloaded APK and nothing else
 * @param read the facts of an APK file, null when it cannot be read
 */
class Updater(
    private val latestUrl: String,
    private val folder: File,
    private val installed: () -> PackageFacts,
    private val read: (File) -> PackageFacts?,
    private val timeoutMillis: Int = 15_000,
) {
    val apk = folder.resolve("minimal.apk")
    private val downloads = AtomicInteger()

    /** Whether the version called [versionName] is newer than the installed one. */
    fun isNewer(versionName: String): Boolean = (versionCodeOf(versionName) ?: 0) > installed().versionCode

    /** The newest release, null when it is not newer than the installed app. */
    suspend fun findNewer(): Release? = withContext(Dispatchers.IO) {
        val answer = get(latestUrl) { reading(UpdateProblem.CUT_OFF) { it.readAtMost(MAX_ANSWER_BYTES) } }
        parseRelease(answer.decodeToString()).takeIf { isNewer(it.versionName) }
    }

    /** Downloads [release] to [apk] and checks it; [onPercent] gets each new percentage. No other file stays behind. */
    suspend fun download(release: Release, onPercent: (Int) -> Unit) = withContext(Dispatchers.IO) {
        apk.delete()
        folder.mkdirs()
        // A cancelled download can still be ending, with a file of its own.
        val part = folder.resolve("minimal-${downloads.incrementAndGet()}.part")
        try {
            get(release.apkUrl) { copy(it, part, release.apkBytes, onPercent) }
            refusalOf(read(part), installed())?.let { throw UpdateException(it) }
            ensureActive()
            if (!part.renameTo(apk)) throw UpdateException(UpdateProblem.NOT_SAVED)
        } catch (error: UpdateException) {
            ensureActive()
            throw error
        } finally {
            part.delete()
        }
    }

    /** The facts of the downloaded [apk], checked again; null, and the file deleted, when it is no update any more. */
    suspend fun downloaded(): PackageFacts? = withContext(Dispatchers.IO) {
        if (!apk.exists()) return@withContext null
        val facts = read(apk)
        if (refusalOf(facts, installed()) == null) return@withContext facts
        apk.delete()
        null
    }

    private fun <T> get(url: String, action: (InputStream) -> T): T {
        val connection = reading(UpdateProblem.BAD_ANSWER) { URL(url).openConnection() } as? HttpURLConnection
            ?: throw UpdateException(UpdateProblem.BAD_ANSWER)
        connection.connectTimeout = timeoutMillis
        connection.readTimeout = timeoutMillis
        try {
            val stream = reading(UpdateProblem.OFFLINE) {
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> connection.inputStream
                    HttpURLConnection.HTTP_NOT_FOUND -> throw UpdateException(UpdateProblem.NO_RELEASE)
                    HttpURLConnection.HTTP_FORBIDDEN, 429 -> throw UpdateException(UpdateProblem.RATE_LIMIT)
                    else -> throw UpdateException(UpdateProblem.SERVER)
                }
            }
            return action(stream)
        } finally {
            connection.disconnect()
        }
    }
}

/** Writes exactly [size] bytes of [stream] to [file], until the coroutine is cancelled. */
private fun CoroutineScope.copy(stream: InputStream, file: File, size: Long, onPercent: (Int) -> Unit) {
    val buffer = ByteArray(64 * 1024)
    var done = 0L
    var percent = -1
    saving { file.outputStream() }.use { output ->
        while (true) {
            val count = reading(UpdateProblem.CUT_OFF) { stream.read(buffer) }
            ensureActive()
            if (count < 0) break
            done += count
            if (done > size) throw UpdateException(UpdateProblem.BAD_ANSWER)
            saving { output.write(buffer, 0, count) }
            val now = (done * 100 / size).toInt()
            if (now != percent) onPercent(now)
            percent = now
        }
    }
    if (done < size) throw UpdateException(UpdateProblem.CUT_OFF)
}

private fun <T> reading(failure: UpdateProblem, action: () -> T): T = try {
    action()
} catch (error: SocketTimeoutException) {
    throw UpdateException(UpdateProblem.TIMEOUT, error)
} catch (error: IOException) {
    throw UpdateException(failure, error)
}

internal inline fun <T> saving(action: () -> T): T = try {
    action()
} catch (error: IOException) {
    throw UpdateException(UpdateProblem.NOT_SAVED, error)
}
