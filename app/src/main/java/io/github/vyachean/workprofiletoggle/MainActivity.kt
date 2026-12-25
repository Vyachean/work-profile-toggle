package io.github.vyachean.workprofiletoggle

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import io.github.vyachean.workprofiletoggle.ui.HomeScreenActions
import io.github.vyachean.workprofiletoggle.ui.WorkProfileToggleApp
import io.github.vyachean.workprofiletoggle.ui.WorkProfileToggleTheme

private const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"

class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()

    private val profileStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            viewModel.refresh()
        }
    }

    /** Set when the user pressed Allow, so a refusal without a dialog opens settings instead. */
    private var openSettingsIfRefused = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val refusedForGood = !granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            if (openSettingsIfRefused && refusedForGood) openNotificationSettings()
            openSettingsIfRefused = false
            viewModel.refresh()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val actions = object : HomeScreenActions by viewModel {
            // The warning permission is asked for when a schedule starts to run.
            override fun setScheduleEnabled(enabled: Boolean) = askWhenScheduleStarts {
                viewModel.setScheduleEnabled(enabled)
            }

            override fun setPauseWarningLead(minutes: Int) {
                viewModel.setPauseWarningLead(minutes)
                if (viewModel.pauseWarningOn && needsNotificationPermission()) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            override fun allowPauseWarnings() {
                if (needsNotificationPermission()) {
                    openSettingsIfRefused = true
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openNotificationSettings()
                }
            }

            override fun openExactAlarmSettings() {
                if (!AndroidScheduleExactAlarmAccess(this@MainActivity).openAppSettings()) {
                    viewModel.onExactAlarmSettingsUnavailable()
                }
            }

            override fun openShizuku() {
                if (!openShizukuApp()) viewModel.onShizukuUnavailable()
            }

            override fun openLink(url: String) {
                if (!open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) viewModel.onLinkUnavailable()
            }
        }
        setContent {
            WorkProfileToggleTheme {
                viewModel.state?.let { state ->
                    WorkProfileToggleApp(
                        state = state,
                        diagnostics = viewModel.diagnostics,
                        message = viewModel.message,
                        actions = actions,
                    )
                }
            }
        }
    }

    private fun askWhenScheduleStarts(change: () -> Unit) {
        val wasEnabled = viewModel.scheduleEnabled
        change()
        val started = !wasEnabled && viewModel.scheduleEnabled
        if (started && viewModel.pauseWarningOn && needsNotificationPermission()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.onExactAlarmSettingsUnavailable()
        }
    }

    /** Opens Shizuku, or its download page when it is not installed. */
    private fun openShizukuApp(): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL))
        return open(intent)
    }

    private fun open(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
        }
        // System broadcasts only, so the receiver does not need to be exported.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(profileStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(profileStateReceiver, filter)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onForeground()
    }

    override fun onStop() {
        unregisterReceiver(profileStateReceiver)
        if (!isChangingConfigurations) viewModel.applyScheduleEdits(inBackground = true)
        super.onStop()
    }
}
