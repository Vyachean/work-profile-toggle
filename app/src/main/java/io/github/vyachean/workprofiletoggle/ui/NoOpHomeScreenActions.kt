package io.github.vyachean.workprofiletoggle.ui

import io.github.vyachean.workprofiletoggle.QuietModeAction
import io.github.vyachean.workprofiletoggle.ScheduleDay
import io.github.vyachean.workprofiletoggle.ScheduleTime

internal object NoOpHomeScreenActions : HomeScreenActions {
    override fun checkAgain() = Unit
    override fun pauseWorkProfile() = Unit
    override fun resumeWorkProfile() = Unit
    override fun selectProfile(serialNumber: Long) = Unit
    override fun copySetupText() = Unit
    override fun grantWithShizuku() = Unit
    override fun openShizuku() = Unit
    override fun openLink(url: String) = Unit
    override fun setPauseTime(time: ScheduleTime) = Unit
    override fun setResumeTime(time: ScheduleTime) = Unit
    override fun setActiveDays(days: Set<ScheduleDay>) = Unit
    override fun holdScheduleEdits(hold: Boolean) = Unit

    override fun setScheduleEnabled(enabled: Boolean) = Unit
    override fun openExactAlarmSettings() = Unit
    override fun setPauseWarningLead(minutes: Int) = Unit
    override fun allowPauseWarnings() = Unit
    override fun clearSchedule() = Unit
    override fun copyScheduleDiagnostics() = Unit
    override fun runProfileAction(profileIndex: Int, action: QuietModeAction) = Unit
    override fun messageShown() = Unit
}
