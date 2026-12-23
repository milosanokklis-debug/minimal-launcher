@file:OptIn(ExperimentalSerializationApi::class)

package dev.milo.minimal.theme

import java.io.File
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThemeFolderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val themes = File("../themes")

    @Test
    fun everyFileInThemesLoads() {
        assertTrue("minimal.json is not in $themes", FolderThemeSource(themes).files().any { it.name == "minimal.json" })

        val problems = themeFolderProblems(themes)

        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun paperIsBlackSerifOnOffWhite() {
        val paper = theme("paper")

        assertEquals("Paper", paper.name)
        assertEquals(BackgroundMode.SOLID, paper.backgroundMode)
        assertEquals("#FAF7F0", paper.colors.background)
        assertEquals("#000000", paper.colors.text)
        assertEquals("serif", paper.font.family)
    }

    @Test
    fun inkIsDarkMonoWithGrayAccents() {
        val ink = theme("ink")

        assertEquals("Ink", ink.name)
        assertEquals(BackgroundMode.SOLID, ink.backgroundMode)
        assertEquals("#0E0E10", ink.colors.background)
        assertEquals("mono", ink.font.family)
        assertEquals("#808080", ink.colors.accent)
        assertEquals("#6E6E6E", ink.colors.dimText)
    }

    @Test
    fun guideStarterIsTheMinimalThemeWithItsOwnId() {
        val starter = guide().substringAfter("```json\n", "").substringBefore("```")

        assertEquals(
            ParsedTheme.Valid(MinimalTheme.BuiltIn.copy(id = "my-theme", name = "My theme")),
            ThemeParser.parse(starter),
        )
    }

    @Test
    fun guideCoversEveryField() {
        val guide = guide()

        assertEquals(emptyList<String>(), fields(MinimalTheme.serializer().descriptor).filterNot { "`$it`" in guide })
    }

    private fun guide(): String {
        val file = File("../docs/themes.md")
        assertTrue("$file is missing", file.isFile)
        return file.readText()
    }

    private fun fields(model: SerialDescriptor, path: String = ""): List<String> =
        model.elementNames.zip(model.elementDescriptors).flatMap { (name, field) ->
            if (field.kind == StructureKind.CLASS) fields(field, "$path$name.") else listOf(path + name)
        }

    private fun theme(id: String): MinimalTheme {
        val file = FolderThemeSource(themes).files().find { it.name == "$id.json" }
        assertNotNull("$id.json is not in $themes", file)
        return (file!!.parse() as ParsedTheme.Valid).theme
    }

    @Test
    fun brokenThemesAreNamedWithTheirReason() {
        val problems = themeFolderProblems(File("src/test/resources/broken-themes"))

        val shown = problems.joinToString("\n")
        assertEquals(shown, 2, problems.size)
        assertTrue(shown, problems[0].startsWith("bad-color.json: colors.text"))
        assertTrue(shown, problems[1].startsWith("not-json.json: not JSON"))
    }

    @Test
    fun twoFilesWithOneIdAreBothNamed() {
        folder.newFile("one.json").writeText("""{ "id": "twin" }""")
        folder.newFile("two.json").writeText("""{ "id": "twin" }""")

        assertEquals(listOf("one.json, two.json: same id twin"), themeFolderProblems(folder.root))
    }

    @Test
    fun missingOrEmptyFolderFails() {
        val missing = folder.root.resolve("nowhere")

        assertEquals(listOf("$missing: no theme files"), themeFolderProblems(missing))
        assertEquals(listOf("${folder.root}: no theme files"), themeFolderProblems(folder.root))
    }
}
