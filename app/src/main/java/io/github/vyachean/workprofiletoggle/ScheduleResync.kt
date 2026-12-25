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
    private val postponementStore: PausePostponementStore,
) {
    fun resync() {
        val schedule = scheduleStore.load()
        if (!schedule.enabled) return

        val now = ZonedDateTime.now(clock)
        val calculation = WorkProfileScheduleCalculator.evaluate(schedule, now, postponementStore.load())
        val lastResult = runtimeResultStore.load()
        val plannedBoundary = lastResult?.nextBoundary

        if (calculation !is WorkProfileScheduleCalculation.Ready) {
            boundaryPlanner.refresh()
            return
        }

        if (plannedBoundary == null) {
            // No alarm was planned, so boundaries may have passed unnoticed. Catch up only
            // once an alarm can be registered again, so that a manual choice is not
            // overridden on every app open while access is still missing.
            val planningFailed = lastResult?.failureCategory in PLANNING_FAILURES
            val plan = boundaryPlanner.refresh()
            if (planningFailed && plan is ScheduleBoundaryPlanResult.Scheduled) {
                boundaryHandler.handleBoundary()
            }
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

    private companion object {
        val PLANNING_FAILURES = setOf(
            ScheduleRuntimeFailureCategory.EXACT_ALARM_ACCESS_MISSING,
            ScheduleRuntimeFailureCategory.ANDROID_REQUEST_REJECTED,
            ScheduleRuntimeFailureCategory.RUNTIME_EXCEPTION,
        )
    }
}
