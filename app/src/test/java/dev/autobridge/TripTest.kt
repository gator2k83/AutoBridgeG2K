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

    @Test fun energyIsTheBatteryDropNotCountingCharging() {
        // The 2026-11-30 drive: 150.76 kWh down to 147.57 kWh over 7.7 mi is GM's 2.4 mi/kWh.
        var s = Trip.battery(Trip.State(), 150_760f, 150_000f, charging = false)
        s = Trip.battery(s, 150_000f, 150_100f, charging = false)  // regen gives some back
        s = Trip.battery(s, 150_100f, 147_570f, charging = false)
        assertEquals(3190f, s.wh, 0.5f)
        assertEquals(3190f, Trip.battery(s, 147_570f, 160_000f, charging = true).wh, 0.5f)  // a charge stop isn't "used"
        assertEquals(3190f, Trip.battery(s, null, 147_000f, charging = false).wh, 0.5f)  // first reading after a restart
        assertEquals("2.4 mi/kWh", Trip.efficiency(s.wh, 7.7f * 1609.344f, miles = true))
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
        assertEquals("🌙", Weather.icon(0, day = false))
        assertEquals("☁️", Weather.icon(3, day = false))
    }

    private fun sample(t: String, c: Double, code: Int, pop: Int = 0, day: Boolean = true) =
        Weather.Sample(java.time.LocalDateTime.parse(t), c, c, 80, 20.0, 1015.0, 10000.0, 10.0, 90, pop, 0.0, code, day)

    @Test fun driverCardNextFiveHours() {
        val hours = (14..20).map { sample("2026-11-30T%02d:00".format(it), 26.0 - (it - 14), if (it < 18) 63 else 3, pop = 70 - it * 2) }
        val f = Weather.Forecast(sample("2026-11-30T16:30", 26.1, 61), emptyList(), hours, emptyList())
        val at = java.time.LocalDateTime.parse("2026-11-30T16:39")
        val h = Weather.hours(fahrenheit = true, h24 = false, at = at, f = f)
        assertEquals(listOf("Now", "5 PM", "6 PM", "7 PM", "8 PM"), h.map { it.name })
        assertEquals(79, h[0].temp)  // the current reading, 26.1 °C
        assertEquals(38, h[0].pop)   // this hour's (4 PM) rain chance
        assertEquals(listOf("🌧️", "🌧️", "☁️", "☁️", "☁️"), h.map { it.icon })
        assertEquals("rain", Weather.sky(f, at))
        // A reading kept from over an hour ago: this hour's forecast stands in.
        assertEquals(22, Weather.current(f, at.plusHours(2)).temp.toInt())  // the 6 PM hour
        assertEquals("night", Weather.sky(Weather.Forecast(sample("2026-11-30T22:00", 20.0, 0, day = false), emptyList(), emptyList(), emptyList()),
            java.time.LocalDateTime.parse("2026-11-30T22:10")))
    }
}
