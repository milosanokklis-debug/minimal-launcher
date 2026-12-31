package dev.milo.minimal.update

import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdaterTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @get:Rule
    val gitHub = FakeGitHub()

    private val installed = PackageFacts("dev.milo.minimal", 1, "0.1.1", setOf("aa"))
    private var inFile: PackageFacts? = installed.copy(versionCode = 2, versionName = "0.1.2")
    private lateinit var folder: File
    private lateinit var updater: Updater

    @Before
    fun setUp() {
        folder = temporary.root.resolve("updates")
        updater = Updater(gitHub.latestUrl, folder, { installed }, { inFile }, timeoutMillis = 1_000)
    }

    @Test
    fun aHigherReleaseIsOffered() = runBlocking {
        assertEquals("0.1.2", updater.findNewer()?.versionName)
    }

    @Test
    fun anEqualOrLowerReleaseIsNot() = runBlocking {
        listOf("v0.1.1", "v0.1.0").forEach {
            gitHub.release = gitHub.releaseJson(it)
            assertNull(it, updater.findNewer())
        }
    }

    @Test
    fun aFailedCheckTellsWhy() {
        gitHub.release = "{"
        assertCheckFails(UpdateProblem.BAD_ANSWER)
        gitHub.release = gitHub.releaseJson("nightly")
        assertCheckFails(UpdateProblem.BAD_ANSWER)
        gitHub.release = gitHub.releaseJson("v0.1.2", asset = "other.apk")
        assertCheckFails(UpdateProblem.NO_APK)
        mapOf(
            404 to UpdateProblem.NO_RELEASE,
            403 to UpdateProblem.RATE_LIMIT,
            429 to UpdateProblem.RATE_LIMIT,
            500 to UpdateProblem.SERVER,
        ).forEach { (status, problem) ->
            gitHub.status = status
            assertCheckFails(problem)
        }
    }

    @Test
    fun aServerThatDoesNotAnswerTimesOut() {
        gitHub.hangsAt = "/latest"

        assertCheckFails(UpdateProblem.TIMEOUT)
    }

    @Test
    fun withoutAConnectionItIsOffline() {
        gitHub.close()

        assertCheckFails(UpdateProblem.OFFLINE)
    }

    @Test
    fun aLinkThatIsNoWebAddressIsRefused() {
        for (link in listOf("minimal.apk", "file:///minimal.apk")) {
            assertFails(UpdateProblem.BAD_ANSWER) { updater.download(Release("0.1.2", link, 10)) {} }
        }
        assertNoFiles()
    }

    @Test
    fun aGoodDownloadIsKeptWholeAndShowsItsProgress() = runBlocking {
        val percents = mutableListOf<Int>()

        updater.download(newer(), percents::add)

        assertArrayEquals(gitHub.apk, updater.apk.readBytes())
        assertEquals(listOf("minimal.apk"), folder.list().orEmpty().toList())
        assertEquals(100, percents.last())
        assertEquals(percents.distinct().sorted(), percents)
        assertEquals("0.1.2", updater.downloaded()?.versionName)
    }

    @Test
    fun aRefusedApkIsDeleted() {
        mapOf(
            null to UpdateProblem.UNREADABLE_APK,
            installed.copy(versionCode = 2, packageName = "other") to UpdateProblem.WRONG_PACKAGE,
            installed.copy(versionCode = 2, certificates = setOf("bb")) to UpdateProblem.WRONG_CERTIFICATE,
            installed.copy(versionCode = 2, certificates = emptySet()) to UpdateProblem.NO_CERTIFICATE,
            installed to UpdateProblem.NOT_NEWER,
        ).forEach { (facts, problem) ->
            inFile = facts
            assertDownloadFails(problem)
        }
    }

    @Test
    fun aCutOffDownloadLeavesNothingAndCanBeRetried() = runBlocking {
        val release = newer()
        val whole = gitHub.apk
        gitHub.apk = whole.copyOf(whole.size / 2)
        assertDownloadFails(UpdateProblem.CUT_OFF, release)

        gitHub.apk = whole
        updater.download(release) {}

        assertTrue(updater.apk.exists())
    }

    @Test
    fun aDownloadThatStallsTimesOut() {
        val release = newer()
        gitHub.hangsAt = "/minimal.apk"

        assertDownloadFails(UpdateProblem.TIMEOUT, release)
    }

    @Test
    fun moreBytesThanAnnouncedAreRefused() {
        assertDownloadFails(UpdateProblem.BAD_ANSWER, newer().copy(apkBytes = 1000))
    }

    @Test
    fun aFullDiskIsTold() {
        val release = newer()
        folder.mkdirs()
        Files.createSymbolicLink(folder.toPath().resolve("minimal-1.part"), Paths.get("/dev/full"))

        assertDownloadFails(UpdateProblem.NOT_SAVED, release)
    }

    @Test
    fun aCancelledDownloadLeavesNothing() = runBlocking {
        val release = newer()
        gitHub.hangsAt = "/minimal.apk"
        val started = CompletableDeferred<Unit>()
        val download = async(Dispatchers.Default) { updater.download(release) { started.complete(Unit) } }
        started.await()

        download.cancel()

        try {
            download.await()
            fail("downloaded")
        } catch (_: CancellationException) {
        }
        download.join()
        assertNoFiles()
    }

    @Test
    fun aCancelledDownloadThatIsStillEndingLeavesTheNextOneAlone() = runBlocking {
        updater = Updater(gitHub.latestUrl, folder, { installed }, { inFile }, timeoutMillis = 60_000)
        val release = newer()
        gitHub.hangsAt = "/minimal.apk"
        val started = CompletableDeferred<Unit>()
        val stalled = async(Dispatchers.Default) { updater.download(release) { started.complete(Unit) } }
        started.await()
        stalled.cancel()
        gitHub.hangsAt = null

        updater.download(release) {}
        assertFalse(stalled.isCompleted)
        gitHub.hangUp()
        stalled.join()

        assertArrayEquals(gitHub.apk, updater.apk.readBytes())
        assertEquals(listOf("minimal.apk"), folder.list().orEmpty().toList())
    }

    @Test
    fun aDownloadedApkThatIsNoUpdateAnyMoreIsDeleted() = runBlocking {
        assertNull(updater.downloaded())
        updater.download(newer()) {}
        inFile = installed

        assertNull(updater.downloaded())

        assertFalse(updater.apk.exists())
    }

    private fun newer(): Release = runBlocking { checkNotNull(updater.findNewer()) }

    private fun assertCheckFails(problem: UpdateProblem) = assertFails(problem) { updater.findNewer() }

    private fun assertDownloadFails(problem: UpdateProblem, release: Release = newer()) {
        assertFails(problem) { updater.download(release) {} }
        assertNoFiles()
    }

    private fun assertNoFiles() = assertEquals(emptyList<String>(), folder.list().orEmpty().toList())

    private fun assertFails(problem: UpdateProblem, action: suspend () -> Unit) {
        try {
            runBlocking { action() }
            fail("expected $problem")
        } catch (error: UpdateException) {
            assertEquals(problem, error.problem)
        }
    }
}
