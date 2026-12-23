@file:OptIn(ExperimentalSerializationApi::class)

package dev.milo.minimal.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeFilesTest {
    private val schema = Json.parseToJsonElement(File("../docs/theme-schema.json").readText()).jsonObject

    @Test
    fun minimalJsonInTheApkIsTheBuiltInTheme() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val text = context.assets.open("themes/minimal.json").bufferedReader().use { it.readText() }

        assertEquals(ParsedTheme.Valid(MinimalTheme.BuiltIn), ThemeParser.parse(text))
    }

    @Test
    fun schemaHasTheFieldsAndChoicesOfTheModel() {
        assertSameShape("theme", MinimalTheme.serializer().descriptor, schema)
    }

    @Test
    fun schemaRequiresOnlyTheId() {
        assertEquals(listOf("id"), schema.getValue("required").jsonArray.map { it.jsonPrimitive.content })
    }

    private fun assertSameShape(path: String, model: SerialDescriptor, schema: JsonObject) {
        when (model.kind) {
            StructureKind.CLASS -> {
                val properties = schema.getValue("properties").jsonObject
                assertEquals(path, model.elementNames.toSet(), properties.keys)
                model.elementNames.zip(model.elementDescriptors).forEach { (name, descriptor) ->
                    assertSameShape("$path.$name", descriptor, properties.getValue(name).jsonObject)
                }
            }
            SerialKind.ENUM -> assertEquals(
                path,
                model.elementNames.toList(),
                schema.getValue("enum").jsonArray.filter { it != JsonNull }.map { it.jsonPrimitive.content },
            )
            else -> Unit
        }
    }
}
