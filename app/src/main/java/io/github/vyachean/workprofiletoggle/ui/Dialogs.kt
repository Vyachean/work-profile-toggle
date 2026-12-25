package io.github.vyachean.workprofiletoggle.ui

import android.app.TimePickerDialog
import android.content.res.Configuration
import android.os.Bundle
import android.text.format.DateFormat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.vyachean.workprofiletoggle.HomeProfileOption
import io.github.vyachean.workprofiletoggle.PAUSE_WARNING_LEAD_OPTIONS
import io.github.vyachean.workprofiletoggle.PAUSE_WARNING_OFF
import io.github.vyachean.workprofiletoggle.R
import io.github.vyachean.workprofiletoggle.ScheduleTime

/**
 * Android's own time picker: the clock dial with a switch to typing, in the system's colors and
 * the phone's 12 or 24 hour format. It costs the APK nothing.
 */
@Composable
internal fun SystemTimePicker(
    title: String,
    initialTime: ScheduleTime,
    onConfirm: (ScheduleTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val theme = if (isSystemInDarkTheme()) {
        android.R.style.Theme_DeviceDefault_Dialog_Alert
    } else {
        android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    }
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    // What was dialled so far survives a rotation.
    val picker = rememberSaveable(saver = PickerState.Saver) { PickerState(null) }
    DisposableEffect(context, theme) {
        val dialog = TimePickerDialog(
            context,
            theme,
            { _, hour, minute -> currentOnConfirm(ScheduleTime(hour, minute)) },
            initialTime.hour,
            initialTime.minute,
            DateFormat.is24HourFormat(context),
        )
        // In landscape a title would push the buttons off the screen; TalkBack still reads it.
        if (portrait) dialog.setTitle(title) else dialog.window?.setTitle(title)
        dialog.setOnDismissListener { currentOnDismiss() }
        picker.saved?.let(dialog::onRestoreInstanceState)
        picker.dialog = dialog
        dialog.show()
        onDispose {
            // Closed by the screen going away, not by the user: keep it open for the next one.
            dialog.setOnDismissListener(null)
            picker.saved = dialog.onSaveInstanceState()
            picker.dialog = null
            dialog.dismiss()
        }
    }
}

/** The open picker, asked for its state at the moment the screen saves its own. */
private class PickerState(var saved: Bundle?) {
    var dialog: TimePickerDialog? = null

    companion object {
        val Saver = Saver<PickerState, Bundle>(
            save = { it.dialog?.onSaveInstanceState() ?: it.saved },
            restore = { PickerState(it) },
        )
    }
}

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
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    val checked = value == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = checked, role = Role.RadioButton) { onSelect(value) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = checked, onClick = null)
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
internal fun ClearScheduleDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_schedule_title)) },
        text = { Text(stringResource(R.string.clear_schedule_description)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.home_screen_clear_schedule_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
