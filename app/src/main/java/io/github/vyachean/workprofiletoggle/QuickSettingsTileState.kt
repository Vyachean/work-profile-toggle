package io.github.vyachean.workprofiletoggle

/** What the Quick Settings tile shows for the selected work profile. */
internal enum class QuickSettingsTileState {
    ACTIVE,
    PAUSED,
    SETUP_NEEDED,
}

internal data class QuickSettingsTileInput(
    val profilesAvailable: Boolean,
    val labeledProfileCount: Int,
    val selectedProfileFound: Boolean,
    val permissionGranted: Boolean,
    /** Null when Android could not report the quiet-mode state of the selected profile. */
    val selectedProfileQuietMode: Boolean?,
)

internal object QuickSettingsTileStateFactory {
    fun from(input: QuickSettingsTileInput): QuickSettingsTileState {
        return when {
            !input.profilesAvailable || input.labeledProfileCount == 0 -> QuickSettingsTileState.SETUP_NEEDED
            !input.selectedProfileFound -> QuickSettingsTileState.SETUP_NEEDED
            !input.permissionGranted -> QuickSettingsTileState.SETUP_NEEDED
            // The app explains why Android cannot report the state, so send the person there.
            input.selectedProfileQuietMode == null -> QuickSettingsTileState.SETUP_NEEDED
            input.selectedProfileQuietMode -> QuickSettingsTileState.PAUSED
            else -> QuickSettingsTileState.ACTIVE
        }
    }
}

internal enum class QuickSettingsTileTapAction {
    PAUSE,
    RESUME,
    OPEN_APP,
}

internal object QuickSettingsTileTap {
    /** The setup state opens the app, so the reason is visible in the main UI. */
    fun actionFor(state: QuickSettingsTileState): QuickSettingsTileTapAction {
        return when (state) {
            QuickSettingsTileState.ACTIVE -> QuickSettingsTileTapAction.PAUSE
            QuickSettingsTileState.PAUSED -> QuickSettingsTileTapAction.RESUME
            QuickSettingsTileState.SETUP_NEEDED -> QuickSettingsTileTapAction.OPEN_APP
        }
    }
}
