package io.github.vyachean.workprofiletoggle.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.vyachean.workprofiletoggle.R
import io.github.vyachean.workprofiletoggle.ShizukuAvailability

/** The step Shizuku setup has reached, out of three. */
internal fun ShizukuAvailability.setupStep(): Int = when (this) {
    ShizukuAvailability.NOT_INSTALLED -> 1
    ShizukuAvailability.NOT_RUNNING -> 2
    ShizukuAvailability.RUNNING -> 3
}

/** Granting the permission on the phone itself: finished steps are ticked, only the next one is open. */
@Composable
internal fun SetupStepsCard(
    shizuku: ShizukuAvailability,
    actions: HomeScreenActions,
    modifier: Modifier = Modifier,
) {
    val current = shizuku.setupStep()
    SectionCard(modifier) {
        Step(1, current, R.string.setup_step_install, R.string.setup_step_installed) {
            StepText(stringResource(R.string.setup_step_install_about))
            StepButton(R.string.shizuku_get_action, actions::openShizuku)
        }
        Step(2, current, R.string.setup_step_start, R.string.setup_step_running) {
            StartInstructions()
            StepButton(R.string.shizuku_open_action, actions::openShizuku)
        }
        Step(3, current, R.string.setup_step_grant, R.string.setup_step_grant) {
            StepText(stringResource(R.string.setup_step_grant_about))
            StepButton(R.string.shizuku_grant_action, actions::grantWithShizuku)
        }
    }
}

@Composable
private fun StartInstructions() {
    // Wireless debugging, which lets Shizuku start on the phone, came with Android 11.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        StepText(stringResource(R.string.setup_step_computer))
        return
    }
    StepText(stringResource(R.string.setup_step_wifi))
    listOf(R.string.setup_step_developer, R.string.setup_step_debugging, R.string.setup_step_pair)
        .forEachIndexed { index, instruction ->
            // A screen reader reads the number together with its instruction.
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StepText("${index + 1}.")
                StepText(stringResource(instruction))
            }
        }
}

@Composable
private fun Step(
    number: Int,
    current: Int,
    @StringRes title: Int,
    @StringRes doneTitle: Int,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val done = number < current
    val open = number == current
    // A closed step is one thing to a screen reader; the open one keeps its text and button apart.
    Row(
        modifier = if (open) Modifier else Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val circle = Modifier.size(28.dp).let {
            when {
                done -> it.background(colors.primaryContainer, CircleShape)
                open -> it.background(colors.primary, CircleShape)
                else -> it.border(1.5.dp, colors.outline, CircleShape)
            }
        }
        Box(modifier = circle, contentAlignment = Alignment.Center) {
            if (done) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (open) colors.onPrimary else colors.onSurfaceVariant,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (done) doneTitle else title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (open) FontWeight.SemiBold else FontWeight.Normal,
                color = if (open) colors.onSurface else colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (open) body()
        }
    }
}

@Composable
private fun StepText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun StepButton(@StringRes text: Int, onClick: () -> Unit) {
    Button(shapes = ButtonDefaults.shapes(), onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(text))
    }
}
