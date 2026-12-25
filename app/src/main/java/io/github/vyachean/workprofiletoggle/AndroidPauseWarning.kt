package io.github.vyachean.workprofiletoggle

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.text.format.DateFormat
import java.time.Clock
import java.time.Instant
import java.util.Date
import java.util.concurrent.Executors

private const val ACTION_PAUSE_WARNING = "io.github.vyachean.workprofiletoggle.action.PAUSE_WARNING"
private const val ACTION_POSTPONE_PAUSE = "io.github.vyachean.workprofiletoggle.action.POSTPONE_PAUSE"
private const val ACTION_SKIP_PAUSE = "io.github.vyachean.workprofiletoggle.action.SKIP_PAUSE"
private const val EXTRA_PAUSE_AT = "pause_at"
private const val PAUSE_WARNING_CHANNEL = "pause_warning"
private const val PAUSE_WARNING_ID = 1
private const val PAUSE_WARNING_REQUEST_CODE = 1002

internal fun pauseWarningsAllowed(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java)
    return manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(PAUSE_WARNING_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

private fun warningIntent(context: Context, action: String, pauseAt: Instant? = null): PendingIntent {
    val intent = Intent(context, PauseWarningReceiver::class.java).setAction(action)
    pauseAt?.let { intent.putExtra(EXTRA_PAUSE_AT, it.toEpochMilli()) }
    return PendingIntent.getBroadcast(
        context,
        PAUSE_WARNING_REQUEST_CODE,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

internal class AndroidPauseWarningPlanner(
    private val context: Context,
    private val clock: Clock,
) : PauseWarningPlanner {
    override fun plan(pauseAt: Instant?) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val operation = warningIntent(context, ACTION_PAUSE_WARNING)
        // A shown warning stays only while it still names the planned pause.
        val manager = context.getSystemService(NotificationManager::class.java)
        val outdated = manager.activeNotifications.any {
            it.id == PAUSE_WARNING_ID && it.notification.extras.getLong(EXTRA_PAUSE_AT) != pauseAt?.toEpochMilli()
        }
        if (outdated) manager.cancel(PAUSE_WARNING_ID)

        try {
            alarmManager.cancel(operation)
            if (pauseAt == null) return
            // Inside the last minutes before a pause the warning is due at once.
            val warnAt = maxOf(pauseAt.minus(PAUSE_WARNING_LEAD), clock.instant().plusSeconds(1))
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, warnAt.toEpochMilli(), operation)
        } catch (_: RuntimeException) {
            // The warning is optional; the pause itself is planned separately.
        }
    }
}

internal class AndroidPauseWarningNotifier(
    private val context: Context,
    private val clock: Clock,
) : PauseWarningNotifier {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun show(pauseAt: Instant) {
        manager.createNotificationChannel(
            NotificationChannel(
                PAUSE_WARNING_CHANNEL,
                context.getString(R.string.pause_warning_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        if (!pauseWarningsAllowed(context)) return

        val time = DateFormat.getTimeFormat(context).format(Date(pauseAt.toEpochMilli()))
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val extras = android.os.Bundle().apply { putLong(EXTRA_PAUSE_AT, pauseAt.toEpochMilli()) }
        val notification = Notification.Builder(context, PAUSE_WARNING_CHANNEL)
            .setSmallIcon(R.drawable.ic_pause)
            .setContentTitle(context.getString(R.string.pause_warning_title, time))
            .setContentIntent(open)
            .addExtras(extras)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter((pauseAt.toEpochMilli() - clock.millis()).coerceAtLeast(1))
            .addAction(action(R.string.pause_warning_postpone, ACTION_POSTPONE_PAUSE, pauseAt))
            .addAction(action(R.string.pause_warning_skip, ACTION_SKIP_PAUSE, pauseAt))
            .build()
        manager.notify(PAUSE_WARNING_ID, notification)
    }

    override fun dismiss() = manager.cancel(PAUSE_WARNING_ID)

    private fun action(label: Int, action: String, pauseAt: Instant): Notification.Action {
        return Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_pause),
            context.getString(label),
            warningIntent(context, action, pauseAt),
        ).build()
    }
}

/** Entry point for the warning alarm and for the buttons on the warning. */
class PauseWarningReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pauseAt = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_PAUSE_AT, 0))
        val asyncResult = goAsync() ?: return
        val appContext = context.applicationContext

        runner.dispatch(
            pendingResult = object : ScheduleBoundaryPendingResult {
                override fun finish() = asyncResult.finish()
            },
            handler = object : ScheduleBoundaryHandler {
                override fun handleBoundary() {
                    val handler = WorkProfileAppDependencies(appContext).pauseWarningHandler
                    when (action) {
                        ACTION_PAUSE_WARNING -> handler.warn()
                        ACTION_POSTPONE_PAUSE -> handler.postpone(pauseAt)
                        ACTION_SKIP_PAUSE -> handler.skipToday(pauseAt)
                    }
                }
            },
        )
    }

    companion object {
        private val runner = ScheduleBoundaryAsyncRunner(
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "pause-warning-receiver")
            },
        )
    }
}
