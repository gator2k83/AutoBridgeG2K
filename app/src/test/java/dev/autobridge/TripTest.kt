package dev.autobridge

import org.junit.Assert.assertEquals
import org.junit.Test

class TripTest {
    private val min = 60_000L
    private val driving = Trip.State(startKm = 100f, speedM = 5000f, wh = 2000f)

    @Test fun shortStopInParkKeepsTheTrip() {
        val parked = Trip.gear(driving, park = true, now = 1, odoKm = 105f)
        assertEquals(1L, Trip.gear(parked, park = true, now = 5 * min, odoKm = 105f).parkedAt)  // still the first Park time
        assertEquals(driving, Trip.gear(parked, park = false, now = 9 * min, odoKm = 105f))
    }

    @Test fun moreThanTenMinutesInParkStartsANewTripOnLeavingPark() {
        val parked = Trip.gear(driving, park = true, now = 1, odoKm = 105f)
        assertEquals(Trip.State(startKm = 105f), Trip.gear(parked, park = false, now = 11 * min, odoKm = 105f))
    }

    @Test fun restartingWhileDrivingKeepsTheTrip() {
        assertEquals(driving, Trip.gear(driving, park = false, now = 60 * min, odoKm = 120f))
    }

    @Test fun efficiencyInTheTrucksUnits() {
        assertEquals("2.0 mi/kWh", Trip.efficiency(13_650f, 27.3f * 1609.344f, miles = true))  // GM's own Current Trip photo
        assertEquals("3.5 km/kWh", Trip.efficiency(9200f, 32_000f, miles = false))
        assertEquals(null, Trip.efficiency(300f, 500f, miles = true))  // under half a mile
        assertEquals(4000f, Trip.State(startKm = 100f, speedM = 9f).meters(104f))
    }
}

class CallAndWeatherTest {
    @Test fun callLine() {
        assertEquals("Incoming call", Call.line(Call.INCOMING, 0))
        assertEquals("On hold", Call.line(Call.ON_HOLD, 90))
        assertEquals("4:07", Call.line(Call.IN_CALL, 247))
        assertEquals("1:02:30", Call.line(Call.IN_CALL, 3750))
    }

    @Test fun weatherIcons() {
        assertEquals("☀️", Weather.icon(0))
        assertEquals("🌧️", Weather.icon(63))
        assertEquals("❄️", Weather.icon(73))
        assertEquals("⛈️", Weather.icon(95))
    }
}
