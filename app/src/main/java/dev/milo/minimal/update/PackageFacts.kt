package dev.milo.minimal.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import java.io.File

/** What decides whether one APK may replace another. */
data class PackageFacts(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val certificates: Set<String>,
)

/** Why [apk] may not replace the [installed] app; null when it may. */
internal fun refusalOf(apk: PackageFacts?, installed: PackageFacts): UpdateProblem? = when {
    apk == null -> UpdateProblem.UNREADABLE_APK
    apk.packageName != installed.packageName -> UpdateProblem.WRONG_PACKAGE
    apk.certificates.isEmpty() || installed.certificates.isEmpty() -> UpdateProblem.NO_CERTIFICATE
    apk.certificates != installed.certificates -> UpdateProblem.WRONG_CERTIFICATE
    apk.versionCode <= installed.versionCode -> UpdateProblem.NOT_NEWER
    else -> null
}

@Suppress("DEPRECATION") // signingInfo of an APK file can be null, signatures is read on every version
private const val WITH_CERTIFICATES = PackageManager.GET_SIGNATURES

internal fun Context.installedFacts(): PackageFacts = packageManager.getPackageInfo(packageName, WITH_CERTIFICATES).facts()

/** The facts of the APK [file]; null when Android cannot read it. */
internal fun Context.factsOf(file: File): PackageFacts? =
    packageManager.getPackageArchiveInfo(file.path, WITH_CERTIFICATES)?.facts()

@Suppress("DEPRECATION") // see WITH_CERTIFICATES
private fun PackageInfo.facts() = PackageFacts(
    packageName,
    PackageInfoCompat.getLongVersionCode(this),
    versionName.orEmpty(),
    signatures.orEmpty().map { it.toCharsString() }.toSet(),
)
