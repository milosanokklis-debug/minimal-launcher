package dev.milo.minimal.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val APK_NAME = "minimal.apk"
private val VERSION = Regex("v?[0-9]+\\.[0-9]+\\.([0-9]+)")
private val json = Json { ignoreUnknownKeys = true }

/** A published build; [apkUrl] answers with [apkBytes] bytes. */
data class Release(val versionName: String, val versionCode: Int, val apkUrl: String, val apkBytes: Long)

/** The versionCode in a release tag or version name, such as `v0.1.220`; null when there is none. */
fun versionCodeOf(version: String): Int? = VERSION.matchEntire(version)?.groupValues?.get(1)?.toIntOrNull()

/** Reads GitHub's answer for one release: https://docs.github.com/en/rest/releases/releases#get-the-latest-release */
internal fun parseRelease(text: String): Release {
    val answer = try {
        json.decodeFromString<ReleaseAnswer>(text)
    } catch (error: IllegalArgumentException) {
        throw UpdateException(UpdateProblem.BAD_ANSWER, error)
    }
    val versionCode = versionCodeOf(answer.tag) ?: throw UpdateException(UpdateProblem.BAD_ANSWER)
    val apk = answer.assets.find { it.name == APK_NAME } ?: throw UpdateException(UpdateProblem.NO_APK)
    return Release(answer.tag.removePrefix("v"), versionCode, apk.url, apk.bytes)
}

@Serializable
private class ReleaseAnswer(@SerialName("tag_name") val tag: String, val assets: List<AssetAnswer>)

@Serializable
private class AssetAnswer(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    @SerialName("size") val bytes: Long,
)
