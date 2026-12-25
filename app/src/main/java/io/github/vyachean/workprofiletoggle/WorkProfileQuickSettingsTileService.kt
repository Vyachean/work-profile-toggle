package io.github.vyachean.workprofiletoggle

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Shows the selected work profile in Quick Settings and pauses or resumes it on tap. */
class WorkProfileQuickSettingsTileService : TileService() {
    private val dependencies by lazy { WorkProfileAppDependencies(this) }

    private val controller by lazy {
        QuickSettingsTileController(
            dependencies = dependencies,
            permissionGranted = {
                checkSelfPermission(MODIFY_QUIET_MODE_PERMISSION) == PackageManager.PERMISSION_GRANTED
            },
        )
    }

    private var profileReceiverRegistered = false

    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refreshTile()
        }
    }

    override fun onStartListening() {
        registerProfileReceiver()
        refreshTile()
    }

    override fun onStopListening() {
        unregisterProfileReceiver()
    }

    override fun onClick() {
        // Changing the profile from the lock screen is not allowed, so wait for the unlock.
        if (isLocked) {
            unlockAndRun { handleTap() }
        } else {
            handleTap()
        }
    }

    /** Reads the state again here, because the device may have changed while it was locked. */
    private fun handleTap() {
        val reading = controller.read()
        when (QuickSettingsTileTap.actionFor(reading.state)) {
            QuickSettingsTileTapAction.PAUSE -> reading.selected?.let { controller.setPaused(it, paused = true) }
            QuickSettingsTileTapAction.RESUME -> reading.selected?.let { controller.setPaused(it, paused = false) }
            QuickSettingsTileTapAction.OPEN_APP -> openApp()
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val state = controller.read().state
        tile.state = if (state == QuickSettingsTileState.ACTIVE) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(subtitleFor(state))
        }
        tile.updateTile()
    }

    private fun subtitleFor(state: QuickSettingsTileState): Int {
        return when (state) {
            QuickSettingsTileState.ACTIVE -> R.string.quick_settings_subtitle_active
            QuickSettingsTileState.PAUSED -> R.string.quick_settings_subtitle_paused
            QuickSettingsTileState.SETUP_NEEDED -> R.string.quick_settings_subtitle_setup_needed
            QuickSettingsTileState.STATUS_UNKNOWN -> R.string.quick_settings_subtitle_status_unknown
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            startLegacyActivityAndCollapse(intent)
        }
    }

    /**
     * Only reached below API 34. Android 14 and newer reject this overload for apps that target
     * API 34 or higher, which is why the PendingIntent variant is used above. minSdk is 28, so the
     * PendingIntent variant does not exist on older devices.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startLegacyActivityAndCollapse(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    /** Lets the tile refresh when Android adds, removes, pauses, or resumes a work profile while it is visible. */
    private fun registerProfileReceiver() {
        if (profileReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(profileReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(profileReceiver, filter)
        }
        profileReceiverRegistered = true
    }

    private fun unregisterProfileReceiver() {
        if (!profileReceiverRegistered) return
        unregisterReceiver(profileReceiver)
        profileReceiverRegistered = false
    }
}
