package dev.autobridge

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

/**
 * This trip, for the driver display's card: its distance and the energy it used. A new trip starts when the truck
 * leaves Park after more than 10 minutes in it; a short stop, a phone reconnecting or AutoBridge restarting mid-drive
 * keeps the same trip (it's saved).
 */
object Trip {
    const val NEW_TRIP_MS = 10 * 60_000L

    /** [startKm]: the odometer when the trip began; [speedM]: metres added up from the speed (trucks that don't share the
     *  odometer); [wh]: energy out of the battery, regen taken back off; [parkedAt]: when it went into Park, 0 while not in Park. */
    data class State(val startKm: Float? = null, val speedM: Float = 0f, val wh: Float = 0f, val parkedAt: Long = 0L) {
        fun meters(odoKm: Float?): Float = if (startKm != null && odoKm != null) (odoKm - startKm) * 1000 else speedM
    }

    /** The gear at [now]: Park starts the clock; leaving Park after more than 10 minutes in it starts a new trip at [odoKm]. */
    fun gear(s: State, park: Boolean, now: Long, odoKm: Float?): State = when {
        park -> if (s.parkedAt == 0L) s.copy(parkedAt = now) else s
        s.parkedAt != 0L && now - s.parkedAt > NEW_TRIP_MS -> State(startKm = odoKm)
        else -> s.copy(parkedAt = 0L)
    }

    /** The battery went from [before] to [after] Wh: a drop is energy used, a rise (regen) gives some back; nothing while
     *  charging. Power x time missed about 30% on the Sierra: it only sends whole kW, and only when the number changes. */
    fun battery(s: State, before: Float?, after: Float?, charging: Boolean): State =
        if (before == null || after == null || charging) s else s.copy(wh = s.wh + before - after)

    /** Miles (or km) per kWh; null for the first half mile, while the number still jumps around. */
    fun perKwh(wh: Float, meters: Float, miles: Boolean): Float? =
        if (meters < 800f || wh <= 0f) null else meters / (if (miles) 1609.344f else 1000f) / (wh / 1000f)

    /** "2.0 mi/kWh" like GM's Current Trip (or "3.2 km/kWh"). */
    fun efficiency(wh: Float, meters: Float, miles: Boolean): String? =
        perKwh(wh, meters, miles)?.let { String.format(Locale.US, "%.1f %s/kWh", it, if (miles) "mi" else "km") }

    @Volatile var now = State()
        private set
    private var prefs: SharedPreferences? = null
    private var savedAt = 0L

    fun load(c: Context) {
        val p = c.getSharedPreferences("trip", Context.MODE_PRIVATE).also { prefs = it }
        now = State(if (p.contains("startKm")) p.getFloat("startKm", 0f) else null, p.getFloat("speedM", 0f), p.getFloat("wh", 0f), p.getLong("parkedAt", 0L))
    }

    /** Changes the trip; saved at most every 10 s while driving, at once when [now] matters (gear changes). */
    fun update(save: Boolean = false, f: (State) -> State) {
        val s = f(now).also { now = it }
        val t = System.currentTimeMillis()
        if (!save && t - savedAt < 10_000) return
        savedAt = t
        prefs?.edit()?.apply {
            if (s.startKm != null) putFloat("startKm", s.startKm) else remove("startKm")
            putFloat("speedM", s.speedM); putFloat("wh", s.wh); putLong("parkedAt", s.parkedAt)
        }?.apply()
    }
}
