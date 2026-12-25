package io.github.vyachean.workprofiletoggle

/** Reads the selected profile and runs pause or resume for the Quick Settings tile. */
internal class QuickSettingsTileController(
    private val dependencies: WorkProfileAppDependencies,
    private val permissionGranted: () -> Boolean,
) {
    fun read(): QuickSettingsTileReading {
        val discovery = dependencies.workProfileRepository.discoverProfiles()
        val selection = dependencies.workProfileRepository.resolveProfileSelection(discovery.labeledEntries)
        val selected = selection.selected
        val selectedQuietMode = selected?.let {
            dependencies.quietModeController.isQuietModeEnabled(it.userHandle).getOrNull()
        }

        val state = QuickSettingsTileStateFactory.from(
            QuickSettingsTileInput(
                profilesAvailable = discovery.profilesAvailable,
                labeledProfileCount = discovery.labeledEntries.size,
                selectedProfileFound = selected != null,
                permissionGranted = permissionGranted(),
                selectedProfileQuietMode = selectedQuietMode,
            ),
        )
        return QuickSettingsTileReading(state = state, selected = selected)
    }

    /** A person tapped the tile, so Android may show the work profile unlock screen. */
    fun setPaused(profile: ProfileEntry.Labeled, paused: Boolean) {
        val action = if (paused) QuietModeAction.Enable else QuietModeAction.Disable
        val result = dependencies.actionDispatcher.dispatch(
            userHandle = profile.userHandle,
            requestedAction = action,
            userInitiated = true,
        )
        dependencies.actionResultText(action, result)?.let(dependencies.actionResultStore::save)
    }
}

internal data class QuickSettingsTileReading(
    val state: QuickSettingsTileState,
    val selected: ProfileEntry.Labeled?,
)
