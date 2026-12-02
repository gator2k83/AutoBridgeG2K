package dev.autobridge

import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * The weather for the driver display's card and the weather card (hold P). The truck's rough location (rounded to
 * about 1 km) goes to Open-Meteo, a free weather service with no account; in the US also to the National Weather
 * Service for warnings. No signal: the last forecast stays. Everything is kept metric and converted for display.
 */
object Weather {
    class Hour(val name: String, val icon: String, val temp: Int, val pop: Int)
    class Day(val name: String, val icon: String, val high: Int, val low: Int)

    /** One moment: °C, % humidity, hPa, metres of visibility, km/h, mm of rain or snow in the hour (or 15 min). */
    class Sample(
        val time: LocalDateTime, val temp: Double, val feels: Double, val humidity: Int, val dew: Double, val pressure: Double,
        val visibility: Double, val wind: Double, val windDir: Int, val pop: Int, val rain: Double, val code: Int,
        val day: Boolean = true,
    )
    class Daily(val date: LocalDate, val code: Int, val high: Double, val low: Double, val pop: Int, val uv: Double)
    class Alert(val title: String, val text: String, val ends: ZonedDateTime?)
    class Forecast(
        val now: Sample, val days: List<Daily>, val hours: List<Sample>, val quarters: List<Pair<LocalDateTime, Double>>,
        val place: String = "", val alerts: List<Alert> = emptyList(), val lat: Double = 0.0, val lon: Double = 0.0,
    )

    @Volatile var forecast: Forecast? = null
        private set
    /** Why there's no forecast yet ("No location yet", "No internet"), or "" while fetching. */
    @Volatile var problem = ""
        private set
    /** Called on the main thread after a new forecast arrives. */
    var onUpdate: (() -> Unit)? = null
    @Volatile private var askedAt = 0L
    @Volatile private var busy = false  // set on the weather thread, read on the main one
    private val main by lazy { Handler(Looper.getMainLooper()) }  // lazy: unit tests have no main looper

    /** WMO weather code to a picture; a clear or mostly clear night is the moon. */
    fun icon(code: Int, day: Boolean = true): String = when (code) {
        0, 1, 2 -> if (!day) "🌙" else if (code == 0) "☀️" else "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..67, in 80..82 -> "🌧️"
        in 71..77, 85, 86 -> "❄️"
        in 95..99 -> "⛈️"
        else -> "🌡️"
    }

    /** WMO weather code in words. */
    fun words(code: Int): String = when (code) {
        0 -> "Clear"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"; 56, 57 -> "Freezing drizzle"; 61 -> "Light rain"; 63 -> "Rain"; 65 -> "Heavy rain"
        66, 67 -> "Freezing rain"; 71 -> "Light snow"; 73 -> "Snow"; 75 -> "Heavy snow"; 77 -> "Snow grains"
        80, 81, 82 -> "Showers"; 85, 86 -> "Snow showers"; 95 -> "Thunderstorm"; 96, 99 -> "Thunderstorm, hail"
        else -> ""
    }

    fun temp(c: Double, fahrenheit: Boolean) = (if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt()

    /** The Silverado driver display's 5 days. */
    fun days(fahrenheit: Boolean): List<Day> = upcoming(forecast).take(5).mapIndexed { i, d ->
        Day(if (i == 0) "Today" else d.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.US), icon(d.code), temp(d.high, fahrenheit), temp(d.low, fahrenheit))
    }

    /** Right now: the current reading, or this hour's forecast when that reading is over an hour old (no signal). */
    fun current(f: Forecast, at: LocalDateTime = LocalDateTime.now()): Sample =
        if (!f.now.time.isBefore(at.minusHours(1))) f.now else f.hours.lastOrNull { !it.time.isAfter(at) } ?: f.now

    /** The driver display's next 5 hours: Now, then the next 4 hours ("5 PM", or "17:00" with [h24]). */
    fun hours(fahrenheit: Boolean, h24: Boolean, at: LocalDateTime = LocalDateTime.now(), f: Forecast? = forecast): List<Hour> {
        f ?: return emptyList()
        val now = current(f, at)
        val pop = f.hours.lastOrNull { !it.time.isAfter(at) }?.pop ?: 0  // the current reading has no rain chance; this hour's does
        val next = f.hours.filter { it.time.isAfter(at) }.take(4)
        val fmt = java.time.format.DateTimeFormatter.ofPattern(if (h24) "H:mm" else "h a", Locale.US)
        return listOf(Hour("Now", icon(now.code, now.day), temp(now.temp, fahrenheit), pop)) +
            next.map { Hour(it.time.format(fmt), icon(it.code, it.day), temp(it.temp, fahrenheit), it.pop) }
    }

    /** The kind of sky for a WMO code: sun, partly, snow, rain or cloud. */
    fun kind(code: Int) = when (code) {
        0 -> "sun"; 1, 2 -> "partly"; in 71..77, 85, 86 -> "snow"; in 51..67, in 80..82, in 95..99 -> "rain"; else -> "cloud"
    }

    /** The sky behind the driver display's hours, from right now: sun, partly, cloud, rain, snow or night. */
    fun sky(f: Forecast?, at: LocalDateTime = LocalDateTime.now()): String {
        f ?: return ""
        val now = current(f, at)
        return if (!now.day && now.code in 0..2) "night" else kind(now.code)
    }

    /** The forecast's days from today on: a forecast kept from yesterday (no signal) doesn't call yesterday "Today". */
    fun upcoming(f: Forecast?, today: LocalDate = LocalDate.now()) = f?.days.orEmpty().filter { !it.date.isBefore(today) }

    /** Fetches a new forecast when the last is [maxAge]+ old (5 minutes after a failure). Main thread; the fetch runs on its own. */
    fun refresh(c: Context, maxAge: Long = 30 * 60_000L) {
        val now = System.currentTimeMillis()
        if (busy || now - askedAt < if (forecast == null) 5 * 60_000L else maxAge) return
        askedAt = now  // also without a location: the driver card asks every second
        val loc = runCatching {
            val lm = c.getSystemService(LocationManager::class.java)
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull() ?: run { problem = "No location yet"; main.post { onUpdate?.invoke() }; return }
        busy = true; problem = ""
        val lat = (loc.latitude * 100).roundToInt() / 100.0; val lon = (loc.longitude * 100).roundToInt() / 100.0  // about 1 km: the right town
        val vars = "is_day,temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,pressure_msl,visibility,wind_speed_10m,wind_direction_10m,precipitation,weather_code"
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=$vars&hourly=$vars,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max" +
            "&minutely_15=precipitation&past_minutely_15=1&forecast_minutely_15=8&forecast_days=7&timezone=auto"
        thread(name = "ab-weather") {
            try {
                val f = parse(get(url))
                val a = runCatching { Geocoder(c, Locale.US).getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
                val place = listOfNotNull(a?.locality ?: a?.subAdminArea, a?.adminArea).joinToString(", ")
                // Warnings: the National Weather Service only covers the US.
                val alerts = if ((a?.countryCode ?: Locale.getDefault().country) != "US") emptyList()
                    else runCatching { alerts(get("https://api.weather.gov/alerts/active?point=$lat,$lon")) }
                        .onFailure { Log.w("AutoBridge", "weather: no alerts: $it") }.getOrDefault(emptyList())
                forecast = Forecast(f.now, f.days, f.hours, f.quarters, place, alerts, lat, lon); problem = ""
                Log.i("AutoBridge", "weather: ${f.days.size} days, ${f.hours.size} hours, ${alerts.size} alerts")
                main.post { onUpdate?.invoke() }
            } catch (e: Exception) {
                Log.w("AutoBridge", "weather: not fetched: $e")
                problem = "No internet"; main.post { onUpdate?.invoke() }
            } finally { busy = false }
        }
    }

    /** A plain GET. Background thread. */
    fun get(url: String): String = (URL(url).openConnection() as HttpURLConnection).run {
        connectTimeout = 10_000; readTimeout = 10_000
        setRequestProperty("User-Agent", "AutoBridge/1.0 (Android Automotive car app)")  // weather.gov refuses requests without one
        inputStream.use { it.readBytes().decodeToString() }
    }

    /** Open-Meteo's answer to a Forecast (no place or alerts yet). */
    fun parse(json: String): Forecast {
        val o = JSONObject(json)
        fun JSONObject.num(k: String, i: Int?) = if (i == null) optDouble(k) else optJSONArray(k)?.optDouble(i) ?: Double.NaN
        fun sample(s: JSONObject, i: Int?) = Sample(
            LocalDateTime.parse(if (i == null) s.getString("time") else s.getJSONArray("time").getString(i)),
            s.num("temperature_2m", i), s.num("apparent_temperature", i), s.num("relative_humidity_2m", i).toInt(),
            s.num("dew_point_2m", i), s.num("pressure_msl", i), s.num("visibility", i), s.num("wind_speed_10m", i),
            s.num("wind_direction_10m", i).toInt(), s.num("precipitation_probability", i).let { if (it.isNaN()) 0 else it.toInt() },
            s.num("precipitation", i).let { if (it.isNaN()) 0.0 else it }, s.num("weather_code", i).toInt(),
            s.num("is_day", i).let { it.isNaN() || it != 0.0 },
        )
        val h = o.getJSONObject("hourly"); val d = o.getJSONObject("daily")
        val q = o.optJSONObject("minutely_15")
        return Forecast(
            now = sample(o.getJSONObject("current"), null),
            days = (0 until d.getJSONArray("time").length()).map { i ->
                Daily(LocalDate.parse(d.getJSONArray("time").getString(i)), d.num("weather_code", i).toInt(), d.num("temperature_2m_max", i),
                    d.num("temperature_2m_min", i), d.num("precipitation_probability_max", i).let { if (it.isNaN()) 0 else it.toInt() }, d.num("uv_index_max", i))
            },
            hours = (0 until h.getJSONArray("time").length()).map { sample(h, it) },
            quarters = if (q == null) emptyList() else (0 until q.getJSONArray("time").length()).map { i ->
                LocalDateTime.parse(q.getJSONArray("time").getString(i)) to q.num("precipitation", i).let { if (it.isNaN()) 0.0 else it }
            },
        )
    }

    private val WHAT = Regex("""\* WHAT\.\.\.(.+?)(\n\s*\n|$)""", RegexOption.DOT_MATCHES_ALL)

    /** The National Weather Service's active alerts, the most severe first. */
    fun alerts(json: String): List<Alert> {
        val f = JSONObject(json).getJSONArray("features")
        val rank = listOf("Extreme", "Severe", "Moderate", "Minor")
        return (0 until f.length()).map { f.getJSONObject(it).getJSONObject("properties") }
            .sortedBy { rank.indexOf(it.optString("severity")).let { r -> if (r < 0) rank.size else r } }
            .map { p ->
                val what = WHAT.find(p.optString("description"))?.groupValues?.get(1)?.replace(Regex("\\s+"), " ")?.trim()
                val ends = p.optString("ends").takeIf { it.isNotEmpty() && it != "null" } ?: p.optString("expires")
                Alert(p.optString("event"), what ?: p.optString("headline"), runCatching { ZonedDateTime.parse(ends) }.getOrNull())
            }
    }
}
