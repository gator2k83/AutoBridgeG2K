package dev.autobridge

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rule that hands a truck the Silverado (GM Chevrolet) screens or the Sierra ones. */
class SilveradoTest {
    @Test fun theMakeDecides() {
        assertTrue(Settings.silverado("Chevrolet", wide = false))
        assertTrue(Settings.silverado("CHEVROLET", wide = true))
        assertFalse(Settings.silverado("GMC", wide = true))
        assertFalse(Settings.silverado("GMC Truck", wide = false))
        assertFalse(Settings.silverado("Ford", wide = true))  // another wide car isn't a Silverado
    }

    @Test fun withoutAMakeTheScreenShapeDecides() {
        assertTrue(Settings.silverado("", wide = true))   // Silverado EV: wide, short screen
        assertFalse(Settings.silverado("", wide = false)) // Sierra EV: nearly square
    }
}
