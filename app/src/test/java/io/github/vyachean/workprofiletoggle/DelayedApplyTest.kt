package io.github.vyachean.workprofiletoggle

import org.junit.Assert.assertEquals
import org.junit.Test

class DelayedApplyTest {
    private val posted = mutableListOf<Runnable>()
    private var applied = 0
    private val delayed = DelayedApply(
        post = { posted += it },
        cancel = { posted -= it },
        apply = { applied += 1 },
    )

    @Test
    fun theCountdownWaitsWhileATimeIsPicked() {
        delayed.edited()
        delayed.hold(true)
        assertEquals(0, posted.size)

        delayed.edited()
        assertEquals(0, posted.size)

        delayed.hold(false)
        posted.single().run()
        assertEquals(1, applied)
    }

    @Test
    fun closingThePickerWithoutAnEditStartsNothing() {
        delayed.hold(true)
        delayed.hold(false)

        assertEquals(0, posted.size)
    }
}
