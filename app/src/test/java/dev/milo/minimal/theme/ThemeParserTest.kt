package dev.milo.minimal.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeParserTest {
    private fun valid(text: String): MinimalTheme = when (val result = ThemeParser.parse(text)) {
        is ParsedTheme.Valid -> result.theme
        is ParsedTheme.Refused -> throw AssertionError("refused: ${result.reason}")
    }

    private fun reason(text: String): String = when (val result = ThemeParser.parse(text)) {
        is ParsedTheme.Valid -> throw AssertionError("accepted: $text")
        is ParsedTheme.Refused -> result.reason
    }

    private fun assertRefused(fields: String, reason: String) = assertEquals(reason, reason("""{"id": "a", $fields}"""))

    @Test
    fun validFileSetsEveryField() {
        val theme = valid(
            """
            {
              "schemaVersion": 1, "id": "Paper_2-a", "name": "Paper",
              "colors": {
                "background": "#80FAFAF5", "text": "#111111", "dimText": "#666666",
                "accent": "#aa3300", "divider": "#DDDDDD"
              },
              "backgroundMode": "wallpaper",
              "backdrop": "aquatic",
              "font": {
                "family": "serif", "weight": "bold",
                "labelSp": 18.5, "headerSp": 22, "clockSp": 72, "dateSp": 16
              },
              "clock": {"style": "words"},
              "icons": "mono", "alignment": "end",
              "spacing": {"edgeDp": 0, "rowDp": 8}
            }
            """,
        )

        assertEquals(
            MinimalTheme(
                schemaVersion = 1,
                id = "Paper_2-a",
                name = "Paper",
                colors = ThemeColors("#80FAFAF5", "#111111", "#666666", "#aa3300", "#DDDDDD"),
                backgroundMode = BackgroundMode.WALLPAPER,
                backdrop = ThemeBackdrop.AQUATIC,
                font = ThemeFont("serif", ThemeWeight.BOLD, labelSp = 18.5f, headerSp = 22f, clockSp = 72f, dateSp = 16f),
                clock = ThemeClock("words"),
                icons = ThemeIcons.MONO,
                alignment = ThemeAlignment.END,
                spacing = ThemeSpacing(edgeDp = 0f, rowDp = 8f),
            ),
            theme,
        )
    }

    @Test
    fun partialFileFallsBackFieldByField() {
        val base = MinimalTheme.BuiltIn

        assertEquals(
            base.copy(id = "a", name = "a", colors = base.colors.copy(accent = "#FF0000")),
            valid("""{"id": "a", "colors": {"accent": "#FF0000"}}"""),
        )
    }

    @Test
    fun nullCountsAsMissing() {
        assertEquals(
            MinimalTheme.BuiltIn.copy(id = "a", name = "a"),
            valid("""{"schemaVersion": null, "id": "a", "name": null, "colors": null, "font": {"labelSp": null}}"""),
        )
        assertEquals("id is missing", reason("""{"id": null}"""))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        assertEquals(
            MinimalTheme.BuiltIn.copy(id = "a", name = "a"),
            valid("""{"id": "a", "sparkles": true, "colors": {"glow": 3}}"""),
        )
    }

    @Test
    fun byteOrderMarkIsStripped() {
        assertEquals("a", valid("\uFEFF{\"id\": \"a\"}").id)
    }

    @Test
    fun brokenJsonIsRefused() {
        for (text in listOf("", "{", "{\"id\": \"a\"", "{\"id\": \"a\"} x", "<theme/>\n<more/>")) {
            val reason = reason(text)
            assertTrue(reason, reason.startsWith("not JSON: "))
            assertTrue(reason, reason.lines().size == 1)
        }
        assertEquals("not a JSON object", reason("[]"))
        assertEquals("not a JSON object", reason("\"minimal\""))
    }

    @Test
    fun hugeOrDeeplyNestedFilesAreRefused() {
        assertEquals("larger than 64 KB", reason("""{"id": "a", "x": "${"é".repeat(32 * 1024)}"}"""))
        assertEquals("not JSON: nested too deeply", reason("[".repeat(60_000)))
    }

    @Test
    fun newerSchemaVersionIsRefusedBeforeAnythingElse() {
        val reason = "schemaVersion 2 is newer than 1, the newest this app reads"

        assertEquals(reason, reason("""{"schemaVersion": 2, "id": "a"}"""))
        assertEquals(reason, reason("""{"schemaVersion": 2, "colors": {"text": 1}}"""))
        assertEquals(
            "schemaVersion 99999999999 is newer than 1, the newest this app reads",
            reason("""{"schemaVersion": 99999999999}"""),
        )
    }

    @Test
    fun wrongSchemaVersionIsRefused() {
        assertRefused(""""schemaVersion": "1"""", "schemaVersion: \"1\" is not a whole number from 1")
        assertRefused(""""schemaVersion": 1.5""", "schemaVersion: 1.5 is not a whole number from 1")
        assertRefused(""""schemaVersion": 0""", "schemaVersion: 0 is not a whole number from 1")
        assertRefused(""""schemaVersion": {}""", "schemaVersion: an object is not a whole number from 1")
    }

    @Test
    fun idIsRequiredAndSafeAsAFileName() {
        val allowed = "is not 1 to 64 letters, digits, - or _, starting with a letter or digit"

        assertEquals("id is missing", reason("{}"))
        assertEquals("id: 7 $allowed", reason("""{"id": 7}"""))
        for (id in listOf("", "../a", "-a", "a b", "a.b", "é", "a\\n")) {
            assertEquals("id: \"$id\" $allowed", reason("""{"id": "$id"}"""))
        }
        assertEquals("a".repeat(64), valid("""{"id": "${"a".repeat(64)}"}""").id)
        assertTrue(reason("""{"id": "${"a".repeat(65)}"}""").endsWith(allowed))
    }

    @Test
    fun badColorIsRefused() {
        for (field in listOf("background", "text", "dimText", "accent", "divider")) {
            assertRefused(
                """"colors": {"$field": "#12"}""",
                "colors.$field: \"#12\" is not #RRGGBB or #AARRGGBB",
            )
        }
        for (color in listOf("\"red\"", "\"FFFFFF\"", "\"#GGGGGG\"", "\"#FFFFFFF\"", "0")) {
            assertRefused(""""colors": {"text": $color}""", "colors.text: $color is not #RRGGBB or #AARRGGBB")
        }
    }

    @Test
    fun unknownChoiceIsRefused() {
        assertRefused(""""backgroundMode": "blur"""", "backgroundMode: \"blur\" is not one of solid, wallpaper")
        assertRefused(
            """"font": {"weight": "Light"}""",
            "font.weight: \"Light\" is not one of thin, light, normal, medium, bold",
        )
        assertRefused(""""icons": true""", "icons: true is not one of none, mono, original")
        assertRefused(""""alignment": "left"""", "alignment: \"left\" is not one of start, center, end")
    }

    @Test
    fun wrongNumberIsRefused() {
        for (field in listOf("labelSp", "headerSp", "clockSp", "dateSp")) {
            for (value in listOf("0", "-1", "\"20\"", "true", "1e99", "20f", "NaN")) {
                assertRefused(""""font": {"$field": $value}""", "font.$field: $value is not a number above 0")
            }
        }
        for (field in listOf("edgeDp", "rowDp")) {
            for (value in listOf("-1", "\"8\"", "[8]")) {
                val shown = if (value == "[8]") "a list" else value
                assertRefused(""""spacing": {"$field": $value}""", "spacing.$field: $shown is not a number, 0 or more")
            }
        }
    }

    @Test
    fun wrongTextOrObjectIsRefused() {
        assertRefused(""""name": """"", "name: \"\" is not a non-empty text")
        assertRefused(""""font": {"family": 1}""", "font.family: 1 is not a non-empty text")
        assertRefused(""""clock": {"style": " "}""", "clock.style: \" \" is not a non-empty text")
        assertRefused(""""colors": "#FFFFFF"""", "colors: \"#FFFFFF\" is not an object")
    }

    @Test
    fun unknownFamilyAndClockStyleAreKept() {
        val theme = valid("""{"id": "a", "font": {"family": "comic"}, "clock": {"style": "binary"}}""")

        assertEquals("comic", theme.font.family)
        assertEquals("binary", theme.clock.style)
    }

    @Test
    fun aLongWrongValueIsShortened() {
        assertTrue(reason("""{"id": "a", "icons": "${"x".repeat(5_000)}"}""").length < 120)
    }
}
