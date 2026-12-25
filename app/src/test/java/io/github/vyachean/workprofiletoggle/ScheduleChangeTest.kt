package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleChangeTest {
    private val store = InMemoryKeyValueStore()
    private val schedules = WorkProfileScheduleStore(store)
    private var applied = 0
    private var appliedInBackground = 0
    private val postponements = PausePostponementStore(store)

    // 2026-01-02 is a Friday.
    private val now = ZonedDateTime.of(2026, 1, 2, 12, 0, 0, 0, ZoneId.of("UTC"))
    private val nineToSix = WorkProfileSchedule(
        enabled = true,
        resumeAt = ScheduleTime(hour = 9, minute = 0),
        pauseAt = ScheduleTime(hour = 18, minute = 0),
    )
    private val change = ScheduleChange(
        keyValueStore = store,
        scheduleStore = schedules,
        postponementStore = postponements,
        replan = {
            ScheduleBoundaryPlanResult.Scheduled(
                WorkProfileScheduleBoundary(now.plusHours(1), WorkProfileScheduleExpectedState.PAUSED),
            )
        },
        applyNow = object : ScheduleBoundaryHandler {
            override fun handleBoundary() {
                applied += 1
            }
        },
        applyInBackground = object : ScheduleBoundaryHandler {
            override fun handleBoundary() {
                appliedInBackground += 1
            }
        },
        clock = Clock.fixed(now.toInstant(), now.zone),
    )

    init {
        schedules.save(nineToSix)
    }

    @Test
    fun hoursThatStartAndEndAtTheSameTimeWaitForTheSecondTime() {
        change.edit { it.copy(resumeAt = ScheduleTime(hour = 18, minute = 0)) }
        change.applyPending()

        assertEquals(nineToSix, schedules.load())
        assertEquals(ScheduleTime(hour = 18, minute = 0), change.draft()?.resumeAt)
        assertEquals(0, applied)

        change.edit { it.copy(pauseAt = ScheduleTime(hour = 23, minute = 0)) }
        change.applyPending()

        assertNull(change.draft())
        assertEquals(ScheduleTime(hour = 18, minute = 0), schedules.load().resumeAt)
        assertEquals(true, schedules.load().enabled)
        assertEquals(1, applied)
    }

    @Test
    fun theScheduleCanBeSwitchedOffWhileADraftWaits() {
        change.edit { it.copy(resumeAt = ScheduleTime(hour = 18, minute = 0)) }
        change.edit { it.copy(enabled = false) }
        change.applyPending()

        assertEquals(nineToSix.copy(enabled = false), schedules.load())
    }

    @Test
    fun aChoiceByHandIsNotUndoneByAnEditStillWaiting() {
        change.edit { it.copy(activeDays = it.activeDays - ScheduleDay.FRIDAY) }
        change.settle()
        change.applyPending()

        assertEquals(0, applied)
    }

    @Test
    fun editsFinishedOffScreenAreAppliedWithoutAskingAnything() {
        change.edit { it.copy(activeDays = it.activeDays - ScheduleDay.FRIDAY) }
        change.applyPending(inBackground = true)

        assertEquals(0, applied)
        assertEquals(1, appliedInBackground)
    }

    @Test
    fun aPostponementSurvivesAnEndTimeMovedAwayAndBack() {
        val sixPm = now.withHour(18).toInstant()
        postponements.save(PausePostponement(sixPm, sixPm.plusSeconds(1800), skipped = false))

        change.edit { it.copy(pauseAt = ScheduleTime(hour = 20, minute = 0)) }
        change.edit { it.copy(pauseAt = ScheduleTime(hour = 18, minute = 0)) }
        change.applyPending()

        assertEquals(sixPm, postponements.load()?.pauseAt)
    }

    @Test
    fun choosingAnotherDayAfterRemovingTheLastKeepsTheHoursOn() {
        schedules.save(nineToSix.copy(activeDays = setOf(ScheduleDay.FRIDAY)))

        change.edit { it.copy(activeDays = emptySet()) }
        assertEquals(setOf(ScheduleDay.FRIDAY), schedules.load().activeDays)
        change.edit { it.copy(activeDays = it.activeDays + ScheduleDay.MONDAY) }

        assertNull(change.draft())
        assertEquals(true, schedules.load().enabled)
        assertEquals(setOf(ScheduleDay.MONDAY), schedules.load().activeDays)
    }

    @Test
    fun anEditTakenBackBeforeItIsAppliedChangesNothing() {
        change.edit { it.copy(activeDays = it.activeDays - ScheduleDay.FRIDAY) }
        change.edit { it.copy(activeDays = it.activeDays + ScheduleDay.FRIDAY) }
        change.applyPending()

        assertEquals(0, applied)
    }

    @Test
    fun anEditIsAppliedOnce() {
        change.edit { it.copy(activeDays = it.activeDays - ScheduleDay.FRIDAY) }
        change.applyPending()
        change.applyPending()

        assertEquals(1, applied)
    }

    @Test
    fun turningTheScheduleOnAppliesIt() {
        schedules.save(nineToSix.copy(enabled = false))

        change.edit { it.copy(enabled = true) }
        change.applyPending()

        assertEquals(1, applied)
    }

    @Test
    fun hoursThatNeverRanStayOffOnceFixed() {
        schedules.save(nineToSix.copy(pauseAt = ScheduleTime(hour = 9, minute = 0)))

        change.edit { it.copy(pauseAt = ScheduleTime(hour = 18, minute = 0)) }
        change.applyPending()

        assertEquals(false, schedules.load().enabled)
        assertEquals(0, applied)
    }
}
