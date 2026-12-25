package io.github.vyachean.workprofiletoggle

import java.time.Instant

internal object NoPauseWarnings : PauseWarningPlanner {
    override fun plan(pauseAt: Instant?) = Unit
}
