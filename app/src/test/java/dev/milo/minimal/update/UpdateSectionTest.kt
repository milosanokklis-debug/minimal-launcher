package dev.milo.minimal.update

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import dev.milo.minimal.BuildConfig
import dev.milo.minimal.home.tap
import dev.milo.minimal.settings.SettingsFixture
import dev.milo.minimal.settings.SettingsScreen
import dev.milo.minimal.settings.scrollSettingsTo
import dev.milo.minimal.theme.MinimalThemeProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

private const val UPDATE = "Update Minimal"
private const val DAILY = "Check once a day"
private const val NOTICE = "Version 0.1.2 is available: see Updates below"
private const val HOUR = 60 * 60 * 1000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpdateSectionTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val gitHub = FakeGitHub()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var settings: SettingsFixture
    private var isOpen by mutableStateOf(false)

    @Before
    fun setUp() {
        settings = SettingsFixture(folder, latestUrl = gitHub.latestUrl)
        forgetTheFoldersOfOtherTests()
        allowInstalls(true)
        shadowOf(app).clearNextStartedActivities()
        compose.setContent {
            MinimalThemeProvider(settings.registry) {
                if (isOpen) {
                    SettingsScreen(settings.viewModel, settings.updates, compose.activity, startAtThemes = false, onClose = {})
                }
            }
        }
    }

    /** FileProvider keeps its folders in a static field, and each test has another cache folder. */
    private fun forgetTheFoldersOfOtherTests() =
        ReflectionHelpers.getStaticField<MutableMap<*, *>>(FileProvider::class.java, "sCache").clear()

    private fun allowInstalls(allowed: Boolean) =
        shadowOf(app.packageManager).setCanRequestPackageInstalls(allowed)

    private fun open(daily: Boolean = false, storageIsFull: Boolean = false) {
        runBlocking { settings.prefs.setChecksForUpdates(daily) }
        if (storageIsFull) check(folder.root.resolve("settings.preferences_pb.tmp/full").mkdirs())
        isOpen = true
        compose.waitForIdle()
    }

    private fun reopen() {
        isOpen = false
        compose.waitForIdle()
        isOpen = true
        compose.waitForIdle()
    }

    private fun see(text: String) = compose.scrollSettingsTo(hasText(text, substring = true))

    private fun tapInList(text: String) {
        compose.scrollSettingsTo(hasText(text))
        compose.tap(text)
    }

    private fun assertAbsent(text: String) = compose.onNodeWithText(text, substring = true).assertDoesNotExist()

    private fun waitForRequests(count: Int) = compose.waitUntil(10_000) {
        compose.waitForIdle()
        gitHub.requests.size == count
    }

    private fun startedIntent(): Intent {
        var intent: Intent? = null
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            intent = shadowOf(app).nextStartedActivity
            intent != null
        }
        return checkNotNull(intent)
    }

    private fun assertOpensTheInstaller() {
        val intent = startedIntent()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertEquals("content://dev.milo.minimal.updates/updates/minimal.apk", intent.dataString)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Test
    fun theInstalledVersionShowsWithoutAnyRequest() {
        open()

        see("Installed version: ${BuildConfig.VERSION_NAME}")
        see(DAILY)
        compose.onNodeWithText(DAILY).assertIsOff()
        assertEquals(emptyList<String>(), gitHub.requests)
    }

    @Test
    fun aNewerVersionIsDownloadedAndHandedToTheInstaller() {
        open()

        tapInList(UPDATE)

        assertOpensTheInstaller()
        see("Version 0.1.2 is downloaded.")
        tapInList("Install")
        assertOpensTheInstaller()
        assertEquals(listOf("/latest", "/minimal.apk"), gitHub.requests)
    }

    @Test
    fun aVersionThatIsAlreadyDownloadedIsNotFetchedAgain() {
        open()
        tapInList(UPDATE)
        assertOpensTheInstaller()

        tapInList(UPDATE)

        assertOpensTheInstaller()
        assertEquals(listOf("/latest", "/minimal.apk", "/latest"), gitHub.requests)
    }

    @Test
    fun aDownloadThatIsNoLongerTheNewestIsReplaced() {
        open()
        tapInList(UPDATE)
        assertOpensTheInstaller()
        gitHub.release = gitHub.releaseJson("v0.1.3")

        tapInList(UPDATE)

        assertOpensTheInstaller()
        assertEquals(listOf("/latest", "/minimal.apk", "/latest", "/minimal.apk"), gitHub.requests)
    }

    @Test
    fun theSameVersionIsNoUpdate() {
        gitHub.release = gitHub.releaseJson("v0.1.1")
        open()

        tapInList(UPDATE)

        see("This is the newest version.")
        assertEquals(listOf("/latest"), gitHub.requests)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aFailedCheckSaysWhyAndCanBeRetried() {
        gitHub.status = 403
        open()
        tapInList(UPDATE)
        see("GitHub allows no more requests")

        gitHub.status = 200
        tapInList(UPDATE)

        assertOpensTheInstaller()
    }

    @Test
    fun anApkWithAnotherKeyIsRefusedWithTheWayOut() {
        settings.downloaded = settings.downloaded?.copy(certificates = setOf("bb"))
        open()

        tapInList(UPDATE)

        see("uninstall Minimal and install it again from https://github.com/milosanokklis-debug/minimal-launcher/releases/latest/download/minimal.apk")
        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals(emptyList<String>(), settings.updatesFolder.list().orEmpty().toList())
    }

    @Test
    fun aStalledDownloadShowsItsProgressAndTheTapAfterCancelWorksAtOnce() {
        gitHub.hangsAt = "/minimal.apk"
        open()
        tapInList(UPDATE)
        see("Downloading version 0.1.2: 50 %")

        tapInList("Cancel")

        see("Version 0.1.2 is available.")
        gitHub.hangsAt = null
        tapInList(UPDATE)
        assertOpensTheInstaller()
        see("Version 0.1.2 is downloaded.")
    }

    @Test
    fun aStalledCheckCanBeCancelledAndTheNextTapWorksAtOnce() {
        gitHub.hangsAt = "/latest"
        open()
        tapInList(UPDATE)
        see("Checking…")
        waitForRequests(1)

        tapInList("Cancel")

        see(UPDATE)
        assertAbsent("Checking…")
        assertNull(shadowOf(app).nextStartedActivity)
        gitHub.hangsAt = null
        tapInList(UPDATE)
        assertOpensTheInstaller()
    }

    @Test
    fun withoutThePermissionItIsExplainedAndTheDownloadIsKept() {
        allowInstalls(false)
        open()
        tapInList(UPDATE)

        tapInList("Open Android settings")
        val intent = startedIntent()
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, intent.action)
        assertEquals("package:dev.milo.minimal", intent.dataString)

        settings.updates.onResume()
        see("Android first asks you to let Minimal install apps")
        assertNull(shadowOf(app).nextStartedActivity)

        tapInList("Open Android settings")
        assertNotNull(startedIntent())
        allowInstalls(true)
        settings.updates.onResume()

        assertOpensTheInstaller()
        assertEquals(listOf("/latest", "/minimal.apk"), gitHub.requests)
    }

    @Test
    fun theDownloadGoesOnAfterAndroidEndedTheAppForThePermission() {
        allowInstalls(false)
        open()
        tapInList(UPDATE)
        tapInList("Open Android settings")
        assertNotNull(startedIntent())

        allowInstalls(true)
        settings.newUpdates().onResume()

        assertOpensTheInstaller()
    }

    @Test
    fun comingBackWithoutHavingAskedInstallsNothing() {
        open()
        tapInList(UPDATE)
        assertOpensTheInstaller()

        settings.updates.onResume()
        compose.waitForIdle()

        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun theDailyCheckShowsANoticeAndAsksOncePerDay() {
        open(daily = true)
        see(NOTICE)
        see("Version 0.1.2 is available.")
        assertEquals(listOf("/latest"), gitHub.requests)

        settings.updates = settings.newUpdates()
        settings.now += 23 * HOUR
        reopen()
        see(NOTICE)
        see(DAILY)
        compose.onNodeWithText(DAILY).assertIsOn()
        assertEquals(1, gitHub.requests.size)

        settings.now += 2 * HOUR
        reopen()
        waitForRequests(2)

        settings.now -= 100 * HOUR
        reopen()
        waitForRequests(3)
    }

    @Test
    fun switchedOffNoDailyCheckIsMade() {
        open(daily = true)
        waitForRequests(1)
        tapInList(DAILY)
        compose.waitUntil(10_000) {
            compose.waitForIdle()
            !settings.updates.checksDaily.value
        }

        settings.now += 48 * HOUR
        reopen()
        see(DAILY)

        assertEquals(1, gitHub.requests.size)
    }

    @Test
    fun aFailedDailyCheckStaysQuiet() {
        gitHub.status = 500
        open(daily = true)
        waitForRequests(1)

        see(UPDATE)

        assertAbsent("GitHub gave an answer")
        assertAbsent("is available")
    }

    @Test
    fun aPhoneThatCannotSaveStaysQuietUntilAskedToCheck() {
        open(daily = true, storageIsFull = true)
        see(UPDATE)
        assertAbsent("cannot be saved")
        assertEquals(emptyList<String>(), gitHub.requests)

        tapInList(UPDATE)

        see("cannot be saved")
    }

    @Test
    fun theNoticeGoesAwayOnceTheVersionIsInstalled() {
        open(daily = true)
        see(NOTICE)

        settings.installed = settings.installed.copy(versionCode = 2)
        settings.updates = settings.newUpdates()
        reopen()

        see("Font size")
        assertAbsent(NOTICE)
    }
}
