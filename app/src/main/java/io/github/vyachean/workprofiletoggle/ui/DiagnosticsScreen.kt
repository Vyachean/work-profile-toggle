package io.github.vyachean.workprofiletoggle.ui

import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.vyachean.workprofiletoggle.DiagnosticsUiState
import io.github.vyachean.workprofiletoggle.QuietModeAction
import io.github.vyachean.workprofiletoggle.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    actions: HomeScreenActions,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnostics_title)) },
                navigationIcon = {
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard(Modifier.fillMaxWidth()) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.summary.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                if (state.canCopyScheduleDiagnostics) {
                    OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = actions::copyScheduleDiagnostics) {
                        Text(stringResource(R.string.copy_schedule_diagnostics))
                    }
                }
            }
            state.profiles.forEachIndexed { index, profile ->
                SectionCard(Modifier.fillMaxWidth()) {
                    Text(profile.title, style = MaterialTheme.typography.titleMedium)
                    SelectionContainer {
                        Text(profile.details, style = MaterialTheme.typography.bodySmall)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { actions.runProfileAction(index, QuietModeAction.Enable) }) {
                            Text(stringResource(R.string.home_screen_pause_action))
                        }
                        OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { actions.runProfileAction(index, QuietModeAction.Disable) }) {
                            Text(stringResource(R.string.home_screen_resume_action))
                        }
                        OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { actions.runProfileAction(index, QuietModeAction.Toggle) }) {
                            Text(stringResource(R.string.toggle_action))
                        }
                    }
                }
            }
        }
    }
}
