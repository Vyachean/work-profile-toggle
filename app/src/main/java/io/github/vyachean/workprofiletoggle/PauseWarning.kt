package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

/** How long before a scheduled pause the warning is shown. */
internal val PAUSE_WARNING_LEAD: Duration = Duration.ofMinutes(10)
internal val PAUSE_POSTPONE_STEP: Duration = Duration.ofMinutes(30)

/** Sets or removes the warning for the next scheduled pause. */
internal interface PauseWarningPlanner {
    fun plan(pauseAt: Instant?)
}

internal interface PauseWarningNotifier {
    fun show(pauseAt: Instant)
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
    private val canStillPause: () -> Boolean,
    private val replan: () -> Unit,
    private val clock: Clock,
) {
    fun warn() {
        val now = ZonedDateTime.now(clock)
        val pauseAt = evaluate(now)?.pauseToWarnAbout() ?: return
        if (Duration.between(now.toInstant(), pauseAt) > PAUSE_WARNING_LEAD) return
        if (canStillPause()) notifier.show(pauseAt)
    }

    /** @param pauseAt the pause named in the warning; an outdated warning changes nothing. */
    fun postpone(pauseAt: Instant) = move(pauseAt, skipped = false) { pauseAt.plus(PAUSE_POSTPONE_STEP) }

    fun skipToday(pauseAt: Instant) = move(pauseAt, skipped = true) {
        val zone = clock.zone
        pauseAt.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
    }

    private fun move(pauseAt: Instant, skipped: Boolean, until: () -> Instant) {
        notifier.dismiss()
        val calculation = evaluate(ZonedDateTime.now(clock)) ?: return
        if (calculation.pauseToWarnAbout() != pauseAt) return
        postponementStore.save(
            PausePostponement(
                // Postponing again keeps the pause the schedule planned.
                pauseAt = calculation.postponement?.pauseAt ?: pauseAt,
                until = until(),
                skipped = skipped,
            ),
        )
        replan()
    }

    private fun evaluate(now: ZonedDateTime): WorkProfileScheduleCalculation.Ready? {
        return WorkProfileScheduleCalculator.evaluate(scheduleStore.load(), now, postponementStore.load())
            as? WorkProfileScheduleCalculation.Ready
    }
}
