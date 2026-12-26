package io.github.vyachean.workprofiletoggle

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast

/**
 * Runs a manifest shortcut on the profile chosen in the app. Those shortcuts are fixed in the
 * APK, so they cannot carry a [ShortcutToken]; instead this activity is closed to other apps.
 */
class SelectedProfileActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) run()
        finish()
        overridePendingTransition(0, 0)
    }

    private fun run() {
        val action = QuietModeAction.fromIntentAction(intent.action) ?: return
        val dependencies = WorkProfileAppDependencies(this)
        val repository = dependencies.workProfileRepository
        val selected = repository.resolveProfileSelection(repository.discoverProfiles().labeledEntries).selected
        val permitted =
            checkSelfPermission(MODIFY_QUIET_MODE_PERMISSION) == PackageManager.PERMISSION_GRANTED
        if (selected == null || !permitted) {
            // The app shows what is missing.
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }

        val result = dependencies.actionDispatcher.dispatch(selected.userHandle, action, userInitiated = true)
        dependencies.actionResultText(action, result)?.let(dependencies.actionResultStore::save)
        if (result is WorkProfileActionResult.Failed) {
            Toast.makeText(this, R.string.action_failed_message, Toast.LENGTH_LONG).show()
        }
    }
}
