package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime

/** Held while the schedule is edited or applied, so a screen and an alarm never act at once. */
internal val SCHEDULE_LOCK = Any()

private const val PREF_STATE_BEFORE_EDIT = "schedule_state_before_edit"
private const val PREF_DRAFT_RESUME_AT = "schedule_draft_resume_at"
private const val PREF_DRAFT_PAUSE_AT = "schedule_draft_pause_at"
private const val PREF_DRAFT_ACTIVE_DAYS = "schedule_draft_active_days"
private const val NO_STATE = "NONE"

/**
 * Edits the work hours. An edit is saved and its alarm planned at once; [applyPending] switches
 * the profile later, so that half finished edits do not close work apps. A postponed pause
 * survives edits that end up keeping the pause it was made from, and is discarded otherwise.
 */
internal class ScheduleChange(
    private val keyValueStore: KeyValueStore,
    private val scheduleStore: WorkProfileScheduleStore,
    private val postponementStore: PausePostponementStore,
    private val replan: () -> ScheduleBoundaryPlanResult,
    private val applyNow: ScheduleBoundaryHandler,
    /** For edits finished while the app is not on screen: must not ask to unlock the profile. */
    private val applyInBackground: ScheduleBoundaryHandler,
    private val clock: Clock,
) {
    /**
     * Hours that cannot run yet (start and end at the same time, or no day chosen) are kept
     * here, and the saved ones stay as they are.
     */
    fun draft(): WorkProfileSchedule? {
        val start = ScheduleTime.fromStorageValue(keyValueStore.getString(PREF_DRAFT_RESUME_AT)) ?: return null
        val end = ScheduleTime.fromStorageValue(keyValueStore.getString(PREF_DRAFT_PAUSE_AT)) ?: return null
        return scheduleStore.load().copy(
            resumeAt = start,
            pauseAt = end,
            activeDays = ScheduleDay.fromStorageValues(keyValueStore.getStringSet(PREF_DRAFT_ACTIVE_DAYS)),
        )
    }

    fun edit(change: (WorkProfileSchedule) -> WorkProfileSchedule) = synchronized(SCHEDULE_LOCK) {
        val saved = scheduleStore.load()
        val edited = change(draft() ?: saved)
        val sameTimes = edited.resumeAt != null && edited.resumeAt == edited.pauseAt
        val noDays = saved.enabled && edited.activeDays.isEmpty()
        if (sameTimes || noDays) {
            saveDraft(edited)
            // The switch still works on the saved hours while a draft waits.
            if (edited.enabled != saved.enabled) save(saved.copy(enabled = edited.enabled))
            return@synchronized
        }
        clearDraft()
        // Hours that never ran, saved by an older version, do not start by themselves once fixed.
        val neverRan = saved.resumeAt != null && saved.resumeAt == saved.pauseAt
        save(ScheduleSavePolicy.normalizeForSave(if (neverRan) edited.copy(enabled = false) else edited))
    }

    /**
     * Switches the profile if the edits since the last call changed what the hours ask for right
     * now. Otherwise a choice made by hand stays.
     */
    fun applyPending(inBackground: Boolean = false) = synchronized(SCHEDULE_LOCK) {
        val before = keyValueStore.getString(PREF_STATE_BEFORE_EDIT) ?: return@synchronized
        settle()
        // Without a planned alarm the profile would be switched and never switched back.
        if (replan() !is ScheduleBoundaryPlanResult.Scheduled) return@synchronized
        if (expectedState() != before) (if (inBackground) applyInBackground else applyNow).handleBoundary()
    }

    /**
     * Ends the waiting without switching anything: an alarm or a choice made by hand has
     * decided the profile's state since the edit.
     */
    fun settle() = synchronized(SCHEDULE_LOCK) {
        if (keyValueStore.getString(PREF_STATE_BEFORE_EDIT) == null) return@synchronized
        keyValueStore.edit { remove(PREF_STATE_BEFORE_EDIT) }
        val postponement = postponementStore.load() ?: return@synchronized
        if (!hasPauseAt(scheduleStore.load(), postponement.pauseAt)) postponementStore.clear()
    }

    fun discard() = synchronized(SCHEDULE_LOCK) {
        clearDraft()
        keyValueStore.edit { remove(PREF_STATE_BEFORE_EDIT) }
    }

    private fun save(schedule: WorkProfileSchedule) {
        if (keyValueStore.getString(PREF_STATE_BEFORE_EDIT) == null) {
            val before = expectedState()
            keyValueStore.edit { putString(PREF_STATE_BEFORE_EDIT, before) }
        }
        scheduleStore.save(schedule)
        replan()
    }

    private fun expectedState(): String =
        ready(scheduleStore.load(), ZonedDateTime.now(clock), postponementStore.load())?.expectedState?.name
            ?: NO_STATE

    private fun saveDraft(schedule: WorkProfileSchedule) {
        keyValueStore.edit {
            putString(PREF_DRAFT_RESUME_AT, schedule.resumeAt?.toStorageValue())
            putString(PREF_DRAFT_PAUSE_AT, schedule.pauseAt?.toStorageValue())
            putStringSet(PREF_DRAFT_ACTIVE_DAYS, schedule.activeDays.map { it.name }.toSet())
        }
    }

    private fun clearDraft() {
        keyValueStore.edit {
            remove(PREF_DRAFT_RESUME_AT)
            remove(PREF_DRAFT_PAUSE_AT)
            remove(PREF_DRAFT_ACTIVE_DAYS)
        }
    }

    private fun hasPauseAt(schedule: WorkProfileSchedule, pauseAt: Instant): Boolean {
        val next = ready(schedule, pauseAt.minusSeconds(1).atZone(clock.zone))?.nextBoundary ?: return false
        return next.expectedState == WorkProfileScheduleExpectedState.PAUSED && next.at.toInstant() == pauseAt
    }

    private fun ready(
        schedule: WorkProfileSchedule,
        at: ZonedDateTime,
        postponement: PausePostponement? = null,
    ): WorkProfileScheduleCalculation.Ready? {
        return WorkProfileScheduleCalculator.evaluate(schedule, at, postponement)
            as? WorkProfileScheduleCalculation.Ready
    }
}
