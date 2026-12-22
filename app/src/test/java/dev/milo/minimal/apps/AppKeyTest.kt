package dev.milo.minimal.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppKeyTest {
    @Test
    fun writtenKeysParseBack() {
        val keys = listOf(
            AppKey("com.example", "com.example.Main", 0),
            AppKey("com.example", "com.example.Main\$Alias", 10),
            AppKey("a.b", "a.b.C", Long.MAX_VALUE),
        )

        assertEquals("com.example/com.example.Main#0", keys[0].toString())
        assertEquals(keys, keys.map { AppKey.parse(it.toString()) })
    }

    @Test
    fun malformedKeysAreRejected() {
        val malformed = listOf(
            "", "a", "a/b", "a#1", "/b#1", "a/#1", "a/b#", "a/b#x", "a/b#-1", "a/b#+1",
            "a/b/c#1", "a/b#1#2", "a/b#99999999999999999999",
        )

        malformed.forEach { assertNull(it, AppKey.parse(it)) }
    }
}
