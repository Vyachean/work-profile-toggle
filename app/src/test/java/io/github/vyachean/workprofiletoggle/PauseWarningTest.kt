package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PauseWarningTest {
    private val zone: ZoneId = ZoneId.of("UTC")
    private val store = InMemoryKeyValueStore()
    private val schedules = WorkProfileScheduleStore(store)
    private val postponements = PausePostponementStore(store)
    private val notifier = RecordingNotifier()
    private var replans = 0
    private var active = true

    // Monday to Friday, 09:00-18:00. 2026-01-02 is a Friday.
    private val workDays = WorkProfileSchedule(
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

    init {
        schedules.save(workDays)
    }

    @Test
    fun warnsOnlyInTheLastMinutesBeforeAPause() {
        handler(at(2, 17, 40)).warn()
        assertEquals(emptyList<Instant>(), notifier.shown)

        handler(at(2, 17, 50)).warn()
        assertEquals(listOf(at(2, 18, 0).toInstant()), notifier.shown)
    }

    @Test
    fun doesNotWarnAboutAProfileThatIsAlreadyPaused() {
        active = false

        handler(at(2, 17, 50)).warn()

        assertEquals(emptyList<Instant>(), notifier.shown)
    }

    @Test
    fun postponingMovesThePauseAndCanBeRepeated() {
        handler(at(2, 17, 50)).postpone(at(2, 18, 0).toInstant())
        assertNext(at(2, 17, 55), at(2, 18, 30), WorkProfileScheduleExpectedState.PAUSED)

        handler(at(2, 18, 20)).postpone(at(2, 18, 30).toInstant())

        assertNext(at(2, 18, 40), at(2, 19, 0), WorkProfileScheduleExpectedState.PAUSED)
        assertEquals(WorkProfileScheduleExpectedState.ACTIVE, ready(at(2, 18, 40)).expectedState)
        assertEquals(WorkProfileScheduleExpectedState.PAUSED, ready(at(2, 19, 0)).expectedState)
        assertEquals(at(2, 18, 0).toInstant(), postponements.load()?.pauseAt)
        assertEquals(2, replans)
    }

    @Test
    fun skippingKeepsTheProfileOnUntilTheDayEndsWithoutAnotherWarning() {
        handler(at(2, 17, 50)).skipToday(at(2, 18, 0).toInstant())

        assertNext(at(2, 20, 0), at(3, 0, 0), WorkProfileScheduleExpectedState.PAUSED)
        assertNull(ready(at(2, 20, 0)).pauseToWarnAbout())
        assertEquals(WorkProfileScheduleExpectedState.PAUSED, ready(at(3, 0, 0)).expectedState)
        // The next work day is not affected.
        assertNext(at(5, 12, 0), at(5, 18, 0), WorkProfileScheduleExpectedState.PAUSED)
    }

    @Test
    fun aPausePostponedPastTheNextResumeIsDropped() {
        schedules.save(
            workDays.copy(
                resumeAt = ScheduleTime(hour = 18, minute = 15),
                pauseAt = ScheduleTime(hour = 18, minute = 0),
            ),
        )

        handler(at(2, 17, 50)).postpone(at(2, 18, 0).toInstant())

        assertNext(at(2, 17, 55), at(2, 18, 15), WorkProfileScheduleExpectedState.ACTIVE)
        assertNext(at(2, 18, 5), at(2, 18, 15), WorkProfileScheduleExpectedState.ACTIVE)
        assertEquals(WorkProfileScheduleExpectedState.ACTIVE, ready(at(2, 18, 5)).expectedState)
    }

    @Test
    fun aPausePostponedPastMidnightHappensAfterMidnight() {
        schedules.save(workDays.copy(pauseAt = ScheduleTime(hour = 23, minute = 45)))

        handler(at(2, 23, 40)).postpone(at(2, 23, 45).toInstant())

        assertNext(at(3, 0, 0), at(3, 0, 15), WorkProfileScheduleExpectedState.PAUSED)
        assertEquals(WorkProfileScheduleExpectedState.ACTIVE, ready(at(3, 0, 0)).expectedState)
    }

    @Test
    fun anOutdatedWarningChangesNothing() {
        handler(at(2, 18, 5)).postpone(at(2, 18, 0).toInstant())

        assertNull(postponements.load())
        assertEquals(0, replans)
    }

    private fun assertNext(now: ZonedDateTime, at: ZonedDateTime, state: WorkProfileScheduleExpectedState) {
        val next = ready(now).nextBoundary
        assertEquals(at.toInstant(), next.at.toInstant())
        assertEquals(state, next.expectedState)
    }

    private fun ready(now: ZonedDateTime) =
        WorkProfileScheduleCalculator.evaluate(schedules.load(), now, postponements.load())
            as WorkProfileScheduleCalculation.Ready

    private fun handler(now: ZonedDateTime) = PauseWarningHandler(
        scheduleStore = schedules,
        postponementStore = postponements,
        notifier = notifier,
        canStillPause = { active },
        replan = { replans += 1 },
        clock = Clock.fixed(now.toInstant(), zone),
    )

    private fun at(day: Int, hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(2026, 1, day, hour, minute, 0, 0, zone)

    private class RecordingNotifier : PauseWarningNotifier {
        val shown = mutableListOf<Instant>()

        override fun show(pauseAt: Instant) {
            shown += pauseAt
        }

        override fun dismiss() = Unit
    }
}
