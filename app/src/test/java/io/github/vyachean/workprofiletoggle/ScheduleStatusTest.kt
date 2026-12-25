package io.github.vyachean.workprofiletoggle

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleStatusTest {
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

    @Test
    fun followsTheWorkHours() {
        assertStatus(at(2, 12), paused = false, ScheduleStatus.Kind.WORKING, at(2, 18))
        assertStatus(at(2, 20), paused = true, ScheduleStatus.Kind.PAUSED, at(5, 9))
    }

    @Test
    fun aChoiceMadeByHandLastsUntilTheScheduleChangesTheProfile() {
        assertStatus(at(2, 12), paused = true, ScheduleStatus.Kind.PAUSED_BY_HAND, at(5, 9))
        // Monday morning resumes a profile that is already on, so it stays on until that evening.
        assertStatus(at(3, 12), paused = false, ScheduleStatus.Kind.RESUMED_BY_HAND, at(5, 18))
    }

    @Test
    fun aPostponedPauseExtendsTheWorkHours() {
        val postponement = PausePostponement(at(2, 18).toInstant(), at(2, 19).toInstant(), skipped = false)

        assertEquals(
            ScheduleStatus(ScheduleStatus.Kind.POSTPONED, at(2, 19)),
            ScheduleStatus.from(workDays, paused = false, postponement, at(2, 18)),
        )
    }

    @Test
    fun hasNothingToSayWhileTheScheduleIsOff() {
        assertEquals(null, ScheduleStatus.from(workDays.copy(enabled = false), false, null, at(2, 12)))
    }

    private fun assertStatus(now: ZonedDateTime, paused: Boolean, kind: ScheduleStatus.Kind, until: ZonedDateTime) {
        assertEquals(ScheduleStatus(kind, until), ScheduleStatus.from(workDays, paused, null, now))
    }

    private fun at(day: Int, hour: Int): ZonedDateTime =
        ZonedDateTime.of(2026, 1, day, hour, 0, 0, 0, ZoneId.of("UTC"))
}
