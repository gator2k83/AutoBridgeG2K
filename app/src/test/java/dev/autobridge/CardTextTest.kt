package dev.autobridge

import androidx.car.app.model.Distance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class CardTextTest {
    private val sixPm = LocalTime.of(18, 0)

    @Test fun arrivalUsesAndroidAutosOwnDistance() {
        // 12 minutes away, 4.2 mi as Android Auto shows it
        assertEquals("Arrive 6:12 PM · 4.2 mi", CardText.arrival(720, 6759, 4200, Distance.UNIT_MILES, sixPm, h24 = false, miles = true))
        assertEquals("Arrive 18:12 · 4.2 mi", CardText.arrival(720, 6759, 4200, Distance.UNIT_MILES, sixPm, h24 = true, miles = true))
    }

    @Test fun arrivalFallsBackToMetresInTheTrucksUnits() {
        assertEquals("Arrive 6:12 PM · 4.2 mi", CardText.arrival(720, 6759, -1, 0, sixPm, h24 = false, miles = true))
        assertEquals("Arrive 6:12 PM · 6.8 km", CardText.arrival(720, 6759, -1, 0, sixPm, h24 = false, miles = false))
        assertEquals("Arrive 6:12 PM · 12 mi", CardText.arrival(720, -1, 12300, Distance.UNIT_MILES, sixPm, h24 = false, miles = true))
    }

    @Test fun noArrivalUntilAndroidAutoSaysWhen() {
        assertNull(CardText.arrival(-1, 6759, 4200, Distance.UNIT_MILES, sixPm, h24 = false, miles = true))
        assertEquals("Arrive 6:12 PM", CardText.arrival(720, -1, -1, 0, sixPm, h24 = false, miles = true))
    }

    @Test fun chargingShowsPowerAndTimeToTheLimit() {
        val t = Truck(chargeState = 1, rateMw = -11_000_000f, chargeSec = 4800, chargeLimit = 80f)
        val (top, bottom) = CardText.charging(t, sixPm)
        assertEquals("Charging · 11 kW", top)
        assertEquals("80% in ${BarText.duration(4800)}", bottom)
    }
}
