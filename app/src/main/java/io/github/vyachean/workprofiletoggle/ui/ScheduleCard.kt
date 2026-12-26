package io.github.vyachean.workprofiletoggle.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vyachean.workprofiletoggle.HomeScheduleSavedState
import io.github.vyachean.workprofiletoggle.HomeScheduleUiState
import io.github.vyachean.workprofiletoggle.R
import io.github.vyachean.workprofiletoggle.ScheduleDay
import io.github.vyachean.workprofiletoggle.ScheduleEditorEnableToggleAction
import io.github.vyachean.workprofiletoggle.ScheduleExactAlarmAccessState
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeIssue
import io.github.vyachean.workprofiletoggle.ScheduleTime
import java.util.Calendar

private const val STACKED_FONT_SCALE = 1.3f

private enum class ScheduleDialog { NONE, RESUME_TIME, PAUSE_TIME, WARNING }

@Composable
internal fun ScheduleCard(
    schedule: HomeScheduleUiState,
    actions: HomeScreenActions,
    modifier: Modifier = Modifier,
) {
    var dialog by rememberSaveable { mutableStateOf(ScheduleDialog.NONE) }
    val toggle = schedule.editor.enableToggle

    SectionCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.titleLarge)
                scheduleSummary(schedule)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val switchDescription = stringResource(R.string.schedule_switch_description)
            val on = toggle?.action == ScheduleEditorEnableToggleAction.DISABLE
            Switch(
                checked = on,
                thumbContent = if (on) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
                onCheckedChange = actions::setScheduleEnabled,
                enabled = toggle != null,
                modifier = Modifier.semantics { contentDescription = switchDescription },
            )
        }

        WorkHours(
            start = schedule.editor.resumeInitialTime,
            end = schedule.editor.pauseInitialTime,
            onStartClick = { dialog = ScheduleDialog.RESUME_TIME },
            onEndClick = { dialog = ScheduleDialog.PAUSE_TIME },
        )

        DayChips(selected = schedule.activeDays, onChange = actions::setActiveDays)

        Text(
            stringResource(R.string.work_hours_outside),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        WarningRow(schedule.pauseWarningLeadMinutes, onClick = { dialog = ScheduleDialog.WARNING })

        ScheduleProblem(schedule, actions)

        if (schedule.pauseWarningsBlocked) {
            Text(
                stringResource(R.string.pause_warning_blocked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = actions::allowPauseWarnings) {
                Text(stringResource(R.string.pause_warning_allow))
            }
        }
    }

    if (dialog == ScheduleDialog.RESUME_TIME || dialog == ScheduleDialog.PAUSE_TIME) {
        DisposableEffect(Unit) {
            actions.holdScheduleEdits(true)
            onDispose { actions.holdScheduleEdits(false) }
        }
    }

    when (dialog) {
        ScheduleDialog.NONE -> Unit
        ScheduleDialog.RESUME_TIME -> WorkTimePicker(
            title = stringResource(R.string.work_hours_start),
            initialTime = schedule.editor.resumeInitialTime,
            onConfirm = {
                dialog = ScheduleDialog.NONE
                actions.setResumeTime(it)
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
        ScheduleDialog.PAUSE_TIME -> WorkTimePicker(
            title = stringResource(R.string.work_hours_end),
            initialTime = schedule.editor.pauseInitialTime,
            onConfirm = {
                dialog = ScheduleDialog.NONE
                actions.setPauseTime(it)
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
        ScheduleDialog.WARNING -> PauseWarningDialog(
            selected = schedule.pauseWarningLeadMinutes,
            onSelect = {
                dialog = ScheduleDialog.NONE
                actions.setPauseWarningLead(it)
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
    }
}

/** One block for one interval: the start above the end. */
@Composable
private fun WorkHours(start: ScheduleTime, end: ScheduleTime, onStartClick: () -> Unit, onEndClick: () -> Unit) {
    val nextDay = end.hour * 60 + end.minute < start.hour * 60 + start.minute
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        TimeRow(stringResource(R.string.work_hours_start), start, index = 0, onStartClick)
        TimeRow(
            stringResource(if (nextDay) R.string.work_hours_end_next_day else R.string.work_hours_end),
            end,
            index = 1,
            onEndClick,
        )
    }
}

@Composable
private fun TimeRow(label: String, time: ScheduleTime, index: Int, onClick: () -> Unit) {
    // Large text leaves no room for the time beside its label, so it goes underneath.
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val value: @Composable () -> Unit = {
        Text(
            formatTime(time),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = 2),
        colors = rowColors(),
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        overlineContent = if (stacked) ({ Text(label) }) else null,
        trailingContent = if (stacked) null else value,
    ) { if (stacked) value() else Text(label) }
}

/** The rows sit on a card, so they are one tone above it. */
@Composable
private fun rowColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
)

@Composable
private fun WarningRow(leadMinutes: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        colors = rowColors(),
        modifier = Modifier.fillMaxWidth(),
        overlineContent = { Text(stringResource(R.string.pause_warning_channel)) },
    ) { Text(pauseWarningLeadText(leadMinutes)) }
}

@Composable
private fun DayChips(selected: Set<ScheduleDay>, onChange: (Set<ScheduleDay>) -> Unit) {
    val initials = stringArrayResource(R.array.schedule_day_initials)
    val names = stringArrayResource(R.array.schedule_day_names)
    // A connected group: the days are one choice with several answers.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        ScheduleDay.entries.forEachIndexed { index, day ->
            val checked = day in selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { on -> onChange(if (on) selected + day else selected - day) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    ScheduleDay.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.weight(1f).semantics {
                    role = Role.Checkbox
                    contentDescription = names[index]
                },
            ) {
                // Two letters shrink to fit when the text is set large.
                BasicText(
                    text = initials[index],
                    modifier = Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.labelLarge.copy(color = LocalContentColor.current),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                )
            }
        }
    }
}

/** Says why the work hours are not running. While they run, the status card says until when. */
@Composable
private fun scheduleSummary(schedule: HomeScheduleUiState): String? {
    val start = schedule.resumeAt
    if (start != null && start == schedule.pauseAt) return stringResource(R.string.home_screen_issue_schedule_invalid)
    val noDays = schedule.savedState == HomeScheduleSavedState.ENABLED && schedule.activeDays.isEmpty()
    if (noDays) return stringResource(R.string.schedule_summary_incomplete)
    return when (schedule.savedState) {
        HomeScheduleSavedState.NOT_CONFIGURED -> stringResource(R.string.schedule_summary_off)
        HomeScheduleSavedState.DISABLED -> stringResource(
            if (schedule.editor.enableToggle == null) {
                R.string.schedule_summary_incomplete
            } else {
                R.string.schedule_summary_off
            },
        )
        HomeScheduleSavedState.BLOCKED_EXACT_ALARM_ACCESS -> stringResource(R.string.schedule_summary_blocked)
        HomeScheduleSavedState.ENABLED -> null
    }
}

@Composable
private fun ScheduleProblem(schedule: HomeScheduleUiState, actions: HomeScreenActions) {
    val alarmMissing = schedule.configured &&
        schedule.exactAlarmAccessState == ScheduleExactAlarmAccessState.MISSING
    val issue = schedule.runtimeStatus?.issue
    if (!alarmMissing && issue == null) return

    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (alarmMissing) {
                    stringResource(R.string.schedule_exact_alarm_missing_description)
                } else {
                    stringResource(issueText(requireNotNull(issue)))
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (alarmMissing) {
                OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = actions::openExactAlarmSettings) {
                    Text(
                        stringResource(R.string.schedule_allow_alarms),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

private fun issueText(issue: ScheduleRuntimeIssue): Int = when (issue) {
    ScheduleRuntimeIssue.PENDING -> R.string.home_screen_issue_pending
    ScheduleRuntimeIssue.SCHEDULE_DISABLED -> R.string.home_screen_issue_schedule_disabled
    ScheduleRuntimeIssue.SCHEDULE_INCOMPLETE -> R.string.home_screen_issue_schedule_incomplete
    ScheduleRuntimeIssue.SCHEDULE_INVALID -> R.string.home_screen_issue_schedule_invalid
    ScheduleRuntimeIssue.SELECTED_PROFILE_MISSING -> R.string.home_screen_issue_selected_profile_missing
    ScheduleRuntimeIssue.WORK_PROFILE_UNAVAILABLE -> R.string.home_screen_issue_work_profile_unavailable
    ScheduleRuntimeIssue.PERMISSION_MISSING -> R.string.home_screen_issue_permission_missing
    ScheduleRuntimeIssue.CREDENTIAL_REQUIRED -> R.string.home_screen_issue_credential_required
    ScheduleRuntimeIssue.ANDROID_REQUEST_REJECTED -> R.string.home_screen_issue_android_request_rejected
    ScheduleRuntimeIssue.EXACT_ALARM_ACCESS_MISSING -> R.string.home_screen_issue_exact_alarm_access_missing
    ScheduleRuntimeIssue.RUNTIME_EXCEPTION -> R.string.home_screen_issue_runtime_exception
}

@Composable
private fun formatTime(time: ScheduleTime): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(time, configuration, context) { formatClockTime(context, time.hour, time.minute) }
}

/** The phone's own 12 or 24 hour format. */
internal fun formatClockTime(context: Context, hour: Int, minute: Int): String {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return DateFormat.getTimeFormat(context).format(calendar.time)
}
