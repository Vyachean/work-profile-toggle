package io.github.vyachean.workprofiletoggle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutTokenTest {
    @Test
    fun keepsOneTokenPerInstall() {
        val store = InMemoryKeyValueStore()

        assertEquals(ShortcutToken(store).value(), ShortcutToken(store).value())
        assertNotEquals(ShortcutToken(store).value(), ShortcutToken(InMemoryKeyValueStore()).value())
    }

    @Test
    fun acceptsOnlyItsOwnToken() {
        val token = ShortcutToken(InMemoryKeyValueStore())

        assertTrue(token.matches(token.value()))
        assertFalse(token.matches("guess"))
        assertFalse(token.matches(null))
    }
}
