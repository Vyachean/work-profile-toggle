package io.github.vyachean.workprofiletoggle

import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemZoneClockTest {
    @Test
    fun followsATimeZoneChangedAfterCreation() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
            val clock = SystemZoneClock
            assertEquals(ZoneId.of("Europe/Berlin"), clock.zone)

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))

            assertEquals(ZoneId.of("Asia/Tokyo"), clock.zone)
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
