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
    fun warnsAsEarlyAsTheUserChose() {
        PauseWarningSettings(store).save(30)

        handler(at(2, 17, 29)).warn()
        assertEquals(emptyList<Instant>(), notifier.shown)

        handler(at(2, 17, 30)).warn()
        assertEquals(listOf(at(2, 18, 0).toInstant()), notifier.shown)
    }

    @Test
    fun aShorterLeadWithdrawsAnEarlierWarningAndShowsItAgainLater() {
        PauseWarningSettings(store).save(30)
        handler(at(2, 17, 30)).warn()

        PauseWarningSettings(store).save(5)
        handler(at(2, 17, 40)).leadChanged()
        handler(at(2, 17, 55)).warn()

        assertEquals(1, notifier.dismissed)
        assertEquals(List(2) { at(2, 18, 0).toInstant() }, notifier.shown)
    }

    @Test
    fun aLeadThatIsAlreadyDueKeepsTheShownWarning() {
        handler(at(2, 17, 50)).warn()

        PauseWarningSettings(store).save(30)
        handler(at(2, 17, 52)).leadChanged()
        handler(at(2, 17, 52)).warn()

        assertEquals(0, notifier.dismissed)
        assertEquals(1, notifier.shown.size)
    }

    @Test
    fun doesNotWarnWhenTheWarningIsOff() {
        PauseWarningSettings(store).save(PAUSE_WARNING_OFF)

        handler(at(2, 17, 55)).warn()

        assertEquals(emptyList<Instant>(), notifier.shown)
    }

    @Test
    fun warnsTenMinutesBeforeUnlessAKnownChoiceWasSaved() {
        assertEquals(10, PauseWarningSettings(store).leadMinutes())

        PauseWarningSettings(store).save(7)

        assertEquals(10, PauseWarningSettings(store).leadMinutes())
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
    fun skippingKeepsTheProfileOnUntilTheNightEndsWithoutAnotherWarning() {
        handler(at(2, 17, 50)).skipToday(at(2, 18, 0).toInstant())

        assertNext(at(2, 20, 0), at(3, 4, 0), WorkProfileScheduleExpectedState.PAUSED)
        assertNull(ready(at(2, 20, 0)).pauseToWarnAbout())
        assertEquals(WorkProfileScheduleExpectedState.PAUSED, ready(at(3, 4, 0)).expectedState)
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
    fun skippingAMidnightPauseCountsForThePreviousDay() {
        schedules.save(workDays.copy(pauseAt = ScheduleTime(hour = 0, minute = 0)))

        handler(at(2, 23, 50)).skipToday(at(3, 0, 0).toInstant())

        assertEquals(at(3, 4, 0).toInstant(), postponements.load()?.until)
    }

    @Test
    fun skippingShortlyBeforeTheNightEndsStillGivesHalfAnHour() {
        schedules.save(workDays.copy(pauseAt = ScheduleTime(hour = 3, minute = 50)))

        handler(at(3, 3, 45)).skipToday(at(3, 3, 50).toInstant())

        assertEquals(at(3, 4, 20).toInstant(), postponements.load()?.until)
    }

    @Test
    fun aDismissedWarningIsNotShownAgain() {
        handler(at(2, 17, 50)).warn()
        handler(at(2, 17, 55)).warn()

        assertEquals(1, notifier.shown.size)
    }

    @Test
    fun changingThePauseDuringAPostponementAppliesAPauseThatIsNowDue() {
        handler(at(2, 17, 50)).postpone(at(2, 18, 0).toInstant())

        val handled = change(at(2, 18, 10), workDays.copy(pauseAt = ScheduleTime(hour = 17, minute = 0)))

        assertEquals(1, handled)
        assertNull(postponements.load())
    }

    @Test
    fun movingThePauseLaterDoesNotTouchTheProfile() {
        handler(at(2, 17, 50)).postpone(at(2, 18, 0).toInstant())

        val handled = change(at(2, 18, 10), workDays.copy(pauseAt = ScheduleTime(hour = 20, minute = 0)))

        // The new hours want the profile on, as the old ones did: a manual pause stays.
        assertEquals(0, handled)
        assertNull(postponements.load())
    }

    @Test
    fun anEditThatKeepsThePauseKeepsThePostponement() {
        handler(at(2, 17, 50)).skipToday(at(2, 18, 0).toInstant())

        val before = change(at(2, 17, 55), workDays.copy(resumeAt = ScheduleTime(hour = 8, minute = 0)))
        val after = change(at(2, 20, 0), workDays.copy(resumeAt = ScheduleTime(hour = 7, minute = 0)))

        assertEquals(0, before + after)
        assertEquals(at(2, 18, 0).toInstant(), postponements.load()?.pauseAt)
        assertEquals(WorkProfileScheduleExpectedState.ACTIVE, ready(at(2, 20, 0)).expectedState)
    }

    @Test
    fun aPostponedPauseInTheSkippedSpringHourStaysValid() {
        val berlin = ZoneId.of("Europe/Berlin")
        schedules.save(
            workDays.copy(
                pauseAt = ScheduleTime(hour = 2, minute = 30),
                resumeAt = ScheduleTime(hour = 22, minute = 0),
                activeDays = setOf(ScheduleDay.SATURDAY),
            ),
        )
        // 2026-03-29 has no 02:30 in Berlin, so the pause is planned for 03:30.
        val pauseAt = ZonedDateTime.of(2026, 3, 29, 2, 30, 0, 0, berlin)
        postponements.save(
            PausePostponement(pauseAt.toInstant(), pauseAt.plusMinutes(30).toInstant(), skipped = false),
        )

        assertEquals(WorkProfileScheduleExpectedState.ACTIVE, ready(pauseAt.plusMinutes(10)).expectedState)
    }

    @Test
    fun skippingAFourOClockPauseCountsForThePreviousDay() {
        schedules.save(workDays.copy(pauseAt = ScheduleTime(hour = 4, minute = 0)))

        handler(at(3, 3, 55)).skipToday(at(3, 4, 0).toInstant())

        assertEquals(at(3, 4, 30).toInstant(), postponements.load()?.until)
    }

    @Test
    fun aTimeZoneChangeDoesNotResumeAProfilePausedByTheSchedule() {
        handler(at(2, 17, 50)).postpone(at(2, 18, 0).toInstant())

        val east = at(2, 18, 10).withZoneSameInstant(ZoneId.of("UTC+01:00"))

        assertEquals(WorkProfileScheduleExpectedState.PAUSED, ready(east).expectedState)
    }

    @Test
    fun savingUnchangedHoursLeavesAChoiceMadeByHandAlone() {
        assertEquals(0, change(at(2, 20, 0), workDays))
    }

    /** @return how often the boundary was applied at once. */
    private fun change(now: ZonedDateTime, schedule: WorkProfileSchedule): Int {
        var handled = 0
        val change = ScheduleChange(
            keyValueStore = store,
            scheduleStore = schedules,
            postponementStore = postponements,
            replan = {
                replans += 1
                ScheduleBoundaryPlanResult.Scheduled(ready(now).nextBoundary)
            },
            applyNow = object : ScheduleBoundaryHandler {
                override fun handleBoundary() {
                    handled += 1
                }
            },
            applyInBackground = object : ScheduleBoundaryHandler {
                override fun handleBoundary() = Unit
            },
            clock = Clock.fixed(now.toInstant(), zone),
        )
        change.edit { schedule }
        change.applyPending()
        return handled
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
        shownWarning = ShownPauseWarning(store),
        canStillPause = { active },
        replan = { replans += 1 },
        clock = Clock.fixed(now.toInstant(), zone),
        settings = PauseWarningSettings(store),
        planner = NoPauseWarnings,
    )

    private fun at(day: Int, hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(2026, 1, day, hour, minute, 0, 0, zone)

    private class RecordingNotifier : PauseWarningNotifier {
        val shown = mutableListOf<Instant>()

        override fun show(pauseAt: Instant): Boolean {
            shown += pauseAt
            return true
        }

        var dismissed = 0

        override fun dismiss() {
            dismissed += 1
        }
    }
}
