package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.ZonedDateTime

/** Saves an edited schedule. An edit discards a postponed pause. */
internal class ScheduleChange(
    private val scheduleStore: WorkProfileScheduleStore,
    private val postponementStore: PausePostponementStore,
    private val replan: () -> Unit,
    private val boundaryHandler: ScheduleBoundaryHandler,
    private val clock: Clock,
) {
    fun save(schedule: WorkProfileSchedule) {
        val postponement = postponementStore.load()
        val now = ZonedDateTime.now(clock)
        // A postponement is holding back a pause whose planned time has already passed.
        val pauseOverdue = postponement != null &&
            !now.toInstant().isBefore(postponement.pauseAt) &&
            (WorkProfileScheduleCalculator.evaluate(scheduleStore.load(), now, postponement)
                as? WorkProfileScheduleCalculation.Ready)?.postponement != null

        scheduleStore.save(schedule)
        postponementStore.clear()
        // Without this the next alarm would be the pause after the one that was held back.
        if (pauseOverdue && schedule.enabled) boundaryHandler.handleBoundary() else replan()
    }
}
