package io.github.vyachean.workprofiletoggle.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.vyachean.workprofiletoggle.DiagnosticsUiState
import io.github.vyachean.workprofiletoggle.HomeUiState
import io.github.vyachean.workprofiletoggle.R

internal data class HomeMessage(
    @StringRes val text: Int,
    val offerDiagnostics: Boolean = false,
)

@Composable
internal fun WorkProfileToggleApp(
    state: HomeUiState,
    diagnostics: DiagnosticsUiState,
    message: HomeMessage?,
    actions: HomeScreenActions,
) {
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = message?.let { stringResource(it.text) }
    val detailsLabel = stringResource(R.string.details)

    LaunchedEffect(message) {
        if (message == null || messageText == null) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = messageText,
            actionLabel = if (message.offerDiagnostics) detailsLabel else null,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) showDiagnostics = true
        actions.messageShown()
    }

    if (showDiagnostics) {
        BackHandler { showDiagnostics = false }
        DiagnosticsScreen(
            state = diagnostics,
            actions = actions,
            onBack = { showDiagnostics = false },
            snackbarHostState = snackbarHostState,
        )
    } else {
        HomeScreen(
            state = state,
            actions = actions,
            onOpenDiagnostics = { showDiagnostics = true },
            snackbarHostState = snackbarHostState,
        )
    }
}
