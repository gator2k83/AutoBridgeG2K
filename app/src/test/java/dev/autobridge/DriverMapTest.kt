package dev.autobridge

import dev.autobridge.DriverMap.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DriverMapTest {
    private val main = Screen(0, "Built-in Screen", 2560, 1600, on = true, private = false, canStart = true)

    @Test fun picksTheDriverDisplayOverOtherScreens() {
        val hud = Screen(3, "HUD", 2400, 1200, on = true, private = false, canStart = true)
        val cluster = Screen(2, "Instrument Cluster", 2000, 810, on = true, private = false, canStart = true)
        assertEquals(cluster, DriverMap.choose(listOf(main, hud, cluster)))
    }

    @Test fun withoutANameTakesTheBiggestOpenDisplay() {
        val small = Screen(2, "Display 2", 800, 480, on = true, private = false, canStart = true)
        val big = Screen(3, "Display 3", 1920, 720, on = true, private = false, canStart = true)
        assertEquals(big, DriverMap.choose(listOf(main, small, big)))
    }

    @Test fun neverTheMainScreenNorClosedOrVirtualOnes() {
        assertNull(DriverMap.choose(listOf(
            main,
            Screen(2, "Cluster", 2000, 810, on = true, private = true, canStart = true),
            Screen(3, "Cluster", 2000, 810, on = true, private = false, canStart = false),
            Screen(4, "Cluster", 2000, 810, on = false, private = false, canStart = true),
            Screen(5, "AppHost CarAppService", 2000, 810, on = true, private = false, canStart = true))))
    }

    @Test fun marginsGiveTheDisplaysShape() {
        val v = DriverMap.config(2000, 810)  // a wide cluster: 720p with bands top and bottom
        assertEquals(listOf(2, 1280, 720, 0, 202, DriverMap.DPI), v.toArray().toList())
        assertEquals(518, v.contentH)
    }

    @Test fun mapStartsRightOfGmsSpeedBlock() {
        val o = DriverMap.offer(2000, 810)
        assertEquals(1400, DriverMap.mapWidth(2000))  // the left 30% is GM's speed block and our card
        assertEquals(DriverMap.config(1400, 810).toArray().toList(), o.take(6))
        // nothing of GM's on the map's left now; 10% of 720 on top; the right 6% of the display is 106 of the map's 1244;
        // GM's bottom strip, 17% of 720
        assertEquals(listOf(0, 72, 106, 122), o.drop(6))
    }
}
