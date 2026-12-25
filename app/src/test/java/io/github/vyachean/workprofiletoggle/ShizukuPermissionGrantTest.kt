package io.github.vyachean.workprofiletoggle

import org.junit.Assert.assertEquals
import org.junit.Test

class ShizukuPermissionGrantTest {
    private val gateway = FakeGateway()
    private val results = mutableListOf<ShizukuGrantResult>()
    private val grant = ShizukuPermissionGrant(gateway) { gateway.granted }

    private fun start() = grant.start { results += it }

    @Test
    fun grantsRightAwayWhenAlreadyAuthorized() {
        gateway.authorized = true

        start()

        assertEquals(listOf<ShizukuGrantResult>(ShizukuGrantResult.Granted), results)
        assertEquals(0, gateway.authorizationRequests)
    }

    @Test
    fun asksForAuthorizationFirst() {
        start()
        assertEquals(emptyList<ShizukuGrantResult>(), results)

        gateway.answer(true)

        assertEquals(listOf<ShizukuGrantResult>(ShizukuGrantResult.Granted), results)
    }

    @Test
    fun reportsRefusedAuthorizationWithoutRunningTheGrant() {
        start()
        gateway.answer(false)

        assertEquals(listOf<ShizukuGrantResult>(ShizukuGrantResult.Denied), results)
        assertEquals(0, gateway.grants)
    }

    @Test
    fun doesNotAskAgainWhenBlocked() {
        gateway.blocked = true

        start()

        assertEquals(listOf<ShizukuGrantResult>(ShizukuGrantResult.Denied), results)
        assertEquals(0, gateway.authorizationRequests)
    }

    @Test
    fun reportsStoppedAndOutdatedShizuku() {
        gateway.running = false
        start()
        gateway.running = true
        gateway.supported = false
        start()

        assertEquals(listOf(ShizukuGrantResult.NotRunning, ShizukuGrantResult.Unsupported), results)
    }

    @Test
    fun reportsWhyTheCommandFailed() {
        gateway.authorized = true
        gateway.error = "SecurityException"

        start()

        assertEquals(listOf<ShizukuGrantResult>(ShizukuGrantResult.Failed("SecurityException")), results)
    }

    @Test
    fun ignoresSecondTapWhileWaiting() {
        start()
        start()

        assertEquals(1, gateway.authorizationRequests)
    }

    @Test
    fun canBeRetriedAfterAFailure() {
        gateway.throwOnAuthorized = true
        start()
        gateway.throwOnAuthorized = false
        gateway.authorized = true
        start()

        assertEquals(ShizukuGrantResult.Granted, results.last())
        assertEquals(2, results.size)
    }

    private class FakeGateway : ShizukuGateway {
        var running = true
        var supported = true
        var authorized = false
        var blocked = false
        var error = ""
        var throwOnAuthorized = false
        var granted = false
        var grants = 0
        var authorizationRequests = 0
        private var pending: ((Boolean) -> Unit)? = null

        fun answer(value: Boolean) = checkNotNull(pending).invoke(value)

        override fun isRunning() = running
        override fun isSupported() = supported
        override fun isAuthorized(): Boolean {
            check(!throwOnAuthorized) { "binder died" }
            return authorized
        }
        override fun isAuthorizationBlocked() = blocked
        override fun requestAuthorization(onResult: (Boolean) -> Unit) {
            authorizationRequests++
            pending = onResult
        }
        override fun runGrant(onResult: (String) -> Unit) {
            grants++
            granted = error.isEmpty()
            onResult(error)
        }
    }
}
