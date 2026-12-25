package io.github.vyachean.workprofiletoggle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutTokenTest {
    private val pause = QuietModeAction.Enable

    @Test
    fun staysTheSameForOneInstall() {
        val store = InMemoryKeyValueStore()

        assertEquals(ShortcutToken(store).value(pause, 10), ShortcutToken(store).value(pause, 10))
        assertNotEquals(
            ShortcutToken(store).value(pause, 10),
            ShortcutToken(InMemoryKeyValueStore()).value(pause, 10),
        )
    }

    @Test
    fun acceptsOnlyTheActionAndProfileItWasIssuedFor() {
        val token = ShortcutToken(InMemoryKeyValueStore())
        val value = token.value(pause, 10)

        assertTrue(token.matches(pause, 10, value))
        assertFalse(token.matches(QuietModeAction.Disable, 10, value))
        assertFalse(token.matches(pause, 11, value))
        assertFalse(token.matches(pause, 10, "guess"))
        assertFalse(token.matches(pause, 10, null))
    }

    @Test
    fun rejectsTokenWithOneCharacterChanged() {
        val token = ShortcutToken(InMemoryKeyValueStore())
        val value = token.value(pause, 10)
        val lastChar = if (value.last() == '0') '1' else '0'
        val nearMiss = value.dropLast(1) + lastChar

        assertFalse(token.matches(pause, 10, nearMiss))
    }
}
