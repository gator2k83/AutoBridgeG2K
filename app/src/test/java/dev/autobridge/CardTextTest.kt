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

    @Test fun tripInTheTrucksUnits() {
        assertEquals("Trip 12.4 mi", CardText.trip(19956f, miles = true))
        assertEquals("Trip 20.0 km", CardText.trip(20000f, miles = false))
        assertEquals("Trip 152 mi", CardText.trip(245000f, miles = true))
    }

    @Test fun arrivalBatteryUsesTheTrucksOwnRange() {
        // 79% with 379 mi of range, 9.7 mi to go: about 2% used
        assertEquals(77, CardText.arriveBattery(79, 379 * 1609.344f, (9.7 * 1609.344).toInt()))
        assertEquals(0, CardText.arriveBattery(10, 30_000f, 50_000))  // won't make it: 0, never negative
        assertEquals(null, CardText.arriveBattery(79, 600_000f, -1))  // no route distance yet
        assertEquals(null, CardText.arriveBattery(null, 600_000f, 15_000))
    }

    @Test fun chargingShowsPowerAndTimeToTheLimit() {
        val t = Truck(chargeState = 1, rateMw = -11_000_000f, chargeSec = 4800, chargeLimit = 80f)
        val (top, bottom) = CardText.charging(t, sixPm)
        assertEquals("Charging · 11 kW", top)
        assertEquals("80% in ${BarText.duration(4800)}", bottom)
    }
}
