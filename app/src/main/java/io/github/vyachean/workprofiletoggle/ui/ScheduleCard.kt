package io.github.vyachean.workprofiletoggle.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
                scheduleSummary(schedule)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val switchDescription = stringResource(R.string.schedule_switch_description)
            Switch(
                checked = toggle?.action == ScheduleEditorEnableToggleAction.DISABLE,
                onCheckedChange = actions::setScheduleEnabled,
                enabled = toggle != null,
                modifier = Modifier.semantics { contentDescription = switchDescription },
            )
        }

        WorkHours(
            start = schedule.resumeAt,
            end = schedule.pauseAt,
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

    if (dialog == ScheduleDialog.RESUME_TIME || dialog == ScheduleDialog.PAUSE_TIME) {
        DisposableEffect(Unit) {
            actions.holdScheduleEdits(true)
            onDispose { actions.holdScheduleEdits(false) }
        }
    }

    when (dialog) {
        ScheduleDialog.NONE -> Unit
        ScheduleDialog.RESUME_TIME -> SystemTimePicker(
            title = stringResource(R.string.work_hours_start),
            initialTime = schedule.editor.resumeInitialTime,
            onConfirm = {
                dialog = ScheduleDialog.NONE
                actions.setResumeTime(it)
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
        ScheduleDialog.PAUSE_TIME -> SystemTimePicker(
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
        ScheduleDialog.CLEAR -> ClearScheduleDialog(
            onConfirm = {
                dialog = ScheduleDialog.NONE
                actions.clearSchedule()
            },
            onDismiss = { dialog = ScheduleDialog.NONE },
        )
    }
}

/** One block for one interval: it starts on the left and ends on the right. */
@Composable
private fun WorkHours(start: ScheduleTime?, end: ScheduleTime?, onStartClick: () -> Unit, onEndClick: () -> Unit) {
    val nextDay = start != null && end != null &&
        end.hour * 60 + end.minute < start.hour * 60 + start.minute
    // Large text does not fit two times side by side, so they go one under the other.
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    val startSide: @Composable (Modifier) -> Unit = { modifier ->
        TimeSide(stringResource(R.string.work_hours_start), start, onStartClick, Alignment.Start, modifier)
    }
    val endSide: @Composable (Modifier) -> Unit = { modifier ->
        TimeSide(
            label = stringResource(if (nextDay) R.string.work_hours_end_next_day else R.string.work_hours_end),
            time = end,
            onClick = onEndClick,
            alignment = if (stacked) Alignment.Start else Alignment.End,
            modifier = modifier,
        )
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (stacked) {
            Column {
                startSide(Modifier.fillMaxWidth())
                endSide(Modifier.fillMaxWidth())
            }
        } else {
            // A label may wrap in some languages; both sides then take the taller height.
            Row(modifier = Modifier.height(IntrinsicSize.Max), verticalAlignment = Alignment.CenterVertically) {
                startSide(Modifier.weight(1f).fillMaxHeight())
                Text(
                    "–",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                endSide(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun TimeSide(
    label: String,
    time: ScheduleTime?,
    onClick: () -> Unit,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = alignment,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (alignment == Alignment.End) TextAlign.End else TextAlign.Start,
        )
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
                        // Two letters shrink to fit the circle when the text is set large.
                        BasicText(
                            text = initials[index],
                            modifier = Modifier.padding(horizontal = 2.dp).clearAndSetSemantics {},
                            style = MaterialTheme.typography.labelLarge.copy(color = LocalContentColor.current),
                            maxLines = 1,
                            softWrap = false,
                            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                        )
                    }
                }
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
        HomeScheduleSavedState.NOT_CONFIGURED -> stringResource(R.string.schedule_summary_not_set)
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
