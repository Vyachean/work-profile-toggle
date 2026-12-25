package io.github.vyachean.workprofiletoggle

import java.time.ZonedDateTime

/** What the status card says about the work hours: how the profile is now and until when. */
internal data class ScheduleStatus(
    val kind: Kind,
    val until: ZonedDateTime,
) {
    enum class Kind {
        WORKING,
        PAUSED,
        /** On outside the work hours, because someone resumed it. */
        RESUMED_BY_HAND,
        /** Paused inside the work hours, because someone paused it. */
        PAUSED_BY_HAND,
        POSTPONED,
        SKIPPED,
    }

    companion object {
        /** A work week of boundaries always holds one of each kind. */
        private const val BOUNDARIES_TO_LOOK_AHEAD = 4

        fun from(
            schedule: WorkProfileSchedule,
            paused: Boolean,
            postponement: PausePostponement?,
            now: ZonedDateTime,
        ): ScheduleStatus? {
            val current = WorkProfileScheduleCalculator.evaluate(schedule, now, postponement)
                as? WorkProfileScheduleCalculation.Ready ?: return null
            val actual = if (paused) {
                WorkProfileScheduleExpectedState.PAUSED
            } else {
                WorkProfileScheduleExpectedState.ACTIVE
            }

            // The profile stays as it is until the first boundary that asks for the other state.
            var boundary = current.nextBoundary
            repeat(BOUNDARIES_TO_LOOK_AHEAD) {
                if (boundary.expectedState == actual) {
                    boundary = (
                        WorkProfileScheduleCalculator.evaluate(schedule, boundary.at)
                            as WorkProfileScheduleCalculation.Ready
                        ).nextBoundary
                }
            }

            val postponed = current.postponement
            val kind = when {
                current.expectedState != actual ->
                    if (paused) Kind.PAUSED_BY_HAND else Kind.RESUMED_BY_HAND
                paused -> Kind.PAUSED
                postponed == null -> Kind.WORKING
                postponed.skipped -> Kind.SKIPPED
                else -> Kind.POSTPONED
            }
            return ScheduleStatus(kind, boundary.at)
        }
    }
}
