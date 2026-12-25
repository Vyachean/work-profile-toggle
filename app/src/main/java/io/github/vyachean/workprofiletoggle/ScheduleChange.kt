package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Saves edited work hours and brings the profile in line with them at once. A postponed pause
 * survives an edit that keeps the pause it was made from, and is discarded otherwise.
 */
internal class ScheduleChange(
    private val scheduleStore: WorkProfileScheduleStore,
    private val postponementStore: PausePostponementStore,
    private val replan: () -> ScheduleBoundaryPlanResult,
    private val applyNow: ScheduleBoundaryHandler,
    private val clock: Clock,
) {
    fun save(schedule: WorkProfileSchedule) {
        val now = ZonedDateTime.now(clock)
        val previous = scheduleStore.load()
        // Null unless a postponement is in effect under the schedule being replaced.
        val postponement = ready(previous, now, postponementStore.load())?.postponement
        scheduleStore.save(schedule)

        if (postponement == null || !hasPauseAt(schedule, postponement.pauseAt)) {
            postponementStore.clear()
        }
        val plan = replan()
        // Without a planned alarm the profile would be switched and never switched back.
        // Saving what was already saved leaves a choice made by hand alone.
        if (schedule != previous && plan is ScheduleBoundaryPlanResult.Scheduled) applyNow.handleBoundary()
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
