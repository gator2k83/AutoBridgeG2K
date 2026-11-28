package dev.autobridge

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class CardTextTest {
    private val sixPm = LocalTime.of(18, 0)

    @Test fun findsTheTrucksCopyOfThePhoneApp() {
        val truck = listOf("Audible", "Dev AutoBridge", "NPR", "Pocket Casts", "Spotify", "YouTube Music")
        assertEquals(5, CardText.sameApp("YouTube Music", truck))
        assertEquals(4, CardText.sameApp("spotify", truck))
        assertEquals(3, CardText.sameApp("Pocket-Casts", truck))
        assertEquals(2, CardText.sameApp("NPR One", truck))  // "NPR" is inside "NPR One"
        assertEquals(-1, CardText.sameApp("Pandora", truck))
        assertEquals(-1, CardText.sameApp("", truck))
    }

    @Test fun chargingShowsPowerAndTimeToTheLimit() {
        val t = Truck(chargeState = 1, rateMw = -11_000_000f, chargeSec = 4800, chargeLimit = 80f)
        val (top, bottom) = CardText.charging(t, sixPm)
        assertEquals("Charging · 11 kW", top)
        assertEquals("80% in ${BarText.duration(4800)}", bottom)
    }
}
