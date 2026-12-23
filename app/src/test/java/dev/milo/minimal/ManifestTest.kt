package dev.milo.minimal

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManifestTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun noInternetPermission() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertFalse(Manifest.permission.INTERNET in info.requestedPermissions.orEmpty())
    }

    @Test
    fun canAskToUninstallWithoutSeeingEveryPackage() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertTrue(Manifest.permission.REQUEST_DELETE_PACKAGES in info.requestedPermissions.orEmpty())
        assertFalse(Manifest.permission.QUERY_ALL_PACKAGES in info.requestedPermissions.orEmpty())
    }

    @Test
    fun canOpenTheAlarmsAndTheNotificationShade() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertTrue(Manifest.permission.SET_ALARM in info.requestedPermissions.orEmpty())
        assertTrue("android.permission.EXPAND_STATUS_BAR" in info.requestedPermissions.orEmpty())
    }

    @Test
    fun mainActivityIsAHomeScreen() {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .setPackage(context.packageName)

        val found = context.packageManager.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo }

        assertEquals(listOf("dev.milo.minimal.MainActivity"), found.map { it.name })
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, found.single().launchMode)
        assertTrue(found.single().exported)
    }

    @Test
    fun appIsNamedMinimal() {
        assertEquals("Minimal", context.applicationInfo.loadLabel(context.packageManager).toString())
    }
}
