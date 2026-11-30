package dev.autobridge

import android.content.Context
import android.location.LocationManager
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * The next 5 days' weather for the driver display's card while nothing plays. AutoBridge's only use of the internet:
 * the truck's rough location (rounded to about 10 km) goes to Open-Meteo, a free weather service with no account.
 * No signal: the last forecast stays.
 */
object Weather {
    class Day(val name: String, val icon: String, val high: Int, val low: Int)

    @Volatile var days: List<Day> = emptyList()
        private set
    private var askedAt = 0L
    private var busy = false

    /** WMO weather code to a picture. */
    fun icon(code: Int): String = when (code) {
        0 -> "☀️"
        1, 2 -> "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..67, in 80..82 -> "🌧️"
        in 71..77, 85, 86 -> "❄️"
        in 95..99 -> "⛈️"
        else -> "🌡️"
    }

    /** Fetches a new forecast when the last is 30+ minutes old (5 after a failure). Main thread; the fetch runs on its own. */
    fun refresh(c: Context, fahrenheit: Boolean) {
        val now = System.currentTimeMillis()
        if (busy || now - askedAt < if (days.isEmpty()) 5 * 60_000L else 30 * 60_000L) return
        val loc = runCatching {
            val lm = c.getSystemService(LocationManager::class.java)
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull() ?: run { askedAt = now - 5 * 60_000L + 30_000L; return }  // no location yet: look again in 30 s, not every second
        askedAt = now; busy = true
        val url = "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f".format(Locale.US, loc.latitude, loc.longitude) +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=5&timezone=auto" +
            "&temperature_unit=" + if (fahrenheit) "fahrenheit" else "celsius"
        thread(name = "ab-weather") {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000; conn.readTimeout = 10_000
                val d = JSONObject(conn.inputStream.use { it.readBytes().decodeToString() }).getJSONObject("daily")
                val time = d.getJSONArray("time"); val code = d.getJSONArray("weather_code")
                val hi = d.getJSONArray("temperature_2m_max"); val lo = d.getJSONArray("temperature_2m_min")
                days = (0 until time.length()).map { i ->
                    val name = if (i == 0) "Today" else LocalDate.parse(time.getString(i)).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
                    Day(name, icon(code.optInt(i, -1)), hi.getDouble(i).roundToInt(), lo.getDouble(i).roundToInt())
                }
                Log.i("AutoBridge", "weather: ${days.size} days")
            } catch (e: Exception) {
                Log.w("AutoBridge", "weather: not fetched: ${e.javaClass.simpleName}")  // not the message: it can hold the location
            } finally { busy = false }
        }
    }
}
