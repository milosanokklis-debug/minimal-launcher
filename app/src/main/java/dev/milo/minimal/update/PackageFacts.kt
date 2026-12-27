package dev.milo.minimal.update

import android.content.Context
import java.io.File

/** What decides whether one APK may replace another. */
data class PackageFacts(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val certificates: Set<String>,
)

/** Why [apk] may not replace the [installed] app; null when it may. */
internal fun refusalOf(apk: PackageFacts?, installed: PackageFacts): UpdateProblem? = TODO()

internal fun Context.installedFacts(): PackageFacts = TODO()

/** The facts of the APK [file]; null when Android cannot read it. */
internal fun Context.factsOf(file: File): PackageFacts? = TODO()
