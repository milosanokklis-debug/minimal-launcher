package dev.milo.minimal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class ManifestQueriesTest {
    /** PackageManager does not report `<queries>`, so this reads the source manifest. */
    @Test
    fun launchableAppsAreVisibleToTheLauncher() {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml"))
        val queries = manifest.getElementsByTagName("queries").item(0) as Element?
        val names = listOf("action", "category").map {
            (queries?.getElementsByTagName(it)?.item(0) as Element?)?.getAttribute("android:name")
        }

        assertEquals(listOf("android.intent.action.MAIN", "android.intent.category.LAUNCHER"), names)
    }
}
