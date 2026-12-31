package dev.milo.minimal.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeaSceneTest {
    /** From a theme preview and a small phone to a tablet, both ways up. */
    private val sizes = listOf(70 to 13, 38 to 38, 50 to 56, 105 to 22, 150 to 80, 80 to 130)

    private fun letters(scene: SeaScene, ink: Ink) = scene.lines(ink).sumOf { line -> line.count { it != ' ' } }

    @Test
    fun everySizeIsFilledWithAscii() {
        for ((columns, rows) in sizes) {
            val scene = SeaScene(columns, rows)
            for (ink in Ink.entries) {
                assertEquals(rows, scene.lines(ink).size)
                assertTrue(scene.lines(ink).all { line -> line.length == columns && line.all { it in ' '..'~' } })
                assertTrue("$ink at $columns x $rows", letters(scene, ink) >= 3)
            }
            assertEquals("waves on top", columns, scene.lines(Ink.WAVES).first().trimEnd().length)
            assertEquals("sand at the bottom", columns, scene.lines(Ink.SAND).last().trimEnd().length)
        }
    }

    @Test
    fun noPlaceHasTwoLetters() {
        for ((columns, rows) in sizes) {
            val scene = SeaScene(columns, rows)
            for (row in 0 until rows) for (column in 0 until columns) {
                val inks = Ink.entries.filter { scene.lines(it)[row][column] != ' ' }
                assertTrue("$inks at $column, $row of $columns x $rows", inks.size <= 1)
            }
        }
    }

    @Test
    fun aTinySceneDoesNotFail() {
        for (columns in 0..12) for (rows in 0..12) SeaScene(columns, rows)
    }
}
