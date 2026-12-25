package io.github.vyachean.workprofiletoggle

import kotlin.system.exitProcess

/**
 * Started by Shizuku in its own process with shell identity. It can only grant this app the one
 * permission it needs, the same way the documented ADB command does.
 */
class PermissionGrantUserService : IPermissionGrantService.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun grantQuietModePermission(userId: Int): String {
        val process = ProcessBuilder(
            "pm",
            "grant",
            "--user",
            userId.toString(),
            BuildConfig.APPLICATION_ID,
            MODIFY_QUIET_MODE_PERMISSION,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val exitCode = process.waitFor()
        return if (exitCode == 0) "" else output.ifEmpty { "pm exited with code $exitCode" }
    }
}
