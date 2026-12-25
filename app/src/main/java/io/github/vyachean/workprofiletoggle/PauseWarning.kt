package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/** How long before a scheduled pause the warning is shown. */
internal val PAUSE_WARNING_LEAD: Duration = Duration.ofMinutes(10)
internal val PAUSE_POSTPONE_STEP: Duration = Duration.ofMinutes(30)

/** For "Not today" a day ends at this time, so a late evening pause still covers the night. */
private val SKIP_DAY_END: LocalTime = LocalTime.of(4, 0)
private const val PREF_SHOWN_PAUSE_WARNING = "schedule_shown_pause_warning"

/** Remembers the pause already warned about, so a swiped warning stays away. */
internal class ShownPauseWarning(
    private val keyValueStore: KeyValueStore,
) {
    fun load(): Instant? =
        keyValueStore.getString(PREF_SHOWN_PAUSE_WARNING)?.toLongOrNull()?.let(Instant::ofEpochMilli)

    fun save(pauseAt: Instant?) {
        keyValueStore.edit { putString(PREF_SHOWN_PAUSE_WARNING, pauseAt?.toEpochMilli()?.toString()) }
    }

    /** Called when another pause, or none, is planned. */
    fun keepOnly(pauseAt: Instant?) {
        if (load() != pauseAt) save(null)
    }
}

/** Sets or removes the warning for the next scheduled pause. */
internal interface PauseWarningPlanner {
    fun plan(pauseAt: Instant?)
}

internal interface PauseWarningNotifier {
    /** @return false when notifications are not allowed. */
    fun show(pauseAt: Instant): Boolean
    fun dismiss()
}

/** The pause the user should hear about, if the next boundary is one. */
internal fun WorkProfileScheduleCalculation.Ready.pauseToWarnAbout(): Instant? {
    if (nextBoundary.expectedState != WorkProfileScheduleExpectedState.PAUSED) return null
    // The user already asked not to pause today, so the end of that day passes quietly.
    if (postponement?.skipped == true) return null
    return nextBoundary.at.toInstant()
}

/** Shows the warning when it is due and applies what the user answers. */
internal class PauseWarningHandler(
    private val scheduleStore: WorkProfileScheduleStore,
    private val postponementStore: PausePostponementStore,
    private val notifier: PauseWarningNotifier,
    private val shownWarning: ShownPauseWarning,
    private val canStillPause: () -> Boolean,
    private val replan: () -> Unit,
    private val clock: Clock,
) {
    fun warn() {
        val now = ZonedDateTime.now(clock)
        val pauseAt = evaluate(now)?.pauseToWarnAbout() ?: return
        if (Duration.between(now.toInstant(), pauseAt) > PAUSE_WARNING_LEAD) return
        if (shownWarning.load() == pauseAt || !canStillPause()) return
        if (notifier.show(pauseAt)) shownWarning.save(pauseAt)
    }

    /** @param pauseAt the pause named in the warning; an outdated warning changes nothing. */
    fun postpone(pauseAt: Instant) = move(pauseAt, skipped = false) { pauseAt.plus(PAUSE_POSTPONE_STEP) }

    /**
     * Keeps the profile on until [SKIP_DAY_END] after the day of the planned pause (a pause planned up to
     * that time belongs to the previous day), and for at
     * least one postpone step. The calculator drops the pause if a resume comes first.
     */
    fun skipToday(pauseAt: Instant) = move(pauseAt, skipped = true) { plannedPauseAt ->
        val zone = clock.zone
        val planned = plannedPauseAt.atZone(zone)
        val day = planned.toLocalDate().let {
            if (planned.toLocalTime() <= SKIP_DAY_END) it.minusDays(1) else it
        }
        maxOf(day.plusDays(1).atTime(SKIP_DAY_END).atZone(zone).toInstant(), pauseAt.plus(PAUSE_POSTPONE_STEP))
    }

    private fun move(pauseAt: Instant, skipped: Boolean, until: (plannedPauseAt: Instant) -> Instant) {
        notifier.dismiss()
        val calculation = evaluate(ZonedDateTime.now(clock)) ?: return
        if (calculation.pauseToWarnAbout() != pauseAt) return
        // Postponing again keeps the pause the schedule planned.
        val plannedPauseAt = calculation.postponement?.pauseAt ?: pauseAt
        postponementStore.save(
            PausePostponement(pauseAt = plannedPauseAt, until = until(plannedPauseAt), skipped = skipped),
        )
        replan()
    }

    private fun evaluate(now: ZonedDateTime): WorkProfileScheduleCalculation.Ready? {
        return WorkProfileScheduleCalculator.evaluate(scheduleStore.load(), now, postponementStore.load())
            as? WorkProfileScheduleCalculation.Ready
    }
}
