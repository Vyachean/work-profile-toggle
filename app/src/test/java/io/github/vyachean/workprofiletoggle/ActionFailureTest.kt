package io.github.vyachean.workprofiletoggle

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionFailureTest {
    private val results = ScheduleRuntimeResultStore(InMemoryKeyValueStore())
    private val now = ZonedDateTime.of(2026, 1, 2, 12, 0, 0, 0, ZoneId.of("UTC"))
    private val failed = ScheduleRuntimeResult(
        triggerTime = now,
        expectedState = WorkProfileScheduleExpectedState.ACTIVE,
        selectedProfileStatus = ScheduleRuntimeProfileStatus.SELECTED,
        requestedAction = ScheduleRuntimeRequestedAction.ACTIVATE_WORK_PROFILE,
        actionResult = ScheduleRuntimeActionResult.FAILED,
        finalStateConfirmed = false,
        nextBoundary = WorkProfileScheduleBoundary(now.plusHours(6), WorkProfileScheduleExpectedState.PAUSED),
        failureCategory = ScheduleRuntimeFailureCategory.CREDENTIAL_REQUIRED,
    )

    @Test
    fun aChangeByHandForgetsWhyTheScheduledOneFailed() {
        results.save(failed)

        results.clearActionFailure()

        assertNull(results.load()?.failureCategory)
    }

    @Test
    fun aMissingAlarmIsNotForgotten() {
        results.save(failed.copy(nextBoundary = null))

        results.clearActionFailure()

        assertEquals(ScheduleRuntimeFailureCategory.CREDENTIAL_REQUIRED, results.load()?.failureCategory)
    }
}
