package dev.autobridge

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock

/** The phone call Android Auto reports (bridge.cpp, Phone), for the driver display's card. [now] null: no call. */
object Call {
    const val IN_CALL = 1; const val ON_HOLD = 2; const val INACTIVE = 3; const val INCOMING = 4

    /** [since]: elapsedRealtime when the call started, so the card's timer runs between Android Auto's updates. */
    class Now(val state: Int, val name: String, val since: Long, val photo: Bitmap?)

    @Volatile var now: Now? = null
        private set

    fun status(state: Int, sec: Int, name: String?, number: String?, photo: ByteArray?) {
        if (state == INACTIVE || state == 0) { now = null; return }
        val who = name?.takeIf { it.isNotBlank() } ?: number?.takeIf { it.isNotBlank() } ?: "Unknown caller"
        val prev = now
        // The same caller's photo comes with every update: decode it once.
        val pic = if (prev?.name == who && prev.photo != null) prev.photo else photo?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
        now = Now(state, who, SystemClock.elapsedRealtime() - sec * 1000L, pic)
    }

    fun ended() { now = null }

    /** The line under the name: "Incoming call", "On hold", or how long you've been talking ("4:07", "1:02:30"). */
    fun line(state: Int, sec: Long): String = when (state) {
        INCOMING -> "Incoming call"
        ON_HOLD -> "On hold"
        else -> if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)
    }
}
