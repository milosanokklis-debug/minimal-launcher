package dev.milo.minimal.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.Swipe
import dev.milo.minimal.home.AppItem
import dev.milo.minimal.home.FolderItem
import dev.milo.minimal.home.HomeLayout
import dev.milo.minimal.home.HomeStore
import dev.milo.minimal.home.UnknownItem
import dev.milo.minimal.home.WidgetItem
import dev.milo.minimal.theme.AppFont
import dev.milo.minimal.theme.FolderThemeSource
import dev.milo.minimal.theme.ThemeBackdrop
import dev.milo.minimal.theme.ThemeLibrary
import dev.milo.minimal.theme.ThemeRegistry
import dev.milo.minimal.theme.ThemeSource
import dev.milo.minimal.widgets.FakeWidgetHost
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val LAYOUT = stringPreferencesKey("home_layout")

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val mail = AppKey("mail", "Main", 0)
    private val chat = AppKey("chat", "Main", 10)
    private val clock = AppKey("clock", "Digital", 0)
    private val ink = """{"id": "ink", "name": "Ink"}"""
    private val paper = """{ "id": "paper", "name": "Paper", "later": [1] }"""

    /** One phone's setup, stored under [name]. */
    private inner class Phone(scope: TestScope, name: String) {
        val themes: File = temporary.root.resolve("$name-themes")
        val data: DataStore<Preferences> = settingsStore(scope.backgroundScope) {
            temporary.root.resolve("$name.preferences_pb")
        }
        val prefs = UserPrefs(data)
        val home = HomeStore(data)
        val host = FakeWidgetHost()
        private val io = UnconfinedTestDispatcher(scope.testScheduler)
        val registry = ThemeRegistry(
            FolderThemeSource(themes),
            object : ThemeSource {
                override fun files() = emptyList<Nothing>()
            },
            prefs,
            scope.backgroundScope,
            io,
        )
        val library = ThemeLibrary(themes, registry, io)
        val backup = Backup(data, library, host)

        fun addWidget(provider: AppKey) = host.allocate().also { host.bindIfAllowed(it, provider) }

        suspend fun stored() = data.data.first().asMap().mapKeys { it.key.name }

        fun themeTexts() = themes.listFiles().orEmpty().associate { it.name to it.readText() }

        suspend fun state() = Triple(stored(), themeTexts(), host.live.toSet())
    }

    private fun backupTest(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    private suspend fun Phone.fill() {
        prefs.setHidden(mail, true)
        prefs.rename(chat, "Talk \"now\"")
        prefs.setThemeId("ink")
        prefs.setThemeFont(AppFont.LORA)
        prefs.setThemeFontScale(1.1f)
        prefs.setThemeTextColor("#112233")
        prefs.setSwipeApp(Swipe.RIGHT, mail)
        prefs.setSwipeApp(Swipe.DOWN, chat)
        prefs.setSwipeApp(Swipe.UP, mail)
        prefs.setWallpaperTextColor("#445566")
        prefs.setChecksForUpdates(false)
        library.import(ink)
        library.import(paper)
        val widget = addWidget(clock)
        home.edit {
            HomeLayout(
                listOf(
                    AppItem(mail),
                    FolderItem("f1", "Work", listOf(chat)),
                    WidgetItem(widget, clock.toString(), 120),
                    UnknownItem(Json.parseToJsonElement("""{"type":"later","x":[1,{"y":null}]}""")),
                ),
            )
        }
    }

    private suspend fun Phone.assertRefused(text: String, reason: String) {
        val before = state()
        try {
            backup.restore(text)
            fail("restored, but expected: $reason")
        } catch (refusal: RefusedFileException) {
            assertEquals(reason, refusal.message)
        }
        assertEquals(before, state())
    }

    private fun document(
        app: String = "\"dev.milo.minimal\"",
        version: String = "1",
        prefs: String = "{}",
        layout: String = """{"layoutVersion":1,"items":[]}""",
        themes: String = "[]",
    ) = """{"backupVersion":$version,"app":$app,"prefs":$prefs,"homeLayout":$layout,"themes":$themes}"""

    @Test
    fun aRestoreOnAnEmptyPhoneGivesTheSameSetup() = backupTest {
        val old = Phone(this, "old").apply { fill() }
        val new = Phone(this, "new")
        new.addWidget(clock)

        val leftOut = new.backup.restore(old.backup.export())

        assertEquals(0, leftOut)
        assertEquals(old.stored(), new.stored())
        assertEquals(old.home.layout.first(), new.home.layout.first())
        assertEquals(mapOf("ink.json" to ink, "paper.json" to paper), new.themeTexts())
        assertEquals("Ink", new.registry.active.first { it.id == "ink" }.name)
        assertEquals(emptyList<Int>(), new.host.deleted)
    }

    @Test
    fun theThemesWithABackdropComeBackChosen() = backupTest {
        for ((id, backdrop) in mapOf("wallpaper" to ThemeBackdrop.WALLPAPER, "aquatic" to ThemeBackdrop.AQUATIC)) {
            val file = File("../themes/$id.json").readText()
            val old = Phone(this, "old-$id").apply {
                library.import(file)
                prefs.setThemeId(id)
            }
            val new = Phone(this, "new-$id")

            new.backup.restore(old.backup.export())

            assertEquals(mapOf("$id.json" to file), new.themeTexts())
            assertEquals(backdrop, new.registry.active.first { it.id == id }.backdrop)
        }
    }

    @Test
    fun theDocumentHasTheseFields() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }

        val expected = """
            {
              "backupVersion": 1,
              "app": "dev.milo.minimal",
              "prefs": {
                "hidden_apps": ["mail/Main#0"],
                "rename:chat/Main#10": "Talk \"now\"",
                "theme_id": "ink",
                "theme_font": "lora",
                "theme_font_scale": 1.1,
                "theme_text_color": "#112233",
                "wallpaper_text_color": "#445566",
                "swipe_app": "mail/Main#0",
                "swipe_down_app": "chat/Main#10",
                "swipe_up_app": "mail/Main#0",
                "daily_update_check": false
              },
              "homeLayout": {
                "layoutVersion": 1,
                "items": [
                  {"type": "app", "app": "mail/Main#0"},
                  {"type": "folder", "id": "f1", "name": "Work", "apps": ["chat/Main#10"]},
                  {"type": "widget", "id": 1, "provider": "clock/Digital#0", "heightDp": 120},
                  {"type": "later", "x": [1, {"y": null}]}
                ]
              },
              "themes": [${Json.encodeToString(ink)}, ${Json.encodeToString(paper)}]
            }
        """
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(phone.backup.export()))
    }

    @Test
    fun aNewPhoneExportsADocumentThatRestores() = backupTest {
        val phone = Phone(this, "phone")

        assertEquals(document(), phone.backup.export())
        assertEquals(0, phone.backup.restore(document()))
    }

    @Test
    fun settingsAndHomeAreReplacedAndOtherThemesStay() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }
        val newInk = """{"id": "ink", "name": "New ink"}"""

        phone.backup.restore(
            document(
                prefs = """{"theme_id":"paper"}""",
                layout = """{"layoutVersion":1,"items":[{"type":"app","app":"chat/Main#10"}]}""",
                themes = "[${Json.encodeToString(newInk)}]",
            ),
        )

        assertEquals(setOf("theme_id", "home_layout"), phone.stored().keys)
        assertEquals("paper", phone.stored()["theme_id"])
        assertEquals(HomeLayout(listOf(AppItem(chat))), phone.home.layout.first())
        assertEquals(mapOf("ink.json" to newInk, "paper.json" to paper), phone.themeTexts())
        assertEquals("New ink", phone.registry.themes.value.single { it.id == "ink" }.name)
    }

    @Test
    fun theBackgroundIsRestoredAndGoesBackToTheDefaultWithoutOne() = backupTest {
        val background = stringPreferencesKey("background")
        val old = Phone(this, "old").apply { data.edit { it[background] = "theme" } }
        val new = Phone(this, "new")

        new.backup.restore(old.backup.export())
        assertEquals("theme", new.stored()["background"])

        new.backup.restore(document())
        assertEquals(null, new.stored()["background"])
    }

    @Test
    fun onlyWidgetsOfThisPhoneAreKeptAndDroppedOnesAreFreed() = backupTest {
        val phone = Phone(this, "phone")
        val calendar = AppKey("calendar", "Month", 0)
        val kept = phone.addWidget(clock)
        val other = phone.addWidget(calendar)
        val dropped = phone.addWidget(calendar)
        phone.home.edit {
            HomeLayout(listOf(kept, other, dropped).map { WidgetItem(it, phone.host.provider(it).toString(), 80) })
        }

        val items = listOf(kept to clock, other to clock, 99 to clock)
            .joinToString { (id, app) -> """{"type":"widget","id":$id,"provider":"$app","heightDp":999999}""" }
        val leftOut = phone.backup.restore(document(layout = """{"layoutVersion":1,"items":[$items]}"""))

        assertEquals(2, leftOut)
        assertEquals(HomeLayout(listOf(WidgetItem(kept, clock.toString(), 600))), phone.home.layout.first())
        assertEquals(listOf(other, dropped), phone.host.deleted)
        assertEquals(setOf(kept), phone.host.live)
    }

    @Test
    fun aFailingWidgetServiceRefusesTheRestoreOrKeepsTheId() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }
        phone.host.isDown = true

        val widget = """{"type":"widget","id":1,"provider":"$clock","heightDp":80}"""
        phone.assertRefused(
            document(layout = """{"layoutVersion":1,"items":[$widget]}"""),
            "cannot look up the widgets: system server is down",
        )

        assertEquals(0, phone.backup.restore(document(themes = "[${Json.encodeToString(ink)}]")))
        assertEquals(HomeLayout(), phone.home.layout.first())
    }

    @Test
    fun aDocumentThatIsNotABackupIsRefused() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }

        phone.assertRefused("{oops", "not a backup: not JSON")
        phone.assertRefused("[1]", "not a backup of this app")
        phone.assertRefused(ink, "not a backup of this app")
        phone.assertRefused(document(app = "\"other\""), "not a backup of this app")
        phone.assertRefused(document(version = "2"), "backupVersion 2 is newer than 1, the newest this app reads")
        phone.assertRefused(document(version = "\"1\""), "backupVersion: \"1\" is not a whole number from 1")
        phone.assertRefused(document(version = "0"), "backupVersion: 0 is not a whole number from 1")
        phone.assertRefused(document(prefs = "[]"), "prefs is not an object")
        phone.assertRefused(document(themes = "{}"), "themes is not a list")
        phone.assertRefused("[".repeat(200_000), "not a backup: not JSON")
        val deep = "[".repeat(150) + "]".repeat(150)
        phone.assertRefused(document(layout = """{"layoutVersion":1,"items":[$deep]}"""), "not a backup: nested too deeply")
    }

    @Test
    fun aBadLayoutIsRefused() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }

        phone.assertRefused(document(layout = "3"), "homeLayout is not a home layout")
        phone.assertRefused(document(layout = """{"layoutVersion":1}"""), "homeLayout is not a home layout")
        phone.assertRefused(
            document(layout = """{"layoutVersion":2,"items":[]}"""),
            "homeLayout is from a newer version of this app",
        )
    }

    @Test
    fun aBadSettingIsRefused() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }

        for ((name, value) in listOf(
            "hidden_apps" to "\"mail/Main#0\"",
            "hidden_apps" to "[\"mail\"]",
            "hidden_apps" to "[1]",
            "rename:mail" to "\"Post\"",
            "rename:mail/Main#0" to "\" \"",
            "rename:mail/Main#0" to "5",
            "theme_id" to "7",
            "theme_font_scale" to "2.5",
            "theme_font_scale" to "\"1\"",
            "theme_font_scale" to "null",
            "theme_text_color" to "\"red\"",
            "background" to "\"photo\"",
            "background" to "1",
            "swipe_app" to "\"mail\"",
            "swipe_app" to "1",
            "swipe_down_app" to "\"mail\"",
            "swipe_up_app" to "1",
            "theme_font" to "\" \"",
            "theme_font" to "1",
            "wallpaper_text_color" to "\"blue\"",
            "daily_update_check" to "\"false\"",
        )) {
            phone.assertRefused(document(prefs = """{"theme_id":"paper","$name":$value}"""), "prefs: $name has a bad value")
        }
    }

    @Test
    fun theAlignmentInAnOldBackupIsLeftOut() = backupTest {
        val phone = Phone(this, "phone")

        for (value in listOf("\"end\"", "\"left\"", "1", "null")) {
            phone.backup.restore(document(prefs = """{"theme_alignment":$value,"swipe_app":"mail/Main#0"}"""))

            assertEquals(mail, phone.prefs.swipeApp(Swipe.RIGHT).first())
            assertFalse("theme_alignment" in phone.stored())
        }
    }

    @Test
    fun whatTheLastUpdateCheckFoundStaysOnThePhone() = backupTest {
        val phone = Phone(this, "phone")
        phone.prefs.claimDailyCheck(5)
        phone.prefs.setFoundUpdate("0.1.2")

        assertEquals(document(), phone.backup.export())
        phone.backup.restore(document())

        assertEquals("0.1.2", phone.prefs.foundUpdate.first())
        assertEquals(false, phone.prefs.claimDailyCheck(6))
    }

    @Test
    fun aSettingOfALaterVersionIsIgnored() = backupTest {
        val phone = Phone(this, "phone")

        phone.backup.restore(document(prefs = """{"later":1,"home_layout_broken":"x","home_layout":"y"}"""))

        assertEquals(emptySet<String>(), phone.stored().keys - "home_layout")
        assertEquals(HomeLayout(), phone.home.layout.first())
    }

    @Test
    fun aFontOfALaterVersionShowsTheThemesOwn() = backupTest {
        val phone = Phone(this, "phone")

        phone.backup.restore(document(prefs = """{"theme_font":"wingdings"}"""))

        assertEquals(null, phone.prefs.theme.first().font)
        assertEquals("sans", phone.registry.active.value.font.family)
    }

    @Test
    fun aRefusedThemeRefusesTheWholeBackup() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }
        val good = Json.encodeToString("""{"id": "new", "name": "New"}""")

        phone.assertRefused(
            document(themes = "[$good, ${Json.encodeToString("""{"id": "../x"}""")}]"),
            "theme 2: id: \"../x\" is not 1 to 64 letters, digits, - or _, starting with a letter or digit",
        )
        phone.assertRefused(document(themes = "[$good, {}]"), "theme 2 is not a text")
    }

    @Test
    fun aStoredNewerLayoutIsNotReplacedOrExported() = backupTest {
        val phone = Phone(this, "phone")
        phone.data.edit { it[LAYOUT] = """{"layoutVersion":2,"items":[]}""" }
        val theme = Json.encodeToString(ink)

        phone.assertRefused(
            document(prefs = """{"theme_id":"ink"}""", themes = "[$theme]"),
            "the home screen of this phone is from a newer version of this app",
        )
        val refusal = runCatching { phone.backup.export() }.exceptionOrNull()
        assertTrue("$refusal", refusal is RefusedFileException)
    }

    @Test
    fun aStoredBrokenLayoutIsKeptAside() = backupTest {
        val phone = Phone(this, "phone")
        phone.data.edit { it[LAYOUT] = "{oops" }

        phone.backup.restore(document(layout = """{"layoutVersion":1,"items":[{"type":"app","app":"mail/Main#0"}]}"""))

        assertEquals("{oops", phone.stored()["home_layout_broken"])
        assertEquals(HomeLayout(listOf(AppItem(mail))), phone.home.layout.first())
    }

    @Test
    fun themesThatCannotBeSavedChangeNothing() = backupTest {
        val phone = Phone(this, "phone")
        phone.prefs.setThemeId("minimal")
        phone.themes.writeText("a file where the folder should be")
        val before = phone.stored()

        val refusal = runCatching {
            phone.backup.restore(document(themes = "[${Json.encodeToString(ink)}]"))
        }.exceptionOrNull()

        assertTrue("$refusal", refusal is RefusedFileException)
        assertEquals(before, phone.stored())
    }

    @Test
    fun aThemeFileThatCannotBeReplacedChangesNothing() = backupTest {
        val phone = Phone(this, "phone").apply { fill() }
        val blocked = phone.themes.resolve("new.json/inside").apply { mkdirs() }
        val before = phone.stored()
        val newPaper = """{"id": "paper", "name": "New paper"}"""
        val first = """{"id": "first", "name": "First"}"""
        val new = """{"id": "new", "name": "New"}"""

        val refusal = runCatching {
            phone.backup.restore(document(themes = Json.encodeToString(listOf(newPaper, first, new))))
        }.exceptionOrNull()

        assertTrue("$refusal", refusal is RefusedFileException)
        assertEquals(before, phone.stored())
        assertEquals(emptyList<Int>(), phone.host.deleted)
        assertTrue(blocked.isDirectory)
        assertEquals(setOf("ink.json", "paper.json", "new.json"), phone.themes.list().orEmpty().toSet())
        assertEquals(paper, phone.themes.resolve("paper.json").readText())
    }

    @Test
    fun aSetupTooLargeToRestoreIsNotExported() = backupTest {
        val phone = Phone(this, "phone")
        val long = "x".repeat(60_000)
        repeat(75) { phone.library.import(buildJsonObject { put("id", "t$it"); put("later", long) }.toString()) }

        val refusal = runCatching { phone.backup.export() }.exceptionOrNull()

        assertEquals("larger than 4096 KB", refusal?.message)
    }
}
