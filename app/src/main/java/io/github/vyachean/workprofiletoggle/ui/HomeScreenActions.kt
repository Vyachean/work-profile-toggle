package io.github.vyachean.workprofiletoggle.ui

import io.github.vyachean.workprofiletoggle.QuietModeAction
import io.github.vyachean.workprofiletoggle.ScheduleDay
import io.github.vyachean.workprofiletoggle.ScheduleTime

internal interface HomeScreenActions {
    fun checkAgain()
    fun pauseWorkProfile()
    fun resumeWorkProfile()
    fun selectProfile(serialNumber: Long)
    fun copySetupText()
    fun grantWithShizuku()
    fun openShizuku()
    fun openLink(url: String)
    fun setPauseTime(time: ScheduleTime)
    fun setResumeTime(time: ScheduleTime)
    fun setActiveDays(days: Set<ScheduleDay>)
    fun setScheduleEnabled(enabled: Boolean)

    /** True while a time is being picked, so earlier edits are not applied meanwhile. */
    fun holdScheduleEdits(hold: Boolean)
    fun openExactAlarmSettings()
    fun setPauseWarningLead(minutes: Int)
    fun allowPauseWarnings()
    fun clearSchedule()
    fun copyScheduleDiagnostics()
    fun runProfileAction(profileIndex: Int, action: QuietModeAction)
    fun messageShown()
}
