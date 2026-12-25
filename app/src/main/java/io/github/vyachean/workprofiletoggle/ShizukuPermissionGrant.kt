package io.github.vyachean.workprofiletoggle

internal const val MODIFY_QUIET_MODE_PERMISSION = "android.permission.MODIFY_QUIET_MODE"

/** Whether permission setup through Shizuku can be offered right now. */
internal enum class ShizukuAvailability {
    NOT_INSTALLED,
    NOT_RUNNING,
    RUNNING,
}

internal sealed interface ShizukuGrantResult {
    data object Granted : ShizukuGrantResult
    data object NotRunning : ShizukuGrantResult
    data object Unsupported : ShizukuGrantResult
    data object Denied : ShizukuGrantResult
    data class Failed(val detail: String) : ShizukuGrantResult
}

/** The part of Shizuku the grant needs. Callbacks arrive on the main thread. */
internal interface ShizukuGateway {
    fun isRunning(): Boolean
    fun isSupported(): Boolean
    fun isAuthorized(): Boolean

    /** True after the user chose to never be asked again. */
    fun isAuthorizationBlocked(): Boolean
    fun requestAuthorization(onResult: (authorized: Boolean) -> Unit)

    /** Reports an empty string on success, otherwise the reason for the failure. */
    fun runGrant(onResult: (error: String) -> Unit)
}

/** Authorizes this app in Shizuku if needed, then grants the quiet mode permission. */
internal class ShizukuPermissionGrant(
    private val gateway: ShizukuGateway,
    private val isPermissionGranted: () -> Boolean,
) {
    private var inProgress = false

    fun start(onResult: (ShizukuGrantResult) -> Unit) {
        if (inProgress) return
        inProgress = true
        val finish = { result: ShizukuGrantResult ->
            inProgress = false
            onResult(result)
        }
        try {
            when {
                !gateway.isRunning() -> finish(ShizukuGrantResult.NotRunning)
                !gateway.isSupported() -> finish(ShizukuGrantResult.Unsupported)
                gateway.isAuthorized() -> grant(finish)
                gateway.isAuthorizationBlocked() -> finish(ShizukuGrantResult.Denied)
                else -> gateway.requestAuthorization { authorized ->
                    if (authorized) grant(finish) else finish(ShizukuGrantResult.Denied)
                }
            }
        } catch (error: RuntimeException) {
            // Shizuku reports a service that stopped mid-call as a runtime exception.
            finish(ShizukuGrantResult.Failed(error.toString()))
        }
    }

    private fun grant(finish: (ShizukuGrantResult) -> Unit) {
        try {
            gateway.runGrant { error ->
                finish(
                    when {
                        isPermissionGranted() -> ShizukuGrantResult.Granted
                        else -> ShizukuGrantResult.Failed(error.ifEmpty { "Permission is still missing" })
                    },
                )
            }
        } catch (error: RuntimeException) {
            finish(ShizukuGrantResult.Failed(error.toString()))
        }
    }
}
