package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.ZonedDateTime

/**
 * Brings an enabled schedule back in line when the app had no chance to run at a boundary:
 * after reboot, update, time or timezone change, or a cancelled alarm.
 */
internal class ScheduleResync(
    private val scheduleStore: WorkProfileScheduleStore,
    private val runtimeResultStore: ScheduleRuntimeResultStore,
    private val boundaryPlanner: ScheduleBoundaryPlanner,
    private val boundaryHandler: ScheduleBoundaryHandler,
    private val clock: Clock,
) {
    fun resync() {
        val schedule = scheduleStore.load()
        if (!schedule.enabled) return

        val now = ZonedDateTime.now(clock)
        val calculation = WorkProfileScheduleCalculator.evaluate(schedule, now)
        val lastResult = runtimeResultStore.load()
        val plannedBoundary = lastResult?.nextBoundary

        if (calculation !is WorkProfileScheduleCalculation.Ready || plannedBoundary == null) {
            boundaryPlanner.refresh()
            return
        }

        val boundaryMissed = !plannedBoundary.at.toInstant().isAfter(now.toInstant())
        val expectedStateChanged = lastResult.expectedState != null &&
            lastResult.expectedState != calculation.expectedState
        when {
            boundaryMissed || expectedStateChanged -> boundaryHandler.handleBoundary()
            plannedBoundary.at.toInstant() == calculation.nextBoundary.at.toInstant() ->
                boundaryPlanner.restoreAlarm()
            else -> boundaryPlanner.refresh()
        }
    }
}
