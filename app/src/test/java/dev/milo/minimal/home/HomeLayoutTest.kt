package dev.milo.minimal.home

import dev.milo.minimal.apps.AppEntry
import dev.milo.minimal.apps.AppKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    private val mail = AppKey("mail", "Main", 0)
    private val notes = AppKey("notes", "Main", 0)
    private val chat = AppKey("chat", "Main", 10)
    private val work = FolderItem("f1", "Work", listOf(notes, chat))
    private val clock = WidgetItem(7, "clock/Provider", 120)
    private val document = """
        {"layoutVersion":1,"items":[
          {"type":"app","app":"mail/Main#0"},
          {"type":"stack","cards":[1,2]},
          {"type":"folder","id":"f1","name":"Work","apps":["notes/Main#0","chat/Main#10"]},
          {"type":"widget","id":7,"provider":"clock/Provider","heightDp":120},
          {"type":"app","app":"not a key"}
        ]}
    """

    private fun itemsOf(text: String) = Json.parseToJsonElement(text).jsonObject.getValue("items").jsonArray

    private fun layoutOf(vararg items: HomeItem) = HomeLayout(items.toList())

    private fun entry(key: AppKey, hidden: Boolean = false) = AppEntry(key, key.packageName, null, hidden, false)

    @Test
    fun aDocumentSurvivesARoundTrip() {
        val stored = parseHomeLayout(document)

        assertEquals(StoredLayout.State.READABLE, stored.state)
        assertEquals(Json.parseToJsonElement(document), Json.parseToJsonElement(stored.layout.encode()))
    }

    @Test
    fun knownItemsAreRead() {
        val items = parseHomeLayout(document).layout.items

        assertEquals(listOf(AppItem(mail), work, clock), items.filterIsInstance<KnownItem>())
        assertEquals(listOf(1, 4), items.indices.filter { items[it] is UnknownItem })
    }

    @Test
    fun itemsItCannotReadStayUnchangedInPlaceAfterEdits() {
        val edited = parseHomeLayout(document).layout
            .move(AppItem(mail), clock)
            .addToFolder("f1", mail)
            .remove(clock)

        val before = itemsOf(document)
        val after = itemsOf(edited.encode())
        assertEquals(listOf(before[1], before[4]), listOf(after[1], after[3]))
        assertEquals(listOf(work.copy(apps = listOf(notes, chat, mail)), AppItem(mail)), edited.items.filterIsInstance<KnownItem>())
    }

    @Test
    fun aKnownTypeWithBadFieldsIsKeptAsItIs() {
        val bad = listOf(
            """{"type":"folder","id":"f"}""",
            """{"type":"folder","id":"f","name":"F","apps":["nope"]}""",
            """{"type":"widget","id":"x","provider":"p","heightDp":1}""",
            """{"app":"mail/Main#0"}""",
            """"text"""",
        )

        bad.forEach {
            val text = """{"layoutVersion":1,"items":[$it]}"""
            val layout = parseHomeLayout(text).layout
            assertTrue(it, layout.items.single() is UnknownItem)
            assertEquals(Json.parseToJsonElement(text), Json.parseToJsonElement(layout.encode()))
        }
    }

    @Test
    fun aNewerDocumentReadsAsEmpty() {
        assertEquals(
            StoredLayout(HomeLayout(), StoredLayout.State.NEWER),
            parseHomeLayout("""{"layoutVersion":2,"items":[{"type":"app","app":"mail/Main#0"}]}"""),
        )
    }

    @Test
    fun whatIsNotALayoutDocumentReadsAsEmptyAndBroken() {
        listOf("", "{oops", "[]", "{}", """{"layoutVersion":1}""", """{"layoutVersion":1,"items":3}""").forEach {
            assertEquals(it, StoredLayout(HomeLayout(), StoredLayout.State.BROKEN), parseHomeLayout(it))
        }
    }

    @Test
    fun nothingStoredIsAnEmptyLayout() {
        assertEquals(StoredLayout(HomeLayout(), StoredLayout.State.READABLE), parseHomeLayout(null))
    }

    @Test
    fun aFavoriteIsATopLevelApp() {
        val layout = layoutOf(work)
        assertFalse(layout.isFavorite(notes))

        val added = layout.toggleFavorite(notes)
        assertEquals(layoutOf(work, AppItem(notes)), added)
        assertTrue(added.isFavorite(notes))

        assertEquals(layout, added.toggleFavorite(notes))
    }

    @Test
    fun foldersAreCreatedRenamedAndDeleted() {
        val created = layoutOf(AppItem(mail)).createFolder("f2", "Fun")
        assertEquals(layoutOf(AppItem(mail), FolderItem("f2", "Fun", emptyList())), created)

        val renamed = created.renameFolder("f2", "Games")
        assertEquals(FolderItem("f2", "Games", emptyList()), renamed.items.last())

        assertEquals(layoutOf(AppItem(mail)), renamed.remove(renamed.items.last()))
    }

    @Test
    fun aFolderHoldsAnAppOnce() {
        val added = layoutOf(work).addToFolder("f1", mail)
        assertEquals(layoutOf(work.copy(apps = listOf(notes, chat, mail))), added)
        assertEquals(added, added.addToFolder("f1", mail))

        assertEquals(layoutOf(work), added.removeFromFolder("f1", mail))
    }

    @Test
    fun movingTakesThePlaceOfTheTarget() {
        val layout = layoutOf(AppItem(mail), work, clock)

        assertEquals(layoutOf(work, clock, AppItem(mail)), layout.move(AppItem(mail), clock))
        assertEquals(layoutOf(clock, AppItem(mail), work), layout.move(clock, AppItem(mail)))
        assertEquals(layout, layout.move(AppItem(notes), clock))
    }

    @Test
    fun appsMoveInsideTheirFolder() {
        val layout = layoutOf(work.copy(apps = listOf(mail, notes, chat)))

        assertEquals(layoutOf(work.copy(apps = listOf(notes, chat, mail))), layout.moveInFolder("f1", mail, chat))
        assertEquals(layoutOf(work.copy(apps = listOf(chat, mail, notes))), layout.moveInFolder("f1", chat, mail))
    }

    @Test
    fun removingDeletesOnlyThatItem() {
        assertEquals(layoutOf(work, clock), layoutOf(work, AppItem(mail), clock).remove(AppItem(mail)))
    }

    @Test
    fun aWidgetIsAddedAtTheEndAndResizedInBounds() {
        val added = layoutOf(work).addWidget(7, "clock/Provider", 120)
        assertEquals(layoutOf(work, clock), added)
        assertEquals(layoutOf(work, clock), layoutOf(clock.copy(provider = "old"), work).addWidget(7, "clock/Provider", 120))
        assertEquals(clock.copy(heightDp = 600), layoutOf().addWidget(7, "clock/Provider", 999).items.single())

        assertEquals(layoutOf(work, clock.copy(heightDp = 160)), added.resizeWidget(7, steps = 1))
        assertEquals(layoutOf(work, clock.copy(heightDp = 40)), added.resizeWidget(7, steps = -5))
        assertEquals(added, added.resizeWidget(8, steps = 1))
    }

    @Test
    fun uninstalledAppsArePrunedEverywhere() {
        val layout = layoutOf(AppItem(mail), AppItem(notes), work, clock)

        val pruned = layout.prune(listOf(entry(mail), entry(chat)))

        assertEquals(layoutOf(AppItem(mail), work.copy(apps = listOf(chat)), clock), pruned)
    }

    @Test
    fun anEmptyFolderStays() {
        val folder = FolderItem("f", "F", listOf(notes))

        assertEquals(layoutOf(folder.copy(apps = emptyList())), layoutOf(folder).prune(listOf(entry(mail))))
    }

    @Test
    fun nothingIsPrunedWithoutProof() {
        val layout = layoutOf(AppItem(mail), work)

        assertEquals("nothing loaded", layout, layout.prune(emptyList()))
        assertEquals("profile 10 absent", layout, layout.prune(listOf(entry(mail), entry(notes))))
        assertEquals(
            "hidden, or another activity of the package",
            layout,
            layout.prune(listOf(entry(mail, hidden = true), entry(notes.copy(className = "Other")), entry(chat))),
        )
    }
}
