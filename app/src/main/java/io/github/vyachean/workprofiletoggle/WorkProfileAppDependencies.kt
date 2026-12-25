package io.github.vyachean.workprofiletoggle

import android.app.AlarmManager
import android.content.Context
import android.content.SharedPreferences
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
    private val clock: Clock = Clock.systemDefaultZone()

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
        )
    }

    val scheduleResync: ScheduleResync by lazy {
        ScheduleResync(
            scheduleStore = scheduleStore,
            runtimeResultStore = scheduleRuntimeResultStore,
            boundaryPlanner = scheduleBoundaryPlanner,
            boundaryHandler = scheduleBoundaryHandler,
            clock = clock,
        )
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
