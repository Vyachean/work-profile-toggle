package io.github.vyachean.workprofiletoggle

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import io.github.vyachean.workprofiletoggle.ui.HomeMessage
import io.github.vyachean.workprofiletoggle.ui.HomeScreenActions
import java.time.ZonedDateTime

private const val APPLY_DELAY_MILLIS = 2_000L

/** Reads the platform into screen state and carries out what the user asks for. */
internal class HomeViewModel(application: Application) : AndroidViewModel(application), HomeScreenActions {
    private val app: Application = application
    private val dependencies = WorkProfileAppDependencies(application)
    private val exactAlarmAccess = AndroidScheduleExactAlarmAccess(application)
    private var lastResult = dependencies.actionResultStore.restore(null)
    private var profileEntries: List<ProfileEntry> = emptyList()
    private var labeledProfiles: List<ProfileEntry.Labeled> = emptyList()
    private var selectedProfile: ProfileEntry.Labeled? = null
    private val shizukuGateway = AndroidShizukuGateway(application)
    private val shizukuGrant = ShizukuPermissionGrant(shizukuGateway, ::isPermissionGranted)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val delayedApply = DelayedApply(
        post = { mainHandler.postDelayed(it, APPLY_DELAY_MILLIS) },
        cancel = mainHandler::removeCallbacks,
        apply = { applyScheduleEdits() },
    )

    var state: HomeUiState? by mutableStateOf(null)
        private set
    var diagnostics: DiagnosticsUiState by mutableStateOf(DiagnosticsUiState(emptyList(), emptyList(), false))
        private set
    var message: HomeMessage? by mutableStateOf(null)
        private set

    // Held in a field because SharedPreferences keeps listeners only weakly.
    private val postponementListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PREF_POSTPONEMENT_UNTIL) refresh()
    }

    init {
        // A button on the pause warning can move the pause while the screen is open.
        dependencies.preferences.registerOnSharedPreferenceChangeListener(postponementListener)
        // Edits left waiting by a process that died.
        dependencies.scheduleChange.applyPending()
        // Shizuku can be started or stopped while the screen is open.
        shizukuGateway.startListening { refresh() }
    }

    override fun onCleared() {
        applyScheduleEdits(inBackground = true)
        shizukuGateway.stopListening()
        dependencies.preferences.unregisterOnSharedPreferenceChangeListener(postponementListener)
    }

    /** Called whenever the screen comes to the front. */
    fun onForeground() {
        // Alarms can be lost (force stop, vendor battery managers), so plan again on every visit.
        dependencies.scheduleResync.resync()
        refresh()
    }

    fun refresh() {
        val discovery = dependencies.workProfileRepository.discoverProfiles()
        val selection = dependencies.workProfileRepository.resolveProfileSelection(discovery.labeledEntries)
        profileEntries = discovery.profileEntries
        labeledProfiles = selection.availableProfiles
        selectedProfile = selection.selected

        val schedule = dependencies.scheduleStore.load()
        val shortcutUpdate = dependencies.shortcutController.updateShortcuts(discovery.labeledEntries)
        val newState = HomeUiStateFactory.from(
            input = HomeUiStateInput(
                profilesAvailable = discovery.profilesAvailable,
                availableProfileCount = selection.availableProfiles.size,
                selectedProfileLabel = selection.selected?.profile?.label,
                selectedProfileQuietMode = selection.selected?.let { quietMode(it.userHandle).getOrNull() },
                permissionGranted = isPermissionGranted(),
                shizuku = shizukuGateway.availability(),
                schedule = schedule,
                draft = dependencies.scheduleChange.draft(),
                exactAlarmAccessState = exactAlarmAccess.state(),
                scheduleRuntimeResult = dependencies.scheduleRuntimeResultStore.load(),
                pausePostponement = dependencies.pausePostponementStore.load(),
                pauseWarningsAllowed = pauseWarningsAllowed(app),
                pauseWarningLeadMinutes = dependencies.pauseWarningSettings.leadMinutes(),
                profileOptions = selection.availableProfiles.map {
                    HomeProfileOption(it.profile.identifier.serialNumber, it.profile.label)
                },
            ),
            now = ZonedDateTime.now(),
        )
        state = newState
        diagnostics = buildDiagnostics(discovery, shortcutUpdate, newState.schedule.canCopyDiagnostics)
    }

    override fun checkAgain() = refresh()

    override fun pauseWorkProfile() = runOnSelected(QuietModeAction.Enable)

    override fun resumeWorkProfile() = runOnSelected(QuietModeAction.Disable)

    override fun selectProfile(serialNumber: Long) {
        labeledProfiles.firstOrNull { it.profile.identifier.serialNumber == serialNumber }?.let {
            dependencies.workProfileRepository.saveSelectedProfile(it)
        }
        refresh()
    }

    override fun copySetupText() {
        val command = "adb shell pm grant ${app.packageName} $MODIFY_QUIET_MODE_PERMISSION"
        copy(app.getString(R.string.setup_title), command)
    }

    override fun grantWithShizuku() {
        shizukuGrant.start { result ->
            when (result) {
                // Plans the schedule now that switching is allowed.
                ShizukuGrantResult.Granted -> {
                    message = HomeMessage(R.string.shizuku_granted_message)
                    onForeground()
                }
                ShizukuGrantResult.NotRunning -> showShizukuProblem(R.string.shizuku_not_running_message)
                ShizukuGrantResult.Unsupported -> showShizukuProblem(R.string.shizuku_unsupported_message)
                ShizukuGrantResult.Denied -> showShizukuProblem(R.string.shizuku_denied_message)
                is ShizukuGrantResult.Failed -> {
                    record(app.getString(R.string.shizuku_grant_failed_result, result.detail))
                    message = HomeMessage(R.string.shizuku_failed_message, offerDiagnostics = true)
                    refresh()
                }
            }
        }
    }

    private fun showShizukuProblem(@StringRes text: Int) {
        message = HomeMessage(text)
        refresh()
    }

    override fun openShizuku() {
        // Starting another app needs an activity; MainActivity overrides this.
        error("openShizuku must be handled by the activity")
    }

    override fun openLink(url: String) {
        error("openLink must be handled by the activity")
    }

    fun onLinkUnavailable() {
        message = HomeMessage(R.string.link_open_failed_message)
    }

    fun onShizukuUnavailable() {
        message = HomeMessage(R.string.shizuku_open_failed_message)
    }

    private fun isPermissionGranted(): Boolean =
        app.checkSelfPermission(MODIFY_QUIET_MODE_PERMISSION) == PackageManager.PERMISSION_GRANTED

    override fun setPauseTime(time: ScheduleTime) = updateSchedule { it.copy(pauseAt = time) }

    override fun setResumeTime(time: ScheduleTime) = updateSchedule { it.copy(resumeAt = time) }

    override fun setActiveDays(days: Set<ScheduleDay>) = updateSchedule { it.copy(activeDays = days) }

    override fun holdScheduleEdits(hold: Boolean) = delayedApply.hold(hold)

    override fun setScheduleEnabled(enabled: Boolean) {
        updateSchedule { it.copy(enabled = enabled) }
        // A switch is a finished decision; there is nothing to wait for.
        applyScheduleEdits()
    }

    override fun setPauseWarningLead(minutes: Int) {
        dependencies.pauseWarningSettings.save(minutes)
        dependencies.pauseWarningHandler.leadChanged()
        // Plans the warning for the next pause again with the new lead.
        dependencies.scheduleResync.resync()
        refresh()
    }

    val scheduleEnabled: Boolean
        get() = dependencies.scheduleStore.load().enabled

    val pauseWarningOn: Boolean
        get() = dependencies.pauseWarningSettings.leadMinutes() != PAUSE_WARNING_OFF

    override fun allowPauseWarnings() {
        // Asking for a permission needs an activity; MainActivity overrides this.
        error("allowPauseWarnings must be handled by the activity")
    }

    override fun openExactAlarmSettings() {
        // Starting settings needs an activity; MainActivity overrides this.
        error("openExactAlarmSettings must be handled by the activity")
    }

    fun onExactAlarmSettingsUnavailable() {
        message = HomeMessage(R.string.schedule_exact_alarm_settings_unavailable)
    }

    override fun clearSchedule() {
        delayedApply.forget()
        dependencies.scheduleChange.discard()
        dependencies.scheduleStore.clear()
        dependencies.pausePostponementStore.clear()
        dependencies.scheduleBoundaryPlanner.cancel()
        refresh()
    }

    override fun copyScheduleDiagnostics() {
        copy(
            app.getString(R.string.schedule_diagnostics_clip_label),
            ScheduleRuntimeDiagnosticsFormatter.format(
                appVersionName = BuildConfig.VERSION_NAME,
                currentTime = ZonedDateTime.now(),
                schedule = dependencies.scheduleStore.load(),
                exactAlarmAccessState = exactAlarmAccess.state(),
                runtimeResult = dependencies.scheduleRuntimeResultStore.load(),
                postponement = dependencies.pausePostponementStore.load(),
            ),
        )
    }

    override fun runProfileAction(profileIndex: Int, action: QuietModeAction) {
        profileEntries.getOrNull(profileIndex)?.let { dispatch(it.userHandle, action) }
        refresh()
    }

    override fun messageShown() {
        message = null
    }

    private fun runOnSelected(action: QuietModeAction) {
        selectedProfile?.let { dispatch(it.userHandle, action) }
        refresh()
    }

    private fun updateSchedule(change: (WorkProfileSchedule) -> WorkProfileSchedule) {
        dependencies.scheduleChange.edit(change)
        delayedApply.edited()
        refresh()
    }

    /** Called when the edits are over: after a pause in them, or when the screen is left. */
    fun applyScheduleEdits(inBackground: Boolean = false) {
        delayedApply.forget()
        dependencies.scheduleChange.applyPending(inBackground)
        refresh()
    }

    private fun dispatch(userHandle: UserHandle, action: QuietModeAction) {
        val result = dependencies.actionDispatcher.dispatch(userHandle, action, userInitiated = true)
        dependencies.actionResultText(action, result)?.let(::record)
        when (result) {
            is WorkProfileActionResult.Completed -> {
                if (!result.changed) {
                    val resume = when (action) {
                        QuietModeAction.Disable -> true
                        QuietModeAction.Enable -> false
                        QuietModeAction.Toggle -> quietMode(userHandle).getOrNull() == true
                    }
                    // Android returns false while it asks to unlock the profile.
                    message = HomeMessage(
                        if (resume) {
                            R.string.action_resume_pending_message
                        } else {
                            R.string.action_pause_rejected_message
                        },
                    )
                }
            }
            is WorkProfileActionResult.Failed -> {
                message = HomeMessage(R.string.action_failed_message, offerDiagnostics = true)
            }
            WorkProfileActionResult.Ignored,
            WorkProfileActionResult.MissingProfileSerial,
            WorkProfileActionResult.UntrustedShortcut,
            is WorkProfileActionResult.UnknownProfile -> Unit
        }
    }

    private fun record(result: String) {
        lastResult = result
        dependencies.actionResultStore.save(result)
    }

    private fun quietMode(userHandle: UserHandle): Result<Boolean> =
        dependencies.quietModeController.isQuietModeEnabled(userHandle)

    private fun buildDiagnostics(
        discovery: ProfileDiscovery,
        shortcutUpdate: Result<ShortcutUpdateState?>,
        canCopyScheduleDiagnostics: Boolean,
    ): DiagnosticsUiState {
        val summary = buildList {
            add(app.getString(R.string.last_result, lastResult))
            add(app.getString(R.string.profiles_found, discovery.profileEntries.size))
            discovery.error?.let { add(dependencies.formatFailure("getUserProfiles", it)) }
            shortcutUpdate.getOrNull()?.let {
                add(app.getString(R.string.shortcuts_updated, it.shortcutsCount, it.maxShortcuts))
            }
            shortcutUpdate.exceptionOrNull()?.let { add(dependencies.formatFailure("updateShortcuts", it)) }
            if (discovery.profileEntries.isEmpty()) add(app.getString(R.string.no_switchable_profiles))
        }
        return DiagnosticsUiState(
            summary = summary,
            profiles = discovery.profileEntries.map(::diagnosticsProfile),
            canCopyScheduleDiagnostics = canCopyScheduleDiagnostics,
        )
    }

    private fun diagnosticsProfile(entry: ProfileEntry): DiagnosticsProfile {
        val quietMode = quietMode(entry.userHandle).fold(
            onSuccess = { it.toString() },
            onFailure = { dependencies.formatFailure("isQuietModeEnabled", it) },
        )
        val serial = when (entry) {
            is ProfileEntry.Labeled -> entry.profile.identifier.serialNumber.toString()
            is ProfileEntry.Diagnostic -> entry.serialDiagnostic
        }
        return DiagnosticsProfile(
            title = when (entry) {
                is ProfileEntry.Labeled -> entry.profile.label
                is ProfileEntry.Diagnostic -> app.getString(R.string.profile_serial_diagnostic_label)
            },
            details = app.getString(R.string.profile_details, entry.userHandle.toString(), serial, quietMode),
        )
    }

    private fun copy(label: String, text: String) {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        // Android 13 and newer show their own clipboard confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(app, R.string.copied, Toast.LENGTH_SHORT).show()
        }
    }
}
