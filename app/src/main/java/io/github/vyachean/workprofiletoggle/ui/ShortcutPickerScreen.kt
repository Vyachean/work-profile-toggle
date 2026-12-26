package io.github.vyachean.workprofiletoggle.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vyachean.workprofiletoggle.R

internal data class ShortcutChoices(val profile: String, val labels: List<String>)

/** What a launcher shows when it asks which shortcut to create. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortcutPickerScreen(
    profiles: List<ShortcutChoices>,
    problem: String?,
    onPick: (profileIndex: Int, actionIndex: Int) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.legacy_shortcut_picker_title)) }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            Text(stringResource(R.string.legacy_shortcut_picker_description), style = MaterialTheme.typography.bodyMedium)
            problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            profiles.forEachIndexed { profileIndex, choices ->
                Text(
                    choices.profile,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                choices.labels.forEachIndexed { actionIndex, label ->
                    SegmentedListItem(
                        onClick = { onPick(profileIndex, actionIndex) },
                        shapes = ListItemDefaults.segmentedShapes(index = actionIndex, count = choices.labels.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(label) }
                }
            }
        }
    }
}
