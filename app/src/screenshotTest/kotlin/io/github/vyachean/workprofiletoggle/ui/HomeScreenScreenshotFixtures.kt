package io.github.vyachean.workprofiletoggle.ui

import androidx.compose.runtime.Composable
import io.github.vyachean.workprofiletoggle.HomeProfileOption
import io.github.vyachean.workprofiletoggle.HomeUiState
import io.github.vyachean.workprofiletoggle.HomeUiStateFactory
import io.github.vyachean.workprofiletoggle.HomeUiStateInput
import io.github.vyachean.workprofiletoggle.PausePostponement
import io.github.vyachean.workprofiletoggle.ScheduleDay
import io.github.vyachean.workprofiletoggle.ScheduleExactAlarmAccessState
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeActionResult
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeFailureCategory
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeProfileStatus
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeRequestedAction
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeResult
import io.github.vyachean.workprofiletoggle.ScheduleTime
import io.github.vyachean.workprofiletoggle.ShizukuAvailability
import io.github.vyachean.workprofiletoggle.WorkProfileSchedule
import java.time.ZoneOffset
import java.time.ZonedDateTime

@Composable
internal fun HomeScreenScreenshotFixture(state: HomeUiState) {
    WorkProfileToggleTheme {
        HomeScreen(
            state = state,
            actions = NoOpHomeScreenActions,
        )
    }
}

internal object HomeScreenScreenshotStates {
    private val now = ZonedDateTime.of(
        2026,
        1,
        2,
        12,
        0,
        0,
        0,
        ZoneOffset.UTC,
    )

    private val activeDays = linkedSetOf(
        ScheduleDay.MONDAY,
        ScheduleDay.TUESDAY,
        ScheduleDay.WEDNESDAY,
        ScheduleDay.THURSDAY,
        ScheduleDay.FRIDAY,
    )

    private val enabledSchedule = WorkProfileSchedule(
        enabled = true,
        pauseAt = ScheduleTime(hour = 18, minute = 0),
        resumeAt = ScheduleTime(hour = 9, minute = 0),
        activeDays = activeDays,
    )

    fun activeEnabled(): HomeUiState {
        return createState()
    }

    fun nightShift(): HomeUiState {
        return createState(
            schedule = enabledSchedule.copy(
                resumeAt = ScheduleTime(hour = 22, minute = 0),
                pauseAt = ScheduleTime(hour = 10, minute = 0),
            ),
            selectedProfileQuietMode = true,
        )
    }

    fun noWorkProfile(): HomeUiState {
        return createState(
            profilesAvailable = false,
            availableProfileCount = 0,
            selectedProfileLabel = null,
            selectedProfileQuietMode = null,
            schedule = WorkProfileSchedule(),
        )
    }

    fun chooseWorkProfile(): HomeUiState {
        return createState(
            availableProfileCount = 2,
            profileOptions = listOf(
                HomeProfileOption(serialNumber = 10, label = "Profile 1"),
                HomeProfileOption(serialNumber = 11, label = "Profile 2"),
            ),
            selectedProfileLabel = null,
            selectedProfileQuietMode = null,
            schedule = WorkProfileSchedule(),
        )
    }

    fun pausedEnabled(): HomeUiState {
        return createState(selectedProfileQuietMode = true)
    }

    fun profileStateUnknown(): HomeUiState {
        return createState(selectedProfileQuietMode = null)
    }

    fun incompleteSchedule(): HomeUiState {
        return createState(
            schedule = WorkProfileSchedule(
                enabled = false,
                pauseAt = ScheduleTime(hour = 18, minute = 0),
                resumeAt = ScheduleTime(hour = 9, minute = 0),
                activeDays = emptySet(),
            ),
        )
    }

    /** What a new install offers: nothing saved yet, ready to be turned on. */
    fun newInstall(): HomeUiState {
        return createState(schedule = WorkProfileSchedule(), selectedProfileQuietMode = true)
    }

    fun disabledSchedule(): HomeUiState {
        return createState(schedule = enabledSchedule.copy(enabled = false))
    }

    fun setupRequired(shizuku: ShizukuAvailability = ShizukuAvailability.NOT_INSTALLED): HomeUiState {
        return createState(
            permissionGranted = false,
            shizuku = shizuku,
            schedule = WorkProfileSchedule(),
        )
    }

    fun exactAlarmBlocked(): HomeUiState {
        return createState(
            exactAlarmAccessState = ScheduleExactAlarmAccessState.MISSING,
            runtimeResult = failedRuntimeResult(
                failureCategory = ScheduleRuntimeFailureCategory.EXACT_ALARM_ACCESS_MISSING,
                actionResult = ScheduleRuntimeActionResult.BLOCKED,
            ),
        )
    }

    fun androidRequestRejected(): HomeUiState {
        return createState(
            runtimeResult = failedRuntimeResult(
                failureCategory = ScheduleRuntimeFailureCategory.ANDROID_REQUEST_REJECTED,
                actionResult = ScheduleRuntimeActionResult.FAILED,
            ),
        )
    }

    fun postponedWithWarningsBlocked(): HomeUiState {
        // 2026-01-02 18:10, the 18:00 pause was postponed to 18:30.
        val pauseAt = now.withHour(18)
        return createState(
            at = pauseAt.plusMinutes(10),
            pausePostponement = PausePostponement(
                pauseAt = pauseAt.toInstant(),
                until = pauseAt.plusMinutes(30).toInstant(),
                skipped = false,
            ),
            pauseWarningsAllowed = false,
        )
    }

    private fun createState(
        profilesAvailable: Boolean = true,
        availableProfileCount: Int = 1,
        selectedProfileLabel: String? = "Work",
        selectedProfileQuietMode: Boolean? = false,
        permissionGranted: Boolean = true,
        schedule: WorkProfileSchedule = enabledSchedule,
        exactAlarmAccessState: ScheduleExactAlarmAccessState = ScheduleExactAlarmAccessState.GRANTED,
        runtimeResult: ScheduleRuntimeResult? = null,
        profileOptions: List<HomeProfileOption> = emptyList(),
        at: ZonedDateTime = now,
        pausePostponement: PausePostponement? = null,
        pauseWarningsAllowed: Boolean = true,
        shizuku: ShizukuAvailability = ShizukuAvailability.NOT_INSTALLED,
    ): HomeUiState {
        return HomeUiStateFactory.from(
            input = HomeUiStateInput(
                profilesAvailable = profilesAvailable,
                availableProfileCount = availableProfileCount,
                selectedProfileLabel = selectedProfileLabel,
                selectedProfileQuietMode = selectedProfileQuietMode,
                permissionGranted = permissionGranted,
                schedule = schedule,
                exactAlarmAccessState = exactAlarmAccessState,
                scheduleRuntimeResult = runtimeResult,
                profileOptions = profileOptions,
                pausePostponement = pausePostponement,
                pauseWarningsAllowed = pauseWarningsAllowed,
                shizuku = shizuku,
            ),
            now = at,
        )
    }

    private fun failedRuntimeResult(
        failureCategory: ScheduleRuntimeFailureCategory,
        actionResult: ScheduleRuntimeActionResult,
    ): ScheduleRuntimeResult {
        return ScheduleRuntimeResult(
            triggerTime = now,
            expectedState = null,
            selectedProfileStatus = ScheduleRuntimeProfileStatus.NOT_CHECKED,
            requestedAction = ScheduleRuntimeRequestedAction.NONE,
            actionResult = actionResult,
            finalStateConfirmed = false,
            nextBoundary = null,
            failureCategory = failureCategory,
        )
    }
}
