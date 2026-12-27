package dev.milo.minimal.update

import java.io.File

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

    /** Whether the version called [versionName] is newer than the installed one. */
    fun isNewer(versionName: String): Boolean = TODO()

    /** The newest release, null when it is not newer than the installed app. */
    suspend fun findNewer(): Release? = TODO()

    /** Downloads [release] to [apk] and checks it; [onPercent] gets each new percentage. No other file stays behind. */
    suspend fun download(release: Release, onPercent: (Int) -> Unit): Unit = TODO()

    /** The facts of the downloaded [apk], checked again; null, and the file deleted, when it is no update any more. */
    suspend fun downloaded(): PackageFacts? = TODO()
}
