package io.github.vyachean.workprofiletoggle.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import io.github.vyachean.workprofiletoggle.ScheduleRuntimeNextActionType
import io.github.vyachean.workprofiletoggle.ScheduleTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

private enum class ScheduleDialog { NONE, RESUME_TIME, PAUSE_TIME, WARNING, CLEAR }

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
                Text(
                    text = scheduleSummary(schedule),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val switchDescription = stringResource(R.string.schedule_switch_description)
            Switch(
                checked = toggle?.action == ScheduleEditorEnableToggleAction.DISABLE,
                onCheckedChange = actions::setScheduleEnabled,
                enabled = toggle != null,
                modifier = Modifier.semantics { contentDescription = switchDescription },
            )
        }

        // A label may wrap in some languages; both tiles then take the taller height.
        Row(modifier = Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeTile(
                label = stringResource(R.string.schedule_resume_label),
                time = schedule.resumeAt,
                onClick = { dialog = ScheduleDialog.RESUME_TIME },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            TimeTile(
                label = stringResource(R.string.schedule_pause_label),
                time = schedule.pauseAt,
                onClick = { dialog = ScheduleDialog.PAUSE_TIME },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }

        DayChips(selected = schedule.activeDays, onChange = actions::setActiveDays)

        WarningRow(schedule.pauseWarningLeadMinutes, onClick = { dialog = ScheduleDialog.WARNING })

        ScheduleProblem(schedule, actions)

        if (schedule.pauseWarningsBlocked) {
            Text(
                stringResource(R.string.pause_warning_blocked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = actions::allowPauseWarnings) {
                Text(stringResource(R.string.pause_warning_allow))
            }
        }

        if (schedule.editor.canClear) {
            TextButton(onClick = { dialog = ScheduleDialog.CLEAR }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.home_screen_clear_schedule_action))
            }
        }
    }

    when (dialog) {
        ScheduleDialog.NONE -> Unit
        ScheduleDialog.RESUME_TIME -> SystemTimePicker(
            title = stringResource(R.string.schedule_set_resume_time),
            initialTime = schedule.editor.resumeInitialTime,
            onConfirm = {
                dialog = ScheduleDialog.NONE
                actions.setResumeTime(it)
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
        ScheduleDialog.PAUSE_TIME -> SystemTimePicker(
            title = stringResource(R.string.schedule_set_pause_time),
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
        ScheduleDialog.CLEAR -> ClearScheduleDialog(
            onConfirm = {
                dialog = ScheduleDialog.NONE
                actions.clearSchedule()
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
    }
}

@Composable
private fun TimeTile(label: String, time: ScheduleTime?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // One line even on narrow screens with a 12-hour clock.
            // Unbounded height keeps the stretched row from shrinking the time: only width limits it.
            BasicText(
                text = formatTime(time),
                modifier = Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true),
                style = MaterialTheme.typography.headlineSmall.copy(color = LocalContentColor.current),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp),
            )
        }
    }
}

@Composable
private fun WarningRow(leadMinutes: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
            Text(
                stringResource(R.string.pause_warning_channel),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(pauseWarningLeadText(leadMinutes), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun DayChips(selected: Set<ScheduleDay>, onChange: (Set<ScheduleDay>) -> Unit) {
    val initials = stringArrayResource(R.array.schedule_day_initials)
    val names = stringArrayResource(R.array.schedule_day_names)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ScheduleDay.entries.forEachIndexed { index, day ->
            val checked = day in selected
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Surface(
                    shape = CircleShape,
                    color = if (checked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (checked) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .padding(2.dp)
                        .widthIn(max = 44.dp)
                        .aspectRatio(1f)
                        .toggleable(value = checked, role = Role.Checkbox) { on ->
                            onChange(if (on) selected + day else selected - day)
                        }
                        .semantics { contentDescription = names[index] },
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = initials[index],
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun scheduleSummary(schedule: HomeScheduleUiState): String {
    val nextAction = schedule.runtimeStatus?.nextAction
    return when (schedule.savedState) {
        HomeScheduleSavedState.NOT_CONFIGURED -> stringResource(R.string.schedule_summary_not_set)
        HomeScheduleSavedState.DISABLED -> stringResource(
            if (schedule.editor.enableToggle == null) {
                R.string.schedule_summary_incomplete
            } else {
                R.string.schedule_summary_off
            },
        )
        HomeScheduleSavedState.BLOCKED_EXACT_ALARM_ACCESS -> stringResource(R.string.schedule_summary_blocked)
        HomeScheduleSavedState.ENABLED -> if (nextAction == null) {
            stringResource(R.string.schedule_summary_on)
        } else {
            val configuration = LocalConfiguration.current
            val day = remember(nextAction.boundary.at, configuration) {
                nextAction.boundary.at.withZoneSameInstant(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("EEEE", configuration.locales[0]))
            }
            val time = formatTime(
                nextAction.boundary.at.withZoneSameInstant(ZoneId.systemDefault())
                    .let { ScheduleTime(it.hour, it.minute) },
            )
            val next = stringResource(
                when (nextAction.type) {
                    ScheduleRuntimeNextActionType.PAUSE_WORK_PROFILE -> R.string.schedule_summary_next_pause
                    ScheduleRuntimeNextActionType.RESUME_WORK_PROFILE -> R.string.schedule_summary_next_resume
                },
                day,
                time,
            )
            val postponement = schedule.runtimeStatus.postponement
            when {
                postponement == null -> next
                postponement.skipped -> stringResource(R.string.schedule_summary_skipped, next)
                else -> stringResource(R.string.schedule_summary_postponed, next)
            }
        }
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
                OutlinedButton(onClick = actions::openExactAlarmSettings) {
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
private fun formatTime(time: ScheduleTime?): String {
    if (time == null) return stringResource(R.string.schedule_time_not_set)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(time, configuration, context) {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, time.hour)
            set(Calendar.MINUTE, time.minute)
        }
        DateFormat.getTimeFormat(context).format(calendar.time)
    }
}
