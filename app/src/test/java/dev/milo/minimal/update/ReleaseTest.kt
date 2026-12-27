package dev.milo.minimal.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ReleaseTest {
    @Test
    fun theVersionCodeIsTheLastNumberOfTheTag() {
        assertEquals(220, versionCodeOf("v0.1.220"))
        assertEquals(220, versionCodeOf("0.1.220"))
    }

    @Test
    fun anUnreadableTagHasNoVersionCode() {
        listOf("", "nightly", "v0.1", "v0.1.", "v0.1.2-beta", "v0.1.-2", "v0.1.99999999999").forEach {
            assertNull(it, versionCodeOf(it))
        }
    }

    @Test
    fun aReleaseIsReadFromGitHubsAnswer() {
        val answer = """{"tag_name":"v0.1.220","id":5,"assets":[
            {"name":"notes.txt","size":3,"browser_download_url":"https://github.com/notes.txt"},
            {"name":"minimal.apk","size":123,"browser_download_url":"https://github.com/minimal.apk"}]}"""

        assertEquals(Release("0.1.220", 220, "https://github.com/minimal.apk", 123), parseRelease(answer))
    }

    @Test
    fun anAnswerThatIsNoReleaseIsRefused() {
        listOf("", "<html>", "[]", "{}", """{"tag_name":"v0.1.2"}""", """{"tag_name":"nightly","assets":[]}""").forEach {
            assertRefused(UpdateProblem.BAD_ANSWER, it)
        }
    }

    @Test
    fun aReleaseWithoutTheApkIsRefused() {
        assertRefused(
            UpdateProblem.NO_APK,
            """{"tag_name":"v0.1.2","assets":[{"name":"other.apk","size":1,"browser_download_url":"https://github.com/other.apk"}]}""",
        )
    }

    private fun assertRefused(problem: UpdateProblem, answer: String) {
        val error = assertThrows(answer, UpdateException::class.java) { parseRelease(answer) }
        assertEquals(answer, problem, error.problem)
    }
}
