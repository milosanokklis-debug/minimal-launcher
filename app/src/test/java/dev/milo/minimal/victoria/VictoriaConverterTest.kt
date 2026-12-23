package dev.milo.minimal.victoria

import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.ThemeIcons
import dev.milo.minimal.theme.ThemeSpacing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val BASE = MinimalTheme.BuiltIn
private const val EMPTY = """{"format":1,"app":"Victoria Launcher","values":{}}"""
private val LOOK_KEYS = setOf(
    "text_color_mode", "text_color_custom", "dim_color", "font", "show_app_icons", "show_favorite_icons",
    "label_size_sp", "item_spacing_dp", "side_padding_dp",
)

class VictoriaConverterTest {
    private val sample = checkNotNull(javaClass.getResource("/victoria/sample-export.json")).readText()

    private fun converted(export: String, theme: MinimalTheme = BASE) =
        convertVictoriaExport(export, theme) as VictoriaResult.Converted

    private fun parse(text: String) = Json.parseToJsonElement(text).jsonObject

    private fun values(export: String, theme: MinimalTheme) = parse(converted(export, theme).text)["values"]!!.jsonObject

    private fun JsonObject.value(key: String) = getValue(key).jsonObject.getValue("value").jsonPrimitive

    private fun JsonObject.type(key: String) = getValue(key).jsonObject.getValue("type").jsonPrimitive.content

    private fun colored(text: String, background: String) =
        BASE.copy(colors = BASE.colors.copy(text = text, background = background))

    private fun sized(labelSp: Float, rowDp: Float, edgeDp: Float) =
        BASE.copy(font = BASE.font.copy(labelSp = labelSp), spacing = ThemeSpacing(edgeDp, rowDp))

    @Test
    fun everythingButTheLookKeysStaysAsItWas() {
        val before = parse(sample)
        val after = parse(converted(sample).text)

        assertEquals(before - "values", after - "values")
        assertEquals(before.keys.toList(), after.keys.toList())
        val old = before["values"]!!.jsonObject
        val new = after["values"]!!.jsonObject
        assertEquals(old.keys + LOOK_KEYS, new.keys)
        assertEquals(old.keys.toList(), new.keys.take(old.size))
        // JsonElement equality compares a number's literal text, so 1.0 is not 1.
        (old.keys - LOOK_KEYS).forEach { assertEquals(it, old[it], new[it]) }
        assertTrue(converted(sample).text.contains("9007199254740993"))
    }

    @Test
    fun theLookKeysTakeTheThemesValues() {
        val theme = colored("#102030", "#80FAF7F0").copy(icons = ThemeIcons.NONE)
        for (export in listOf(sample, EMPTY)) {
            val values = values(export, theme)

            assertEquals(JsonPrimitive("CUSTOM"), values.value("text_color_mode"))
            assertEquals(JsonPrimitive(0xFF102030.toInt()), values.value("text_color_custom"))
            assertEquals(JsonPrimitive(0xFFFAF7F0.toInt()), values.value("dim_color"))
            assertEquals(JsonPrimitive("SANS_SERIF"), values.value("font"))
            assertEquals(JsonPrimitive(false), values.value("show_app_icons"))
            assertEquals(JsonPrimitive(false), values.value("show_favorite_icons"))
            assertEquals(JsonPrimitive(20), values.value("label_size_sp"))
            assertEquals(JsonPrimitive(12), values.value("item_spacing_dp"))
            assertEquals(JsonPrimitive(24), values.value("side_padding_dp"))
            assertEquals(
                listOf("string", "int", "int", "string", "boolean", "boolean", "int", "int", "int"),
                LOOK_KEYS.map { values.type(it) },
            )
        }
        assertFalse("icon_size_dp" in values(EMPTY, theme))
    }

    @Test
    fun theTextColorKeepsItsAlpha() {
        val values = values(EMPTY, colored("#80102030", "#000000"))

        assertEquals(JsonPrimitive(0x80102030.toInt()), values.value("text_color_custom"))
    }

    @Test
    fun monoAndOriginalIconsAreShown() {
        for (icons in listOf(ThemeIcons.MONO, ThemeIcons.ORIGINAL)) {
            val values = values(EMPTY, BASE.copy(icons = icons))

            assertEquals(JsonPrimitive(true), values.value("show_app_icons"))
            assertEquals(JsonPrimitive(true), values.value("show_favorite_icons"))
        }
    }

    @Test
    fun theFontFamilyIsMapped() {
        val expected = mapOf(
            "sans" to "SANS_SERIF", "serif" to "SERIF", "mono" to "MONOSPACE",
            "condensed" to "SANS_SERIF", "comic" to "SANS_SERIF",
        )
        expected.forEach { (family, font) ->
            val values = values(EMPTY, BASE.copy(font = BASE.font.copy(family = family)))

            assertEquals(family, JsonPrimitive(font), values.value("font"))
        }
    }

    @Test
    fun sizesAreRoundedAndKeptInVictoriasRange() {
        fun sizes(theme: MinimalTheme) = values(EMPTY, theme).let { values ->
            listOf("label_size_sp", "item_spacing_dp", "side_padding_dp").map { values.value(it).content }
        }

        assertEquals(listOf("17", "13", "0"), sizes(sized(16.6f, 12.5f, 0f)))
        assertEquals(listOf("10", "40", "64"), sizes(sized(2f, 99f, 200f)))
        assertEquals(listOf("28", "0", "64"), sizes(sized(50f, 0f, 64f)))
    }

    @Test
    fun whatVictoriaCannotTakeIsListed() {
        val always = listOf(
            NotTaken.BACKGROUND, NotTaken.DIM_TEXT, NotTaken.ACCENT, NotTaken.DIVIDER, NotTaken.FONT_WEIGHT,
            NotTaken.HEADER_SIZE, NotTaken.CLOCK_SIZE, NotTaken.DATE_SIZE, NotTaken.CLOCK_STYLE, NotTaken.ALIGNMENT,
        )
        assertEquals(always, converted(EMPTY).notTaken)

        val odd = sized(50f, 12f, 24f).copy(icons = ThemeIcons.MONO)
        val all = converted(EMPTY, odd.copy(font = odd.font.copy(family = "condensed"))).notTaken
        assertEquals(always + listOf(NotTaken.FONT_FAMILY, NotTaken.MONO_ICONS, NotTaken.SIZE_CLAMPED), all)
    }

    @Test
    fun aByteOrderMarkIsAccepted() {
        assertEquals(converted(EMPTY).text, converted("\uFEFF$EMPTY").text)
    }

    @Test
    fun aFileThatIsNotAVictoriaExportIsRefused() {
        val app = """"app":"Victoria Launcher""""
        val refused = mapOf(
            "hello" to "not a JSON object",
            "{" to "not JSON",
            "[".repeat(100_000) to "not JSON",
            "[1]" to "not a JSON object",
            """{$app,"values":{}}""" to "format",
            """{"format":2,$app,"values":{}}""" to "format",
            """{"format":"1",$app,"values":{}}""" to "format",
            """{"format":1,"values":{}}""" to "app",
            """{"format":1,"app":"Minimal","values":{}}""" to "app",
            """{"format":1,$app}""" to "values",
            """{"format":1,$app,"values":[]}""" to "values",
            """{"format":1,$app,"values":{"x":{"type":"int","value":abc}}}""" to "not JSON",
            "{\"format\":1,$app,\"values\":{},\"x\":" + "{\"a\":".repeat(100_000) + "1" + "}".repeat(100_001) to
                "not JSON",
        )
        refused.forEach { (export, reason) ->
            val result = convertVictoriaExport(export, BASE)

            assertTrue(export.take(80), result is VictoriaResult.Refused && reason in result.reason)
        }
    }
}
