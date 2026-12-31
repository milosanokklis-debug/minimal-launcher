package dev.milo.minimal.apps

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLauncherApps
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.util.ReflectionHelpers.ClassParameter.from
import org.robolectric.util.ReflectionHelpers.callConstructor
import org.robolectric.util.ReflectionHelpers.newInstance

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LauncherAppSourceTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val users = context.getSystemService(UserManager::class.java)
    private val launcherApps = shadowOf(context.getSystemService(LauncherApps::class.java))
    private val source = LauncherAppSource(context)

    private fun workProfile(): UserHandle {
        shadowOf(users).addProfile(0, 10, "Work", 0)
        return users.getUserForSerialNumber(10)
    }

    @Test
    fun uninstallAsksTheSystemForThatProfile() {
        val work = workProfile()
        launcherApps.setActivityEnabled(work, ComponentName("com.example", "com.example.Main"))

        assertTrue(source.uninstall(AppKey("com.example", "com.example.Main", 10)))

        val intent = shadowOf(context).nextStartedActivity
        assertEquals(Intent.ACTION_DELETE, intent.action)
        assertEquals("package:com.example", intent.dataString)
        assertEquals(work, intent.getParcelableExtra(Intent.EXTRA_USER, UserHandle::class.java))
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun listsNoCopyOfMinimalItself() {
        val work = workProfile()
        for (user in listOf(Process.myUserHandle(), work)) {
            launcherApps.addActivity(user, activity(context.packageName, user))
            launcherApps.addActivity(user, activity("${context.packageName}.wallpapers", user))
        }

        assertEquals(List(2) { "${context.packageName}.wallpapers" }, source.load().map { it.key.packageName })
    }

    /** Android has no public way to make one. */
    private fun activity(of: String, user: UserHandle): LauncherActivityInfo {
        val info = ActivityInfo().apply {
            packageName = of
            name = "$of.Main"
            nonLocalizedLabel = of
            applicationInfo = ApplicationInfo().apply { packageName = of }
        }
        val internal = Class.forName("android.content.pm.LauncherActivityInfoInternal")
        val states = Class.forName("android.content.pm.IncrementalStatesInfo")
        return callConstructor(
            LauncherActivityInfo::class.java,
            from(Context::class.java, context),
            ClassParameter(
                internal,
                callConstructor(
                    internal,
                    from(ActivityInfo::class.java, info),
                    ClassParameter(states, newInstance(states)),
                    from(UserHandle::class.java, user),
                ),
            ),
        )
    }

    @Test
    fun actionsOnAMissingAppOrProfileReturnFalse() {
        workProfile()
        val goneApp = AppKey("com.gone", "com.gone.Main", 10)
        val goneProfile = AppKey("com.gone", "com.gone.Main", 99)

        listOf(goneApp, goneProfile).forEach {
            assertFalse(source.launch(it))
            assertFalse(source.appInfo(it))
            assertFalse(source.uninstall(it))
            assertNull(source.icon(it))
        }
        assertNull(shadowOf(context).nextStartedActivity)
    }

    /** What Android 15 does; Robolectric only answers that the activity is not enabled. */
    @Implements(LauncherApps::class)
    class ThrowingLauncherApps : ShadowLauncherApps() {
        @Implementation
        override fun isActivityEnabled(component: ComponentName, user: UserHandle): Boolean =
            throw IllegalArgumentException("Unknown component: $component")
    }

    @Test
    @Config(shadows = [ThrowingLauncherApps::class])
    fun anUninstalledAppDoesNotCrashOnAndroid15() {
        val gone = AppKey("com.gone", "com.gone.Main", 0)

        assertFalse(source.launch(gone))
        assertFalse(source.appInfo(gone))
        assertFalse(source.uninstall(gone))
    }

    @Test
    fun theCameraOpensWithAnyAppThatIsOne() {
        assertTrue(source.launchCamera())

        val intent = shadowOf(context).nextStartedActivity
        assertEquals(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, intent.action)
        assertNull("no app is named", intent.component ?: intent.`package`)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun withoutACameraAppNothingOpens() {
        shadowOf(context).checkActivities(true)

        assertFalse(source.launchCamera())
    }

    @Test
    fun changesEmitsWhenListeningAndOnPackageAndLocaleChanges() = runTest(UnconfinedTestDispatcher()) {
        var emissions = 0
        val collecting = launch { source.changes.collect { emissions++ } }
        assertEquals(1, emissions)

        launcherApps.notifyPackageAdded("com.example")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, emissions)

        launcherApps.notifyPackageRemoved("com.example")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(3, emissions)

        context.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(4, emissions)

        collecting.cancel()
        launcherApps.notifyPackageAdded("com.example")
        context.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(4, emissions)
    }
}
