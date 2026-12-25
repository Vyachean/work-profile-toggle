package io.github.vyachean.workprofiletoggle

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickSettingsTileStateTest {
    @Test
    fun selectedProfileActiveShowsActive() {
        assertEquals(QuickSettingsTileState.ACTIVE, stateFor(quietMode = false))
    }

    @Test
    fun selectedProfilePausedShowsPaused() {
        assertEquals(QuickSettingsTileState.PAUSED, stateFor(quietMode = true))
    }

    @Test
    fun unknownQuietModeShowsStatusUnknown() {
        assertEquals(QuickSettingsTileState.STATUS_UNKNOWN, stateFor(quietMode = null))
    }

    @Test
    fun missingPermissionNeedsSetupEvenWhenProfileIsPaused() {
        assertEquals(
            QuickSettingsTileState.SETUP_NEEDED,
            stateFor(permissionGranted = false, quietMode = true),
        )
    }

    @Test
    fun unavailableProfilesNeedSetup() {
        assertEquals(
            QuickSettingsTileState.SETUP_NEEDED,
            stateFor(profilesAvailable = false, labeledProfileCount = 0, selectedProfileFound = false),
        )
    }

    @Test
    fun noWorkProfileNeedsSetup() {
        assertEquals(
            QuickSettingsTileState.SETUP_NEEDED,
            stateFor(labeledProfileCount = 0, selectedProfileFound = false),
        )
    }

    @Test
    fun severalProfilesWithoutSelectionNeedSetup() {
        assertEquals(
            QuickSettingsTileState.SETUP_NEEDED,
            stateFor(labeledProfileCount = 2, selectedProfileFound = false),
        )
    }

    @Test
    fun goneSelectedProfileNeedsSetup() {
        assertEquals(
            QuickSettingsTileState.SETUP_NEEDED,
            stateFor(labeledProfileCount = 1, selectedProfileFound = false),
        )
    }

    @Test
    fun tapPausesActiveProfileAndResumesPausedProfile() {
        assertEquals(QuickSettingsTileTapAction.PAUSE, QuickSettingsTileTap.actionFor(QuickSettingsTileState.ACTIVE))
        assertEquals(QuickSettingsTileTapAction.RESUME, QuickSettingsTileTap.actionFor(QuickSettingsTileState.PAUSED))
    }

    @Test
    fun tapOpensAppWhenSetupOrStatusIsNotKnown() {
        assertEquals(
            QuickSettingsTileTapAction.OPEN_APP,
            QuickSettingsTileTap.actionFor(QuickSettingsTileState.SETUP_NEEDED),
        )
        assertEquals(
            QuickSettingsTileTapAction.OPEN_APP,
            QuickSettingsTileTap.actionFor(QuickSettingsTileState.STATUS_UNKNOWN),
        )
    }

    private fun stateFor(
        profilesAvailable: Boolean = true,
        labeledProfileCount: Int = 1,
        selectedProfileFound: Boolean = true,
        permissionGranted: Boolean = true,
        quietMode: Boolean? = false,
    ): QuickSettingsTileState {
        return QuickSettingsTileStateFactory.from(
            QuickSettingsTileInput(
                profilesAvailable = profilesAvailable,
                labeledProfileCount = labeledProfileCount,
                selectedProfileFound = selectedProfileFound,
                permissionGranted = permissionGranted,
                selectedProfileQuietMode = quietMode,
            ),
        )
    }
}
