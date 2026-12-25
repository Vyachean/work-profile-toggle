package io.github.vyachean.workprofiletoggle

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * The current time in whatever zone the device is in now. `Clock.systemDefaultZone()` keeps the
 * zone it was created with, which goes stale while the app stays open.
 */
internal object SystemZoneClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()

    override fun withZone(zone: ZoneId): Clock = system(zone)

    override fun instant(): Instant = Instant.now()
}
