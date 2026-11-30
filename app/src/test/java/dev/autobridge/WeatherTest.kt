package dev.autobridge

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherTest {
    @Test fun readsOpenMeteo() {
        val json = """{"current":{"time":"2026-11-30T15:00","temperature_2m":-0.5,"apparent_temperature":-4.4,"relative_humidity_2m":86,
            "dew_point_2m":-2.8,"pressure_msl":1012.4,"visibility":3200.0,"wind_speed_10m":19.3,"wind_direction_10m":315,"precipitation":0.3,"weather_code":71},
          "hourly":{"time":["2026-11-30T00:00","2026-11-30T01:00"],"temperature_2m":[1.0,null],"apparent_temperature":[-2.0,-3.0],
            "relative_humidity_2m":[80,81],"dew_point_2m":[-1.0,-1.2],"pressure_msl":[1013.0,1012.8],"visibility":[24140.0,20000.0],
            "wind_speed_10m":[10.0,11.0],"wind_direction_10m":[300,310],"precipitation":[0.0,0.2],"weather_code":[3,71],"precipitation_probability":[10,60]},
          "daily":{"time":["2026-11-30","2026-12-01"],"weather_code":[71,3],"temperature_2m_max":[1.1,-1.0],"temperature_2m_min":[-5.6,-7.2],
            "precipitation_probability_max":[70,20],"uv_index_max":[1.2,0.9]},
          "minutely_15":{"time":["2026-11-30T14:45","2026-11-30T15:00"],"precipitation":[0.1,0.2]}}"""
        val f = Weather.parse(json)
        assertEquals(71, f.now.code); assertEquals(-0.5, f.now.temp, 0.0); assertEquals(0, f.now.pop)  // current has no chance of rain
        assertEquals(2, f.hours.size); assertEquals(60, f.hours[1].pop); assertEquals(true, f.hours[1].temp.isNaN())  // a gap stays a gap
        assertEquals(2, f.days.size); assertEquals(-7.2, f.days[1].low, 0.0)
        assertEquals(0.2, f.quarters[1].second, 0.0)
        assertEquals(34, Weather.temp(f.days[0].high, true)); assertEquals(-6, Weather.temp(f.days[0].low, false))
    }

    @Test fun readsWarningsMostSevereFirst() {
        val json = """{"features":[
          {"properties":{"event":"Wind Advisory","severity":"Minor","headline":"Wind Advisory until 7 PM","description":"","ends":null,"expires":"2026-11-30T19:00:00-05:00"}},
          {"properties":{"event":"Winter Storm Warning","severity":"Severe","headline":"h","description":"* WHAT...Heavy snow. Total\nsnow 6 to 9 inches.\n\n* WHERE...Wayne County.","ends":"2026-12-01T19:00:00-05:00"}}]}"""
        val a = Weather.alerts(json)
        assertEquals(listOf("Winter Storm Warning", "Wind Advisory"), a.map { it.title })
        assertEquals("Heavy snow. Total snow 6 to 9 inches.", a[0].text)
        assertEquals("Wind Advisory until 7 PM", a[1].text)  // no WHAT: the headline
        assertEquals(19, a[1].ends?.hour)  // no end time: when it expires
    }
}
