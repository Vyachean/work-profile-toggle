package io.github.vyachean.workprofiletoggle

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

class QuietModeActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dependencies = WorkProfileAppDependencies(this)
        val result = dependencies.actionDispatcher.dispatchShortcut(intent)
        if (result == WorkProfileActionResult.UntrustedShortcut) {
            Toast.makeText(this, R.string.shortcut_outdated, Toast.LENGTH_LONG).show()
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
