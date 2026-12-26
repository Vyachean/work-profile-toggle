package io.github.vyachean.workprofiletoggle

private const val PREF_SCHEDULE_ENABLED = "schedule_enabled"
private const val PREF_SCHEDULE_PAUSE_AT = "schedule_pause_at"
private const val PREF_SCHEDULE_RESUME_AT = "schedule_resume_at"
private const val PREF_SCHEDULE_ACTIVE_DAYS = "schedule_active_days"

internal class WorkProfileScheduleStore(
    private val keyValueStore: KeyValueStore,
) {
    fun load(): WorkProfileSchedule {
        val defaults = WorkProfileSchedule()
        return WorkProfileSchedule(
            enabled = keyValueStore.getBoolean(PREF_SCHEDULE_ENABLED, false),
            pauseAt = time(PREF_SCHEDULE_PAUSE_AT, defaults.pauseAt),
            resumeAt = time(PREF_SCHEDULE_RESUME_AT, defaults.resumeAt),
            activeDays = ScheduleDay.fromStorageValues(
                keyValueStore.getStringSet(PREF_SCHEDULE_ACTIVE_DAYS),
            ),
        )
    }

    /** A time never saved is the default one; an unreadable one stays unset, so nothing runs on a guess. */
    private fun time(key: String, default: ScheduleTime?): ScheduleTime? {
        val stored = keyValueStore.getString(key) ?: return default
        return ScheduleTime.fromStorageValue(stored)
    }

    fun save(schedule: WorkProfileSchedule) {
        keyValueStore.edit {
            putBoolean(PREF_SCHEDULE_ENABLED, schedule.enabled)
            putString(PREF_SCHEDULE_PAUSE_AT, schedule.pauseAt?.toStorageValue().orEmpty())
            putString(PREF_SCHEDULE_RESUME_AT, schedule.resumeAt?.toStorageValue().orEmpty())
            putStringSet(
                PREF_SCHEDULE_ACTIVE_DAYS,
                schedule.activeDays.map { day -> day.name }.toSet(),
            )
        }
    }
}
