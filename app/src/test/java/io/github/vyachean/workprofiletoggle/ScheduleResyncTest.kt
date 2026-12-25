package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleResyncTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    // Monday to Friday, 09:00-18:00. 2026-01-02 is a Friday.
    private val schedule = WorkProfileSchedule(
        enabled = true,
        resumeAt = ScheduleTime(hour = 9, minute = 0),
        pauseAt = ScheduleTime(hour = 18, minute = 0),
        activeDays = setOf(
            ScheduleDay.MONDAY,
            ScheduleDay.TUESDAY,
            ScheduleDay.WEDNESDAY,
            ScheduleDay.THURSDAY,
            ScheduleDay.FRIDAY,
        ),
    )

    @Test
    fun handlesBoundaryMissedWhileDeviceWasOff() {
        // Tuesday 10:00 is inside the active window and the stored expected state is
        // unchanged, so only the missed-boundary branch applies.
        val fixture = fixture(
            now = at(day = 6, hour = 10),
            planned = boundary(day = 5, hour = 18, state = WorkProfileScheduleExpectedState.PAUSED),
            expected = WorkProfileScheduleExpectedState.ACTIVE,
        )

        fixture.resync.resync()

        assertEquals(1, fixture.handler.calls)
    }

    @Test
    fun keepsLastBoundaryResultWhenPlanIsUnchanged() {
        val fixture = fixture(
            now = at(day = 2, hour = 10),
            planned = boundary(day = 2, hour = 18, state = WorkProfileScheduleExpectedState.PAUSED),
            expected = WorkProfileScheduleExpectedState.ACTIVE,
            failure = ScheduleRuntimeFailureCategory.CREDENTIAL_REQUIRED,
        )
        val before = fixture.results.load()

        fixture.resync.resync()

        assertEquals(0, fixture.handler.calls)
        assertEquals(before, fixture.results.load())
        assertEquals(listOf(at(day = 2, hour = 18).toInstant().toEpochMilli()), fixture.backend.exact)
    }

    @Test
    fun handlesBoundaryCrossedByClockOrTimezoneChange() {
        val fixture = fixture(
            now = at(day = 2, hour = 8),
            planned = boundary(day = 2, hour = 18, state = WorkProfileScheduleExpectedState.PAUSED),
            expected = WorkProfileScheduleExpectedState.ACTIVE,
        )

        fixture.resync.resync()

        assertEquals(1, fixture.handler.calls)
    }

    @Test
    fun doesNothingWhenScheduleIsDisabled() {
        val fixture = fixture(
            now = at(day = 3, hour = 10),
            planned = boundary(day = 2, hour = 18, state = WorkProfileScheduleExpectedState.PAUSED),
            expected = WorkProfileScheduleExpectedState.ACTIVE,
            saved = schedule.copy(enabled = false),
        )

        fixture.resync.resync()

        assertEquals(0, fixture.handler.calls)
        assertEquals(emptyList<Long>(), fixture.backend.exact)
    }

    @Test
    fun catchesUpOnceAnAlarmCanBePlannedAgain() {
        val fixture = fixture(
            now = at(day = 2, hour = 10),
            planned = null,
            expected = null,
            failure = ScheduleRuntimeFailureCategory.EXACT_ALARM_ACCESS_MISSING,
        )

        fixture.resync.resync()

        assertEquals(1, fixture.handler.calls)
    }

    private fun at(day: Int, hour: Int): ZonedDateTime = ZonedDateTime.of(2026, 1, day, hour, 0, 0, 0, zone)

    private fun boundary(day: Int, hour: Int, state: WorkProfileScheduleExpectedState) =
        WorkProfileScheduleBoundary(at = at(day, hour), expectedState = state)

    private fun fixture(
        now: ZonedDateTime,
        planned: WorkProfileScheduleBoundary?,
        expected: WorkProfileScheduleExpectedState?,
        failure: ScheduleRuntimeFailureCategory? = null,
        saved: WorkProfileSchedule = schedule,
    ): Fixture {
        val store = InMemoryKeyValueStore()
        val scheduleStore = WorkProfileScheduleStore(store)
        val results = ScheduleRuntimeResultStore(store)
        scheduleStore.save(saved)
        results.save(
            ScheduleRuntimeResult(
                triggerTime = now.minusHours(1),
                expectedState = expected,
                selectedProfileStatus = ScheduleRuntimeProfileStatus.SELECTED,
                requestedAction = ScheduleRuntimeRequestedAction.NONE,
                actionResult = ScheduleRuntimeActionResult.SUCCEEDED,
                finalStateConfirmed = true,
                nextBoundary = planned,
                failureCategory = failure,
            ),
        )
        val clock = Clock.fixed(now.toInstant(), zone)
        val backend = RecordingAlarmBackend()
        val handler = RecordingHandler()
        val planner = ScheduleBoundaryPlanner(
            scheduleStore = scheduleStore,
            alarmScheduler = ScheduleAlarmScheduler(backend, clock),
            runtimeResultStore = results,
            clock = clock,
        )
        return Fixture(
            resync = ScheduleResync(scheduleStore, results, planner, handler, clock),
            results = results,
            backend = backend,
            handler = handler,
        )
    }

    private class Fixture(
        val resync: ScheduleResync,
        val results: ScheduleRuntimeResultStore,
        val backend: RecordingAlarmBackend,
        val handler: RecordingHandler,
    )

    private class RecordingHandler : ScheduleBoundaryHandler {
        var calls = 0

        override fun handleBoundary() {
            calls += 1
        }
    }

    private class RecordingAlarmBackend : ScheduleAlarmBackend {
        val exact = mutableListOf<Long>()

        override fun canScheduleExactAlarms(): Boolean = true

        override fun setInexact(triggerAtEpochMillis: Long) = Unit

        override fun setExact(triggerAtEpochMillis: Long) {
            exact += triggerAtEpochMillis
        }

        override fun cancel() = Unit
    }
}
