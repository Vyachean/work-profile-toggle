package io.github.vyachean.workprofiletoggle

import android.app.AlarmManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ShortcutManager
import android.os.UserManager
import java.text.SimpleDateFormat
import java.time.Clock
import java.util.Date
import java.util.Locale

internal class WorkProfileAppDependencies(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val clock: Clock = SystemZoneClock

    val preferences: SharedPreferences =
        appContext.getSharedPreferences(WORK_PROFILE_PREFERENCES_NAME, Context.MODE_PRIVATE)

    private val keyValueStore: KeyValueStore = SharedPreferencesKeyValueStore(preferences)

    val shortcutToken: ShortcutToken = ShortcutToken(keyValueStore)

    val actionResultStore: ActionResultStore = ActionResultStore(
        keyValueStore = keyValueStore,
        defaultResult = appContext.getString(R.string.no_action_executed),
    )

    val scheduleStore: WorkProfileScheduleStore = WorkProfileScheduleStore(
        keyValueStore = keyValueStore,
    )

    val scheduleRuntimeResultStore: ScheduleRuntimeResultStore = ScheduleRuntimeResultStore(
        keyValueStore = keyValueStore,
    )

    val pausePostponementStore: PausePostponementStore = PausePostponementStore(
        keyValueStore = keyValueStore,
    )

    private val shownPauseWarning = ShownPauseWarning(keyValueStore)
    val pauseWarningSettings = PauseWarningSettings(keyValueStore)

    private val scheduleBoundaryPendingIntent by lazy {
        AndroidScheduleBoundaryPendingIntentFactory(appContext).create()
    }

    private val scheduleAlarmScheduler: ScheduleAlarmScheduler by lazy {
        ScheduleAlarmScheduler(
            backend = AndroidScheduleAlarmBackend(
                alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager,
                operation = scheduleBoundaryPendingIntent,
            ),
            clock = clock,
        )
    }

    val scheduleBoundaryPlanner: ScheduleBoundaryPlanner by lazy {
        ScheduleBoundaryPlanner(
            scheduleStore = scheduleStore,
            alarmScheduler = scheduleAlarmScheduler,
            runtimeResultStore = scheduleRuntimeResultStore,
            clock = clock,
            postponementStore = pausePostponementStore,
            pauseWarningPlanner = AndroidPauseWarningPlanner(appContext, shownPauseWarning, clock, pauseWarningSettings),
        )
    }

    val userManager: UserManager =
        appContext.getSystemService(Context.USER_SERVICE) as UserManager

    val quietModeController: QuietModeController =
        QuietModeController(userManager)

    val workProfileRepository: WorkProfileRepository = WorkProfileRepository(
        userManager = userManager,
        preferences = preferences,
        profileLabel = { ordinal, serialNumber ->
            appContext.getString(R.string.profile_fallback_label, ordinal, serialNumber)
        },
        invalidSerialDiagnostic = appContext.getString(R.string.profile_serial_invalid),
        formatFailure = ::formatFailure,
    )

    val actionDispatcher: WorkProfileActionDispatcher = WorkProfileActionDispatcher(
        workProfileRepository = workProfileRepository,
        quietModeController = quietModeController,
        shortcutToken = shortcutToken,
        onChangedByHand = { paused ->
            // An edit still waiting to be applied must not undo this.
            scheduleChange.settle()
            // What the last scheduled change failed to do no longer matters.
            scheduleRuntimeResultStore.clearActionFailure()
            // A profile resumed by hand may be due a warning that was not shown while it was paused.
            if (!paused) pauseWarningHandler.profileResumed()
        },
    )

    private val scheduleWorkProfileController: ScheduleWorkProfileController by lazy {
        AndroidScheduleWorkProfileController(
            workProfileRepository = workProfileRepository,
            quietModeController = quietModeController,
            actionDispatcher = actionDispatcher,
        )
    }

    private val scheduleWorkProfileReconciler: ScheduleWorkProfileReconciler by lazy {
        DefaultScheduleWorkProfileReconciler(scheduleWorkProfileController)
    }

    val scheduleBoundaryHandler: ScheduleBoundaryHandler by lazy {
        ScheduleBoundaryRuntimeHandler(
            scheduleStore = scheduleStore,
            runtimeResultStore = scheduleRuntimeResultStore,
            workProfileReconciler = scheduleWorkProfileReconciler,
            refreshBoundaryPlan = { scheduleBoundaryPlanner.refresh() },
            clock = clock,
            postponementStore = pausePostponementStore,
            beforeBoundary = { scheduleChange.settle() },
        )
    }

    /** For a change made on the screen: Android may ask to unlock the profile to resume it. */
    private val applyScheduleNow: ScheduleBoundaryHandler by lazy {
        ScheduleBoundaryRuntimeHandler(
            scheduleStore = scheduleStore,
            runtimeResultStore = scheduleRuntimeResultStore,
            workProfileReconciler = DefaultScheduleWorkProfileReconciler(
                AndroidScheduleWorkProfileController(
                    workProfileRepository = workProfileRepository,
                    quietModeController = quietModeController,
                    actionDispatcher = actionDispatcher,
                    userInitiated = true,
                ),
            ),
            refreshBoundaryPlan = { scheduleBoundaryPlanner.refresh() },
            clock = clock,
            postponementStore = pausePostponementStore,
        )
    }

    val scheduleResync: ScheduleResync by lazy {
        ScheduleResync(
            scheduleStore = scheduleStore,
            runtimeResultStore = scheduleRuntimeResultStore,
            boundaryPlanner = scheduleBoundaryPlanner,
            boundaryHandler = scheduleBoundaryHandler,
            clock = clock,
            postponementStore = pausePostponementStore,
        )
    }

    val scheduleChange: ScheduleChange by lazy {
        ScheduleChange(
            keyValueStore = keyValueStore,
            scheduleStore = scheduleStore,
            postponementStore = pausePostponementStore,
            replan = { scheduleBoundaryPlanner.refresh() },
            applyNow = applyScheduleNow,
            applyInBackground = scheduleBoundaryHandler,
            clock = clock,
        )
    }

    val pauseWarningHandler: PauseWarningHandler by lazy {
        PauseWarningHandler(
            scheduleStore = scheduleStore,
            postponementStore = pausePostponementStore,
            notifier = AndroidPauseWarningNotifier(appContext, clock),
            shownWarning = shownPauseWarning,
            canStillPause = ::isSelectedProfileActive,
            replan = { scheduleBoundaryPlanner.refresh() },
            clock = clock,
            settings = pauseWarningSettings,
            planner = AndroidPauseWarningPlanner(appContext, shownPauseWarning, clock, pauseWarningSettings),
        )
    }

    private fun isSelectedProfileActive(): Boolean {
        if (appContext.checkSelfPermission(MODIFY_QUIET_MODE_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val discovery = workProfileRepository.discoverProfiles()
        val selected = workProfileRepository.resolveProfileSelection(discovery.labeledEntries).selected
            ?: return false
        return quietModeController.isQuietModeEnabled(selected.userHandle).getOrNull() == false
    }

    val shortcutController: ShortcutController by lazy {
        ShortcutController(
            context = appContext,
            shortcutToken = shortcutToken,
            shortcutManager = appContext.getSystemService(ShortcutManager::class.java),
        )
    }

    fun formatFailure(operation: String, error: Throwable): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.name
        return appContext.getString(
            R.string.operation_failed,
            operation,
            error::class.java.simpleName,
            detail,
        )
    }

    /** Last-result text for an action, shared by the app screen and the Quick Settings tile. */
    fun actionResultText(action: QuietModeAction, result: WorkProfileActionResult): String? {
        return when (result) {
            is WorkProfileActionResult.Completed -> appContext.getString(
                R.string.operation_returned,
                operationLabel(action),
                result.userHandle.toString(),
                result.changed.toString(),
                SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()),
            )
            is WorkProfileActionResult.Failed -> formatFailure(operationLabel(action), result.error)
            WorkProfileActionResult.Ignored,
            WorkProfileActionResult.MissingProfileSerial,
            WorkProfileActionResult.UntrustedShortcut,
            is WorkProfileActionResult.UnknownProfile -> null
        }
    }

    private fun operationLabel(action: QuietModeAction): String = appContext.getString(
        when (action) {
            QuietModeAction.Enable -> R.string.operation_enable_quiet_mode
            QuietModeAction.Disable -> R.string.operation_disable_quiet_mode
            QuietModeAction.Toggle -> R.string.operation_toggle_quiet_mode
        },
    )
}
