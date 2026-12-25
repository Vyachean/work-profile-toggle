package io.github.vyachean.workprofiletoggle.ui

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import io.github.vyachean.workprofiletoggle.HomePrimaryState
import io.github.vyachean.workprofiletoggle.HomeUiState
import io.github.vyachean.workprofiletoggle.R
import io.github.vyachean.workprofiletoggle.ShizukuAvailability
import java.time.ZoneId
import java.time.LocalDate
import io.github.vyachean.workprofiletoggle.ScheduleStatus
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    state: HomeUiState,
    actions: HomeScreenActions,
    onOpenDiagnostics: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var choosingProfile by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = stringResource(R.string.diagnostics_title),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val cardWidth = Modifier.widthIn(max = 600.dp).fillMaxWidth()
            StatusCard(state, actions, onChooseProfile = { choosingProfile = true }, modifier = cardWidth)
            if (state.primary == HomePrimaryState.SETUP_REQUIRED) {
                PermissionCard(state.setup.shizuku, actions, modifier = cardWidth)
            }
            if (state.primary == HomePrimaryState.NO_WORK_PROFILE) {
                CreateProfileCard(actions, modifier = cardWidth)
            }
            // A schedule is offered once setup is done; a saved one stays visible so its problems show.
            if (state.setup.ready || state.schedule.configured) {
                ScheduleCard(state.schedule, actions, modifier = cardWidth)
            }
        }
    }

    if (choosingProfile) {
        ProfilePickerDialog(
            options = state.setup.profileOptions,
            selectedLabel = state.setup.selectedProfileLabel,
            onSelect = {
                choosingProfile = false
                actions.selectProfile(it)
            },
            onDismiss = { choosingProfile = false },
        )
    }
}

private data class StatusStyle(
    @DrawableRes val icon: Int,
    val container: Color,
    val content: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
private fun statusStyle(state: HomePrimaryState): StatusStyle {
    val colors = MaterialTheme.colorScheme
    return when (state) {
        HomePrimaryState.WORK_PROFILE_ACTIVE -> StatusStyle(
            R.drawable.ic_work, colors.primaryContainer, colors.onPrimaryContainer, colors.primary, colors.onPrimary,
        )
        HomePrimaryState.WORK_PROFILE_PAUSED -> StatusStyle(
            R.drawable.ic_pause, colors.surfaceContainerHighest, colors.onSurface, colors.secondary, colors.onSecondary,
        )
        HomePrimaryState.CHOOSE_WORK_PROFILE -> StatusStyle(
            R.drawable.ic_work, colors.secondaryContainer, colors.onSecondaryContainer, colors.primary, colors.onPrimary,
        )
        HomePrimaryState.SETUP_REQUIRED,
        HomePrimaryState.NO_WORK_PROFILE,
        HomePrimaryState.WORK_PROFILE_UNKNOWN -> StatusStyle(
            R.drawable.ic_warning, colors.tertiaryContainer, colors.onTertiaryContainer, colors.tertiary, colors.onTertiary,
        )
    }
}

@Composable
private fun StatusCard(
    state: HomeUiState,
    actions: HomeScreenActions,
    onChooseProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = statusStyle(state.primary)
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = style.container, contentColor = style.content),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    modifier = Modifier.size(56.dp).background(style.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(style.icon),
                        contentDescription = null,
                        tint = style.onAccent,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = statusTitle(state.primary), style = MaterialTheme.typography.headlineSmall)
                    statusDescription(state)?.let {
                        Text(text = it, style = MaterialTheme.typography.bodyMedium)
                    }
                    state.schedule.status?.let {
                        Text(text = scheduleStatusText(it), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val buttonModifier = Modifier.fillMaxWidth().height(56.dp)
            when (state.primary) {
                HomePrimaryState.WORK_PROFILE_ACTIVE -> PrimaryButton(
                    R.drawable.ic_pause, R.string.home_screen_pause_action, buttonModifier, actions::pauseWorkProfile,
                )
                HomePrimaryState.WORK_PROFILE_PAUSED -> PrimaryButton(
                    R.drawable.ic_play, R.string.home_screen_resume_action, buttonModifier, actions::resumeWorkProfile,
                )
                HomePrimaryState.CHOOSE_WORK_PROFILE -> Button(onClick = onChooseProfile, modifier = buttonModifier) {
                    Text(stringResource(R.string.home_screen_choose_profile_action))
                }
                HomePrimaryState.NO_WORK_PROFILE,
                HomePrimaryState.WORK_PROFILE_UNKNOWN -> Button(onClick = actions::checkAgain, modifier = buttonModifier) {
                    Text(stringResource(R.string.check_again))
                }
                HomePrimaryState.SETUP_REQUIRED -> Unit
            }
            if (state.setup.profileOptions.size > 1 && state.primary != HomePrimaryState.CHOOSE_WORK_PROFILE) {
                TextButton(onClick = onChooseProfile, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.change_profile), color = style.content)
                }
            }
        }
    }
}

@Composable
private fun PrimaryButton(
    @DrawableRes icon: Int,
    text: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, modifier = modifier) {
        Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun PermissionCard(
    shizuku: ShizukuAvailability,
    actions: HomeScreenActions,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier) {
        Text(stringResource(R.string.permission_card_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.permission_description), style = MaterialTheme.typography.bodyMedium)
        PermissionDetails()
        Text(stringResource(R.string.shizuku_setup_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(
                when (shizuku) {
                    ShizukuAvailability.NOT_INSTALLED -> R.string.shizuku_not_installed_description
                    ShizukuAvailability.NOT_RUNNING -> R.string.shizuku_not_running_description
                    ShizukuAvailability.RUNNING -> R.string.shizuku_running_description
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = if (shizuku == ShizukuAvailability.RUNNING) actions::grantWithShizuku else actions::openShizuku,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(
                    when (shizuku) {
                        ShizukuAvailability.NOT_INSTALLED -> R.string.shizuku_get_action
                        ShizukuAvailability.NOT_RUNNING -> R.string.shizuku_open_action
                        ShizukuAvailability.RUNNING -> R.string.shizuku_grant_action
                    },
                ),
            )
        }
        ComputerSetup(actions)
        TextButton(onClick = actions::checkAgain, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.check_again))
        }
    }
}

/** The app does not create profiles itself, so it points to what can. */
@Composable
private fun CreateProfileCard(actions: HomeScreenActions, modifier: Modifier = Modifier) {
    SectionCard(modifier) {
        Text(stringResource(R.string.create_profile_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.create_profile_for_work), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.create_profile_for_personal), style = MaterialTheme.typography.bodyMedium)
        // Most recently released first.
        OutlinedButton(onClick = { actions.openLink(HAVEN_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.create_profile_haven_action))
        }
        OutlinedButton(onClick = { actions.openLink(ISLAND_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.create_profile_island_action))
        }
        OutlinedButton(onClick = { actions.openLink(SHELTER_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.create_profile_shelter_action))
        }
        Text(stringResource(R.string.create_profile_limit), style = MaterialTheme.typography.bodySmall)
    }
}

private const val HAVEN_URL = "https://github.com/Kenneth-Cho-InfoSec/Haven/releases/latest"
private const val SHELTER_URL = "https://f-droid.org/packages/net.typeblog.shelter/"
private const val ISLAND_URL = "https://play.google.com/store/apps/details?id=com.oasisfeng.island"

/** What is being granted and why, for those who want to know before granting it. */
@Composable
private fun PermissionDetails() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionToggle(R.string.permission_details_title, expanded) { expanded = !expanded }
    if (!expanded) return

    Text(stringResource(R.string.permission_details_what), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.permission_details_limits), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.permission_details_shizuku), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SectionToggle(@StringRes title: Int, expanded: Boolean, onClick: () -> Unit) {
    val stateText = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = stateText },
    ) {
        Text(stringResource(title), modifier = Modifier.weight(1f))
        Icon(
            painter = painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
            contentDescription = null,
        )
    }
}

/** The ADB path. It stays folded away unless Shizuku cannot work without a computer anyway. */
@Composable
private fun ComputerSetup(actions: HomeScreenActions) {
    // Before Android 11 Shizuku itself has to be started from a computer.
    var expanded by rememberSaveable { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.R) }
    SectionToggle(R.string.adb_setup_title, expanded) { expanded = !expanded }
    if (!expanded) return

    Text(stringResource(R.string.adb_setup_description), style = MaterialTheme.typography.bodyMedium)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = stringResource(R.string.adb_grant_command),
                // A shell command reads left to right in every language.
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
    OutlinedButton(onClick = actions::copySetupText, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.copy_command))
    }
}

@Composable
internal fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun statusTitle(state: HomePrimaryState): String = stringResource(
    when (state) {
        HomePrimaryState.NO_WORK_PROFILE -> R.string.home_screen_no_work_profile_title
        HomePrimaryState.CHOOSE_WORK_PROFILE -> R.string.home_screen_choose_work_profile_title
        HomePrimaryState.SETUP_REQUIRED -> R.string.setup_required
        HomePrimaryState.WORK_PROFILE_PAUSED -> R.string.home_screen_work_profile_paused_title
        HomePrimaryState.WORK_PROFILE_ACTIVE -> R.string.home_screen_work_profile_active_title
        HomePrimaryState.WORK_PROFILE_UNKNOWN -> R.string.home_screen_work_profile_unknown_title
    },
)

@Composable
private fun scheduleStatusText(status: ScheduleStatus): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dayNames = stringArrayResource(R.array.schedule_day_names_until)
    val until = remember(status.until, configuration, context) {
        val local = status.until.withZoneSameInstant(ZoneId.systemDefault())
        val time = formatClockTime(context, local.hour, local.minute)
        // Today needs no day; a short day name needs no grammatical case.
        if (local.toLocalDate() == LocalDate.now()) {
            time
        } else {
            dayNames[local.dayOfWeek.ordinal] + ", " + time
        }
    }
    val text = when (status.kind) {
        ScheduleStatus.Kind.WORKING -> R.string.status_working_until
        ScheduleStatus.Kind.PAUSED -> R.string.status_paused_until
        ScheduleStatus.Kind.RESUMED_BY_HAND -> R.string.status_resumed_by_hand_until
        ScheduleStatus.Kind.PAUSED_BY_HAND -> R.string.status_paused_by_hand_until
        ScheduleStatus.Kind.POSTPONED -> R.string.status_postponed_until
        ScheduleStatus.Kind.SKIPPED -> R.string.status_skipped_until
    }
    return stringResource(text, until)
}

@Composable
private fun statusDescription(state: HomeUiState): String? {
    // With a single profile the title already says everything.
    val onlyRepeatsTitle = state.setup.profileOptions.size <= 1 &&
        (state.primary == HomePrimaryState.WORK_PROFILE_ACTIVE ||
            state.primary == HomePrimaryState.WORK_PROFILE_PAUSED)
    if (onlyRepeatsTitle) return null

    val label = state.setup.selectedProfileLabel.orEmpty()
    return when (state.primary) {
        HomePrimaryState.NO_WORK_PROFILE -> stringResource(R.string.home_screen_no_work_profile_description)
        HomePrimaryState.CHOOSE_WORK_PROFILE -> stringResource(R.string.home_screen_choose_work_profile_description)
        HomePrimaryState.SETUP_REQUIRED -> stringResource(R.string.home_screen_setup_required_description)
        HomePrimaryState.WORK_PROFILE_PAUSED ->
            stringResource(R.string.home_screen_work_profile_paused_labeled_description, label)
        HomePrimaryState.WORK_PROFILE_ACTIVE ->
            stringResource(R.string.home_screen_work_profile_active_labeled_description, label)
        HomePrimaryState.WORK_PROFILE_UNKNOWN -> stringResource(R.string.home_screen_work_profile_unknown_description)
    }
}
