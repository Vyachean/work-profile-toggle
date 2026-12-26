package io.github.vyachean.workprofiletoggle

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.vyachean.workprofiletoggle.ui.ShortcutChoices
import io.github.vyachean.workprofiletoggle.ui.ShortcutPickerScreen
import io.github.vyachean.workprofiletoggle.ui.WorkProfileToggleTheme

class LegacyShortcutPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val userManager = getSystemService(Context.USER_SERVICE) as UserManager
        val discovery = WorkProfileRepository(
            userManager = userManager,
            preferences = getSharedPreferences(WORK_PROFILE_PREFERENCES_NAME, Context.MODE_PRIVATE),
            profileLabel = { ordinal, serialNumber ->
                getString(R.string.profile_fallback_label, ordinal, serialNumber)
            },
            invalidSerialDiagnostic = getString(R.string.profile_serial_invalid),
            formatFailure = ::formatFailure,
        ).discoverProfiles()
        val profiles = discovery.labeledEntries.map { it.profile }
        val problem = discovery.error?.let { formatFailure("discoverProfiles", it) }
            ?: if (profiles.isEmpty()) getString(R.string.legacy_shortcut_picker_empty) else null

        setContent {
            WorkProfileToggleTheme {
                ShortcutPickerScreen(
                    profiles = profiles.map { profile ->
                        ShortcutChoices(
                            profile = profile.label,
                            labels = QuietModeAction.entries.map { shortcutLongLabel(it, profile.label) },
                        )
                    },
                    problem = problem,
                    onPick = { profileIndex, actionIndex ->
                        finishWithShortcut(QuietModeAction.entries[actionIndex], profiles[profileIndex])
                    },
                )
            }
        }
        // Another app's overlay must not be able to steer the choice of shortcut.
        window.decorView.filterTouchesWhenObscured = true
    }

    private fun finishWithShortcut(action: QuietModeAction, profile: DiscoveredProfile) {
        val shortcutIntent = Intent(this, QuietModeActionActivity::class.java).apply {
            this.action = action.intentAction
            putExtra(EXTRA_PROFILE_SERIAL, profile.identifier.serialNumber)
            putExtra(
                EXTRA_SHORTCUT_TOKEN,
                WorkProfileAppDependencies(this@LegacyShortcutPickerActivity).shortcutToken
                    .value(action, profile.identifier.serialNumber),
            )
            flags = Intent.FLAG_ACTIVITY_NO_ANIMATION
        }
        val shortcutName = shortcutLongLabel(action, profile.label)
        val result = Intent().apply {
            putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcutIntent)
            putExtra(Intent.EXTRA_SHORTCUT_NAME, shortcutName)
            putExtra(
                Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                Intent.ShortcutIconResource.fromContext(
                    this@LegacyShortcutPickerActivity,
                    when (action) {
                        QuietModeAction.Enable -> R.drawable.ic_shortcut_pause
                        QuietModeAction.Disable -> R.drawable.ic_shortcut_resume
                        QuietModeAction.Toggle -> R.drawable.ic_shortcut_quiet_mode
                    },
                ),
            )
        }

        setResult(RESULT_OK, result)
        finish()
    }

    private fun shortcutLongLabel(action: QuietModeAction, profileLabel: String): String {
        val stringId = when (action) {
            QuietModeAction.Enable -> R.string.shortcut_enable_long_label
            QuietModeAction.Disable -> R.string.shortcut_disable_long_label
            QuietModeAction.Toggle -> R.string.shortcut_toggle_long_label
        }
        return getString(stringId, profileLabel)
    }

    private fun formatFailure(operation: String, error: Throwable): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.name
        return getString(
            R.string.operation_failed,
            operation,
            error::class.java.simpleName,
            detail,
        )
    }
}
