package dev.milo.minimal.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/** Opens Android's own screens for an update. Throws an [UpdateException] when the phone lacks one. */
class Installer(private val context: Context) {
    /** Whether the user lets this app install others. */
    fun isAllowed(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun askPermission() =
        start(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))

    fun open(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        start(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private fun start(intent: Intent) = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (error: ActivityNotFoundException) {
        throw UpdateException(UpdateProblem.NO_INSTALLER, error)
    }
}
