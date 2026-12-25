package io.github.vyachean.workprofiletoggle

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val actions = object : HomeScreenActions by viewModel {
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
        super.onStop()
    }
}
