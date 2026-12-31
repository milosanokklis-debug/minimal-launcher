package dev.milo.minimal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class ManifestQueriesTest {
    /** PackageManager does not report `<queries>`, so this reads the source manifest. */
    @Test
    fun launchableAppsAndOtherHomeAppsAreVisible() {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml"))
        val queries = manifest.getElementsByTagName("queries").item(0) as Element
        val (actions, categories) = listOf("action", "category").map { tag ->
            val found = queries.getElementsByTagName(tag)
            (0 until found.length).map { (found.item(it) as Element).getAttribute("android:name") }
        }

        assertEquals(List(2) { "android.intent.action.MAIN" }, actions)
        assertEquals(listOf("android.intent.category.LAUNCHER", "android.intent.category.HOME"), categories)
    }
}
