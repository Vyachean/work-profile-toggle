package io.github.vyachean.workprofiletoggle.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.VibrantTimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vyachean.workprofiletoggle.HomeProfileOption
import io.github.vyachean.workprofiletoggle.PAUSE_WARNING_LEAD_OPTIONS
import io.github.vyachean.workprofiletoggle.PAUSE_WARNING_OFF
import io.github.vyachean.workprofiletoggle.R
import io.github.vyachean.workprofiletoggle.ScheduleTime

/** A dial that switches to typing, in the phone's 12 or 24 hour format. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkTimePicker(
    title: String,
    initialTime: ScheduleTime,
    onConfirm: (ScheduleTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    var typing by rememberSaveable { mutableStateOf(false) }
    // A phone on its side has no room for the dial under the title.
    val dialFits = LocalWindowInfo.current.containerDpSize.height >= MIN_HEIGHT_FOR_DIAL
    val mode = if (typing || !dialFits) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker

    VibrantTimePickerDialog(
        onDismissRequest = onDismiss,
        // A screen reader names the dialog when it opens.
        modifier = Modifier.semantics { paneTitle = title },
        confirmButton = {
            TextButton(
                shapes = ButtonDefaults.shapes(),
                onClick = { onConfirm(ScheduleTime(state.hour, state.minute)) },
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
        modeToggleButton = if (dialFits) {
            {
                TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = { typing = !typing },
                    displayMode = mode,
                )
            }
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
            if (mode == TimePickerDisplayMode.Input) {
                TimeInput(state = state, shapes = TimePickerDefaults.shapes())
            } else {
                TimePicker(state = state, shapes = TimePickerDefaults.shapes())
            }
        }
    }
}

private val MIN_HEIGHT_FOR_DIAL = 500.dp

@Composable
internal fun PauseWarningDialog(selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    ChoiceDialog(
        title = stringResource(R.string.pause_warning_channel),
        options = (listOf(PAUSE_WARNING_OFF) + PAUSE_WARNING_LEAD_OPTIONS).map { it to pauseWarningLeadText(it) },
        selected = selected,
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun pauseWarningLeadText(minutes: Int): String = if (minutes == PAUSE_WARNING_OFF) {
    stringResource(R.string.pause_warning_off)
} else {
    stringResource(R.string.pause_warning_lead, minutes)
}

@Composable
internal fun ProfilePickerDialog(
    options: List<HomeProfileOption>,
    selectedLabel: String?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ChoiceDialog(
        title = stringResource(R.string.home_screen_choose_work_profile_title),
        options = options.map { it.serialNumber to it.label },
        selected = options.firstOrNull { it.label == selectedLabel }?.serialNumber,
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

/** A dialog that closes as soon as one of the options is picked. */
@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                options.forEachIndexed { index, (value, label) ->
                    val checked = value == selected
                    SegmentedListItem(
                        selected = checked,
                        onClick = { onSelect(value) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = options.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        modifier = Modifier.semantics { role = Role.RadioButton },
                        leadingContent = { RadioButton(selected = checked, onClick = null) },
                    ) { Text(label) }
                }
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
