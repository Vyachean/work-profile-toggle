package io.github.vyachean.workprofiletoggle

import android.content.Intent
import android.os.UserHandle

internal class WorkProfileActionDispatcher(
    private val workProfileRepository: WorkProfileRepository,
    private val quietModeController: QuietModeController,
    private val shortcutToken: ShortcutToken,
    private val onChangedByHand: (paused: Boolean) -> Unit = {},
) {
    fun dispatchShortcut(intent: Intent): WorkProfileActionResult {
        val requestedAction = QuietModeAction.fromIntentAction(intent.action)
            ?: return WorkProfileActionResult.Ignored
        intent.action = null

        val serialNumber = if (intent.hasExtra(EXTRA_PROFILE_SERIAL)) {
            intent.getLongExtra(EXTRA_PROFILE_SERIAL, INVALID_SERIAL_NUMBER)
        } else {
            return WorkProfileActionResult.MissingProfileSerial
        }

        val token = intent.getStringExtra(EXTRA_SHORTCUT_TOKEN)
        if (!shortcutToken.matches(requestedAction, serialNumber, token)) {
            return WorkProfileActionResult.UntrustedShortcut
        }

        val userHandle = workProfileRepository.findUserHandle(serialNumber)
            ?: return WorkProfileActionResult.UnknownProfile(serialNumber)

        return dispatch(userHandle, requestedAction, userInitiated = true)
    }

    fun dispatch(
        userHandle: UserHandle,
        requestedAction: QuietModeAction,
        userInitiated: Boolean,
    ): WorkProfileActionResult {
        val executionAction = if (requestedAction == QuietModeAction.Toggle) {
            val quietModeEnabled = quietModeController.isQuietModeEnabled(userHandle)
                .getOrElse { error ->
                    return WorkProfileActionResult.Failed(
                        requestedAction = requestedAction,
                        error = error,
                    )
                }
            if (quietModeEnabled) QuietModeAction.Disable else QuietModeAction.Enable
        } else {
            requestedAction
        }

        return quietModeController.requestQuietMode(userHandle, executionAction, userInitiated)
            .fold(
                onSuccess = { result ->
                    // Resuming reports no change while Android asks to unlock; it is still the user's choice.
                    val accepted = result.changed || executionAction == QuietModeAction.Disable
                    if (userInitiated && accepted) onChangedByHand(executionAction == QuietModeAction.Enable)
                    WorkProfileActionResult.Completed(
                        requestedAction = requestedAction,
                        userHandle = userHandle,
                        changed = result.changed,
                    )
                },
                onFailure = { error ->
                    WorkProfileActionResult.Failed(
                        requestedAction = requestedAction,
                        error = error,
                    )
                },
            )
    }
}

internal sealed class WorkProfileActionResult {
    object Ignored : WorkProfileActionResult()
    object MissingProfileSerial : WorkProfileActionResult()
    object UntrustedShortcut : WorkProfileActionResult()

    data class UnknownProfile(
        val serialNumber: Long,
    ) : WorkProfileActionResult()

    data class Completed(
        val requestedAction: QuietModeAction,
        val userHandle: UserHandle,
        val changed: Boolean,
    ) : WorkProfileActionResult()

    data class Failed(
        val requestedAction: QuietModeAction,
        val error: Throwable,
    ) : WorkProfileActionResult()
}
