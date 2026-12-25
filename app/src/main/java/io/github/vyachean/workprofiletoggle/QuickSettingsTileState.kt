package io.github.vyachean.workprofiletoggle

/** What the Quick Settings tile shows for the selected work profile. */
internal enum class QuickSettingsTileState {
    ACTIVE,
    PAUSED,
    SETUP_NEEDED,
    STATUS_UNKNOWN,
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
            input.selectedProfileQuietMode == null -> QuickSettingsTileState.STATUS_UNKNOWN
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
    /** Setup and unknown states open the app, so the reason is visible in the main UI. */
    fun actionFor(state: QuickSettingsTileState): QuickSettingsTileTapAction {
        return when (state) {
            QuickSettingsTileState.ACTIVE -> QuickSettingsTileTapAction.PAUSE
            QuickSettingsTileState.PAUSED -> QuickSettingsTileTapAction.RESUME
            QuickSettingsTileState.SETUP_NEEDED,
            QuickSettingsTileState.STATUS_UNKNOWN,
            -> QuickSettingsTileTapAction.OPEN_APP
        }
    }
}
