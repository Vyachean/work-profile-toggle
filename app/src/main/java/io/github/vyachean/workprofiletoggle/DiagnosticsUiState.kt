package io.github.vyachean.workprofiletoggle

internal data class DiagnosticsUiState(
    val summary: List<String>,
    val profiles: List<DiagnosticsProfile>,
    val canCopyScheduleDiagnostics: Boolean,
)

internal data class DiagnosticsProfile(
    val title: String,
    val details: String,
)
