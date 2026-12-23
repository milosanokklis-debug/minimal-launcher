package dev.milo.minimal.victoria

import dev.milo.minimal.theme.MinimalTheme
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertTrue
import org.junit.Test

class VictoriaDocTest {
    @Test
    fun theDocNamesEveryKeyTheConverterWritesAndTheCheckedVersion() {
        val empty = """{"format":1,"app":"Victoria Launcher","values":{}}"""
        val written = convertVictoriaExport(empty, MinimalTheme.BuiltIn) as VictoriaResult.Converted
        val keys = Json.parseToJsonElement(written.text).jsonObject.getValue("values").jsonObject.keys

        val doc = File("../docs/victoria.md").readText()

        keys.forEach { assertTrue("$it is not in docs/victoria.md", "`$it`" in doc) }
        assertTrue("0.99.11" in doc)
    }
}
