package io.github.vyachean.workprofiletoggle

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutManager

internal const val ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_CHANGED =
    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

internal val SCHEDULE_RESCHEDULE_ACTIONS: Set<String> = setOf(
    Intent.ACTION_BOOT_COMPLETED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
    Intent.ACTION_TIME_CHANGED,
    Intent.ACTION_TIMEZONE_CHANGED,
    ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_CHANGED,
)

internal fun isScheduleRescheduleAction(action: String?): Boolean {
    return action in SCHEDULE_RESCHEDULE_ACTIONS
}

class ScheduleRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!isScheduleRescheduleAction(intent.action)) return

        val asyncResult = goAsync()
        if (asyncResult == null) return

        val handler = ScheduleRescheduleHandler(
            dependencies = WorkProfileAppDependencies(context.applicationContext),
            removePublishedShortcuts = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED,
            shortcutManager = context.getSystemService(ShortcutManager::class.java),
        )
        scheduleReceiverRunner.dispatch(
            pendingResult = AndroidScheduleReschedulePendingResult(asyncResult),
            handler = handler,
        )
    }

    private class AndroidScheduleReschedulePendingResult(
        private val pendingResult: BroadcastReceiver.PendingResult,
    ) : ScheduleBoundaryPendingResult {
        override fun finish() {
            pendingResult.finish()
        }
    }

}

private class ScheduleRescheduleHandler(
    private val dependencies: WorkProfileAppDependencies,
    private val removePublishedShortcuts: Boolean,
    private val shortcutManager: ShortcutManager?,
) : ScheduleBoundaryHandler {
    override fun handleBoundary() {
        // Versions up to 0.3.0 published shortcuts at run time. Left there, they would repeat the
        // ones in the manifest. Shortcuts already pinned to the home screen keep working.
        if (removePublishedShortcuts) {
            shortcutManager?.removeAllDynamicShortcuts()
        }
        dependencies.scheduleResync.resync()
        // An edit may have been waiting when the process died.
        dependencies.scheduleChange.applyPending(inBackground = true)
    }

    override fun handleFailure(exception: Exception) {
        dependencies.scheduleBoundaryHandler.handleFailure(exception)
    }
}
