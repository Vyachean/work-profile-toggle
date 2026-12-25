package io.github.vyachean.workprofiletoggle

/**
 * Applies edits a moment after the last one. The countdown waits while a time is being picked,
 * so the first of two times is not applied while the second is chosen.
 */
internal class DelayedApply(
    private val post: (Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
    apply: () -> Unit,
) {
    private var held = false
    private var waiting = false
    private val run = Runnable {
        waiting = false
        apply()
    }

    fun edited() {
        cancel(run)
        waiting = true
        if (!held) post(run)
    }

    fun hold(hold: Boolean) {
        held = hold
        cancel(run)
        if (!hold && waiting) post(run)
    }

    /** The edits were applied or dropped by someone else. */
    fun forget() {
        cancel(run)
        waiting = false
    }
}
