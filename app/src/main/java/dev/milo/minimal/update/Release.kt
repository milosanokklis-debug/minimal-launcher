package dev.milo.minimal.update

/** A published build; [apkUrl] answers with [apkBytes] bytes. */
data class Release(val versionName: String, val versionCode: Int, val apkUrl: String, val apkBytes: Long)

/** The versionCode in a release tag or version name, such as `v0.1.220`; null when there is none. */
fun versionCodeOf(version: String): Int? = TODO()

/** Reads GitHub's answer for one release: https://docs.github.com/en/rest/releases/releases#get-the-latest-release */
internal fun parseRelease(text: String): Release = TODO()
