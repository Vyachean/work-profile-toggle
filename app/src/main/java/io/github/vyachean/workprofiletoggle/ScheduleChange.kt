package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Saves an edited schedule. A postponed pause survives an edit that keeps the pause it was made
 * from, and is discarded otherwise.
 */
internal class ScheduleChange(
    private val scheduleStore: WorkProfileScheduleStore,
    private val postponementStore: PausePostponementStore,
    private val replan: () -> Unit,
    private val boundaryHandler: ScheduleBoundaryHandler,
    private val clock: Clock,
) {
    fun save(schedule: WorkProfileSchedule) {
        val now = ZonedDateTime.now(clock)
        // Null unless a postponement is in effect under the schedule being replaced.
        val postponement = ready(scheduleStore.load(), now, postponementStore.load())?.postponement
        scheduleStore.save(schedule)

        if (postponement != null && hasPauseAt(schedule, postponement.pauseAt)) {
            replan()
            return
        }
        postponementStore.clear()
        // A held back pause whose time has passed would otherwise wait for the one after it.
        val pauseNow = postponement != null &&
            !now.toInstant().isBefore(postponement.pauseAt) &&
            ready(schedule, now)?.expectedState == WorkProfileScheduleExpectedState.PAUSED
        if (pauseNow) boundaryHandler.handleBoundary() else replan()
    }

    private fun hasPauseAt(schedule: WorkProfileSchedule, pauseAt: Instant): Boolean {
        val next = ready(schedule, pauseAt.minusSeconds(1).atZone(clock.zone))?.nextBoundary ?: return false
        return next.expectedState == WorkProfileScheduleExpectedState.PAUSED && next.at.toInstant() == pauseAt
    }

    private fun ready(
        schedule: WorkProfileSchedule,
        at: ZonedDateTime,
        postponement: PausePostponement? = null,
    ): WorkProfileScheduleCalculation.Ready? {
        return WorkProfileScheduleCalculator.evaluate(schedule, at, postponement)
            as? WorkProfileScheduleCalculation.Ready
    }
}
