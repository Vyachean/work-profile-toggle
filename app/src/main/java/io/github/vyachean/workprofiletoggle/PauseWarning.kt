package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/** How long before a scheduled pause the warning can be shown, in minutes. */
internal val PAUSE_WARNING_LEAD_OPTIONS = listOf(5, 10, 15, 30)
internal const val PAUSE_WARNING_OFF = 0
internal const val PAUSE_WARNING_DEFAULT_LEAD = 10
private const val PREF_PAUSE_WARNING_LEAD = "schedule_pause_warning_minutes"
internal val PAUSE_POSTPONE_STEP: Duration = Duration.ofMinutes(30)

/** For "Not today" a day ends at this time, so a late evening pause still covers the night. */
private val SKIP_DAY_END: LocalTime = LocalTime.of(4, 0)
private const val PREF_SHOWN_PAUSE_WARNING = "schedule_shown_pause_warning"

/** The user's choice of warning: minutes before a pause, or [PAUSE_WARNING_OFF]. */
internal class PauseWarningSettings(
    private val keyValueStore: KeyValueStore,
) {
    fun leadMinutes(): Int = keyValueStore.getString(PREF_PAUSE_WARNING_LEAD)?.toIntOrNull()
        ?.takeIf { it == PAUSE_WARNING_OFF || it in PAUSE_WARNING_LEAD_OPTIONS }
        ?: PAUSE_WARNING_DEFAULT_LEAD

    fun save(minutes: Int) {
        keyValueStore.edit { putString(PREF_PAUSE_WARNING_LEAD, minutes.toString()) }
    }
}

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
    private val settings: PauseWarningSettings,
    private val planner: PauseWarningPlanner,
) {
    fun warn() {
        val lead = settings.leadMinutes()
        if (lead == PAUSE_WARNING_OFF) return
        val now = ZonedDateTime.now(clock)
        val pauseAt = evaluate(now)?.pauseToWarnAbout() ?: return
        if (Duration.between(now.toInstant(), pauseAt) > Duration.ofMinutes(lead.toLong())) return
        if (shownWarning.load() == pauseAt || !canStillPause()) return
        if (notifier.show(pauseAt)) shownWarning.save(pauseAt)
    }

    /** Plans the warning again; one that came due while the profile was paused is shown now. */
    fun profileResumed() {
        planner.plan(evaluate(ZonedDateTime.now(clock))?.pauseToWarnAbout() ?: return)
    }

    /**
     * Called after the lead time changed. A warning shown earlier than the new lead would have
     * shown it is withdrawn, so that it comes again at the new time.
     */
    fun leadChanged() {
        val lead = settings.leadMinutes()
        val shown = shownWarning.load() ?: return
        if (Duration.between(clock.instant(), shown) <= Duration.ofMinutes(lead.toLong())) return
        shownWarning.save(null)
        notifier.dismiss()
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
