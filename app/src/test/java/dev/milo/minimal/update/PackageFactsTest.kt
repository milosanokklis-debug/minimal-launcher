package dev.milo.minimal.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class PackageFactsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val installed = PackageFacts("dev.milo.minimal", 5, "0.1.5", setOf("aa"))

    @Test
    fun aHigherVersionWithTheSameNameAndCertificateIsTaken() {
        assertNull(refusalOf(installed.copy(versionCode = 6), installed))
    }

    @Test
    fun everythingElseIsRefusedWithItsOwnReason() {
        val newer = installed.copy(versionCode = 6)

        assertEquals(UpdateProblem.UNREADABLE_APK, refusalOf(null, installed))
        assertEquals(UpdateProblem.WRONG_PACKAGE, refusalOf(newer.copy(packageName = "dev.milo.other"), installed))
        assertEquals(UpdateProblem.WRONG_CERTIFICATE, refusalOf(newer.copy(certificates = setOf("bb")), installed))
        assertEquals(UpdateProblem.WRONG_CERTIFICATE, refusalOf(newer.copy(certificates = setOf("aa", "bb")), installed))
        assertEquals(UpdateProblem.NO_CERTIFICATE, refusalOf(newer.copy(certificates = emptySet()), installed))
        assertEquals(UpdateProblem.NOT_NEWER, refusalOf(installed, installed))
        assertEquals(UpdateProblem.NOT_NEWER, refusalOf(installed.copy(versionCode = 4), installed))
    }

    @Test
    fun twoAppsWithoutACertificateDoNotMatch() {
        val unsigned = installed.copy(certificates = emptySet())

        assertEquals(UpdateProblem.NO_CERTIFICATE, refusalOf(unsigned.copy(versionCode = 6), unsigned))
    }

    @Test
    fun anApkFileIsReadWithItsCertificates() {
        val info = PackageInfo().apply {
            packageName = "dev.milo.minimal"
            versionName = "0.1.7"
            @Suppress("DEPRECATION") // read by the code under test
            versionCode = 7
            @Suppress("DEPRECATION") // read by the code under test
            signatures = arrayOf(Signature("abcd"))
        }
        shadowOf(context.packageManager).setPackageArchiveInfo("/update.apk", info)

        assertEquals(PackageFacts("dev.milo.minimal", 7, "0.1.7", setOf("abcd")), context.factsOf(File("/update.apk")))
        assertNull(context.factsOf(File("/missing.apk")))
    }

    @Test
    fun theInstalledAppIsThisOne() {
        assertEquals("dev.milo.minimal", context.installedFacts().packageName)
        assertEquals(1, context.installedFacts().versionCode)
    }
}
