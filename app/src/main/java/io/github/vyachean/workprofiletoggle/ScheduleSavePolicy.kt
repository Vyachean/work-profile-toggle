package io.github.vyachean.workprofiletoggle

internal object ScheduleSavePolicy {
    fun normalizeForSave(schedule: WorkProfileSchedule): WorkProfileSchedule {
        return if (isComplete(schedule)) {
            schedule
        } else {
            schedule.copy(enabled = false)
        }
    }

    fun isComplete(schedule: WorkProfileSchedule): Boolean {
        return schedule.pauseAt != null &&
            schedule.resumeAt != null &&
            // Work hours that start and end at the same time are no hours at all.
            schedule.pauseAt != schedule.resumeAt &&
            schedule.activeDays.isNotEmpty()
    }
}
