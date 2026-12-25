package io.github.vyachean.workprofiletoggle

import java.time.ZonedDateTime

internal data class HomeUiState(
    val primary: HomePrimaryState,
    val setup: HomeSetupState,
    val schedule: HomeScheduleUiState,
)

internal enum class HomePrimaryState {
    NO_WORK_PROFILE,
    CHOOSE_WORK_PROFILE,
    SETUP_REQUIRED,
    WORK_PROFILE_PAUSED,
    WORK_PROFILE_ACTIVE,
    WORK_PROFILE_UNKNOWN,
}

internal data class HomeSetupState(
    val ready: Boolean,
    val profileFound: Boolean,
    val selectedProfileLabel: String?,
    val permissionGranted: Boolean,
    val profileOptions: List<HomeProfileOption> = emptyList(),
    val shizuku: ShizukuAvailability = ShizukuAvailability.NOT_INSTALLED,
)

internal data class HomeProfileOption(
    val serialNumber: Long,
    val label: String,
)

internal data class HomeScheduleUiState(
    val configured: Boolean,
    val savedState: HomeScheduleSavedState,
    val pauseAt: ScheduleTime?,
    val resumeAt: ScheduleTime?,
    val activeDays: Set<ScheduleDay>,
    val exactAlarmAccessState: ScheduleExactAlarmAccessState,
    val runtimeStatus: ScheduleRuntimeStatusSummary?,
    val canCopyDiagnostics: Boolean,
    val editor: ScheduleEditorUiState,
    val pauseWarningsBlocked: Boolean = false,
    val pauseWarningLeadMinutes: Int = PAUSE_WARNING_DEFAULT_LEAD,
    val status: ScheduleStatus? = null,
)

internal enum class HomeScheduleSavedState {
    NOT_CONFIGURED,
    ENABLED,
    DISABLED,
    BLOCKED_EXACT_ALARM_ACCESS,
}

internal data class HomeUiStateInput(
    val profilesAvailable: Boolean,
    val availableProfileCount: Int,
    val selectedProfileLabel: String?,
    val selectedProfileQuietMode: Boolean?,
    val permissionGranted: Boolean,
    val schedule: WorkProfileSchedule,
    val exactAlarmAccessState: ScheduleExactAlarmAccessState,
    val scheduleRuntimeResult: ScheduleRuntimeResult?,
    val profileOptions: List<HomeProfileOption> = emptyList(),
    val shizuku: ShizukuAvailability = ShizukuAvailability.NOT_INSTALLED,
    val pausePostponement: PausePostponement? = null,
    val pauseWarningsAllowed: Boolean = true,
    val pauseWarningLeadMinutes: Int = PAUSE_WARNING_DEFAULT_LEAD,
    /** Hours being edited that cannot be saved yet. */
    val draft: WorkProfileSchedule? = null,
)

internal object HomeUiStateFactory {
    fun from(input: HomeUiStateInput, now: ZonedDateTime): HomeUiState {
        return HomeUiState(
            primary = primaryState(input),
            setup = setupState(input),
            schedule = scheduleState(input, now),
        )
    }

    private fun primaryState(input: HomeUiStateInput): HomePrimaryState {
        return when {
            !input.profilesAvailable || input.availableProfileCount == 0 -> HomePrimaryState.NO_WORK_PROFILE
            input.selectedProfileLabel == null -> HomePrimaryState.CHOOSE_WORK_PROFILE
            !input.permissionGranted -> HomePrimaryState.SETUP_REQUIRED
            input.selectedProfileQuietMode == true -> HomePrimaryState.WORK_PROFILE_PAUSED
            input.selectedProfileQuietMode == false -> HomePrimaryState.WORK_PROFILE_ACTIVE
            else -> HomePrimaryState.WORK_PROFILE_UNKNOWN
        }
    }

    private fun setupState(input: HomeUiStateInput): HomeSetupState {
        return HomeSetupState(
            ready = input.selectedProfileLabel != null && input.permissionGranted && input.profilesAvailable,
            profileFound = input.availableProfileCount > 0,
            selectedProfileLabel = input.selectedProfileLabel,
            permissionGranted = input.permissionGranted,
            profileOptions = input.profileOptions,
            shizuku = input.shizuku,
        )
    }

    private fun scheduleState(input: HomeUiStateInput, now: ZonedDateTime): HomeScheduleUiState {
        val shown = input.draft ?: input.schedule
        val configured = input.schedule != WorkProfileSchedule() || input.draft != null
        val savedState = savedState(input.schedule, input.exactAlarmAccessState, configured)
        val paused = input.selectedProfileQuietMode
        var runtimeStatus = ScheduleRuntimeStatusSummary.from(
            schedule = input.schedule,
            result = input.scheduleRuntimeResult,
            now = now,
            postponement = input.pausePostponement,
        )
        // The profile is on again, so there is nothing left to unlock.
        if (runtimeStatus?.issue == ScheduleRuntimeIssue.CREDENTIAL_REQUIRED && paused == false) {
            runtimeStatus = runtimeStatus.copy(issue = null)
        }
        val status = if (savedState == HomeScheduleSavedState.ENABLED && paused != null && input.permissionGranted) {
            ScheduleStatus.from(input.schedule, paused, input.pausePostponement, now)
        } else {
            null
        }
        val byHand = status?.kind == ScheduleStatus.Kind.PAUSED_BY_HAND ||
            status?.kind == ScheduleStatus.Kind.RESUMED_BY_HAND
        return HomeScheduleUiState(
            configured = configured,
            savedState = savedState,
            pauseAt = shown.pauseAt,
            resumeAt = shown.resumeAt,
            activeDays = shown.activeDays,
            exactAlarmAccessState = input.exactAlarmAccessState,
            runtimeStatus = runtimeStatus,
            // A failed change is not a choice somebody made; the card explains it instead.
            status = status.takeUnless { byHand && runtimeStatus?.issue != null },
            canCopyDiagnostics = configured,
            // The switch belongs to the saved hours, the times offered to the ones on screen.
            editor = ScheduleEditorUiStateFactory.from(input.schedule).let { editor ->
                val offered = ScheduleEditorUiStateFactory.from(shown)
                editor.copy(
                    pauseInitialTime = offered.pauseInitialTime,
                    resumeInitialTime = offered.resumeInitialTime,
                    canClear = configured,
                )
            },
            pauseWarningsBlocked = input.schedule.enabled && !input.pauseWarningsAllowed &&
                input.pauseWarningLeadMinutes != PAUSE_WARNING_OFF,
            pauseWarningLeadMinutes = input.pauseWarningLeadMinutes,
        )
    }

    private fun savedState(
        schedule: WorkProfileSchedule,
        exactAlarmAccessState: ScheduleExactAlarmAccessState,
        configured: Boolean,
    ): HomeScheduleSavedState {
        return when {
            !configured -> HomeScheduleSavedState.NOT_CONFIGURED
            schedule.enabled && exactAlarmAccessState == ScheduleExactAlarmAccessState.MISSING -> HomeScheduleSavedState.BLOCKED_EXACT_ALARM_ACCESS
            schedule.enabled -> HomeScheduleSavedState.ENABLED
            else -> HomeScheduleSavedState.DISABLED
        }
    }
}
