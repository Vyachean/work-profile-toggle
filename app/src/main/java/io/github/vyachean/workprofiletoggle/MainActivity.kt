package io.github.vyachean.workprofiletoggle

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.vyachean.workprofiletoggle.ui.HomeScreenActions
import io.github.vyachean.workprofiletoggle.ui.WorkProfileToggleApp
import io.github.vyachean.workprofiletoggle.ui.WorkProfileToggleTheme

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
