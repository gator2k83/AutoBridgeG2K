package dev.autobridge

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A 10-band graphic EQ for Android Auto's music (48 kHz, 16-bit, stereo), done in software so it
 * works on any car. Nine bands are peaking biquads and the top one is an "Air" high shelf (RBJ cookbook).
 * A preamp lowers the level by half the peak of the whole curve (crossover included), and a soft limiter above
 * -1 dBFS eases what still overshoots, so boosting never hard-clips and the music doesn't get much quieter.
 */
class Equalizer(private val rate: Int = 48_000) {
    /** dB per band, -12..12. Replaced as a whole, so the audio thread always sees a consistent set. */
    @Volatile var gains: FloatArray = FloatArray(BANDS.size)
        set(v) { field = v.copyOf(); dirty = true }
    @Volatile var enabled = true
    /** Crossover (Sierra): everything below this many Hz is cut, 24 dB an octave; 0 is off. */
    @Volatile var cutHz = 0
        set(v) { field = v; dirty = true }
    /** Mono bass (Sierra): below [MONO_HZ] left and right play the same bass; above it stays stereo. */
    @Volatile var monoBass = false
        set(v) { field = v; dirty = true }

    @Volatile private var dirty = true
    // The audio thread's copies of the crossover settings, taken in rebuild(). Linkwitz-Riley: two Butterworth stages each.
    private var cut = 0
    private var mono = false
    private var cutCoef = DoubleArray(5)
    private val cutState = Array(2) { Array(2) { DoubleArray(4) } }  // per channel, per stage
    private val monoLp = pass(MONO_HZ, low = true)
    private val monoHp = pass(MONO_HZ, low = false)
    private val monoLowState = Array(2) { DoubleArray(4) }  // the mixed bass, per stage
    private val monoHighState = Array(2) { Array(2) { DoubleArray(4) } }
    private var active = IntArray(0)  // bands not at 0 dB; kept here so the audio thread allocates nothing
    private var coef = Array(BANDS.size) { DoubleArray(5) }  // b0 b1 b2 a1 a2, normalised
    private val state = Array(2) { Array(BANDS.size) { DoubleArray(4) } }  // per channel: x1 x2 y1 y2
    private var preamp = 1.0

    /** Even volume (Sierra): loud songs are slowly turned down and quiet ones up a little, toward one level. */
    @Volatile var level = false

    /** Processes interleaved stereo 16-bit little-endian PCM in place, then meters it while the EQ page is open. */
    fun process(pcm: ByteArray) {
        if (enabled) equalize(pcm)
        if (level) level(pcm)
        if (metering) meter(pcm)
        processed += pcm.size / 4
    }

    // ---- the EQ page's light meter ----

    /** Set while the EQ page is open; otherwise metering costs nothing. */
    @Volatile var metering = false
    /** The newest loudness per band, 0..1 (-54..0 dBFS), after the EQ. Written by the audio thread; the UI shows [levelsHeard]. */
    val levels = FloatArray(BANDS.size)
    /** Frames through [process]; the speaker track gets the same frames in the same order. Audio thread only. */
    private var processed = 0L
    // Each ~33 ms reading, tagged with the frame it ends on, so the lights can wait for the speakers.
    private val ring = Array(RING) { FloatArray(BANDS.size) }
    private val ringFrame = LongArray(RING)
    @Volatile private var ringHead = 0
    // The frame the speakers were playing at [playNanos] (System.nanoTime), from the track's timestamp.
    @Volatile private var playFrame = -1L
    @Volatile private var playNanos = 0L

    /**
     * Called by the music writer after each write: [unheard] frames it has written are not out of the
     * speakers yet as of [atNanos]. Same thread as [process].
     */
    fun heard(unheard: Long, atNanos: Long) { playFrame = processed - unheard; playNanos = atNanos }

    /**
     * The levels for what the speakers play at [nowNanos], or null when nothing is playing then.
     * Readings are taken before the music goes into the truck's ~1 s speaker buffer, so showing the
     * newest one put the lights a second ahead of the beat (0.8.0).
     */
    fun levelsHeard(nowNanos: Long): FloatArray? {
        val head = ringHead
        if (head == 0) return null
        val at = if (playFrame < 0) ringFrame[(head - 1) % RING]  // no timestamp yet: newest
                 else playFrame + (nowNanos - playNanos) * rate / 1_000_000_000
        for (n in 1..minOf(head, RING)) {
            val i = (head - n) % RING
            if (ringFrame[i] <= at) return ring[i].takeIf { at - ringFrame[i] < rate / 4 }  // a gap: the music stopped
        }
        return ring[head % RING].takeIf { head >= RING }  // the speakers are further behind than we keep: show the oldest
    }

    private val meterCoef = Array(BANDS.size) { bandPass(BANDS[it], Q) }
    private val meterState = Array(BANDS.size) { DoubleArray(4) }
    private val meterSum = DoubleArray(BANDS.size)
    private var meterFrames = 0

    /** Band-pass each band on the mono mix (after the EQ, so the lights show what you hear), RMS every ~33 ms. */
    private fun meter(pcm: ByteArray) {
        var i = 0
        while (i + 3 < pcm.size) {
            val l = (pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)
            val r = (pcm[i + 2].toInt() and 0xff) or (pcm[i + 3].toInt() shl 8)
            val x = (l + r) / 65536.0
            for (b in meterCoef.indices) {
                val c = meterCoef[b]; val s = meterState[b]
                val y = c[0] * x + c[1] * s[0] + c[2] * s[1] - c[3] * s[2] - c[4] * s[3]
                s[1] = s[0]; s[0] = x; s[3] = s[2]; s[2] = y
                meterSum[b] += y * y
            }
            i += 4
            if (++meterFrames == rate / 30) {
                for (b in levels.indices) {
                    val db = 10 * kotlin.math.log10(meterSum[b] / meterFrames * 2 + 1e-12)  // *2: a full-scale sine reads 0 dB
                    levels[b] = ((db + 54) / 54).toFloat().coerceIn(0f, 1f)
                    meterSum[b] = 0.0
                }
                meterFrames = 0
                val h = ringHead % RING
                levels.copyInto(ring[h]); ringFrame[h] = processed + i / 4
                ringHead++
            }
        }
    }

    private fun bandPass(f: Double, q: Double): DoubleArray {  // RBJ band-pass, 0 dB at the centre
        val w = 2 * PI * f / rate
        val alpha = sin(w) / (2 * q)
        val a0 = 1 + alpha
        return doubleArrayOf(alpha / a0, 0.0, -alpha / a0, -2 * cos(w) / a0, (1 - alpha) / a0)
    }

    private fun equalize(pcm: ByteArray) {
        if (dirty) rebuild()
        if (active.isEmpty() && cut == 0 && !mono) return
        var i = 0
        while (i + 3 < pcm.size) {  // a frame at a time: mono bass needs both sides together
            var l = bands(((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)) * preamp, 0)
            var r = bands(((pcm[i + 2].toInt() and 0xff) or (pcm[i + 3].toInt() shl 8)) * preamp, 1)
            if (cut > 0) {
                l = step(cutCoef, cutState[0][1], step(cutCoef, cutState[0][0], l))
                r = step(cutCoef, cutState[1][1], step(cutCoef, cutState[1][0], r))
            }
            if (mono) {  // the low half of a Linkwitz-Riley split adds back to the high half with no dip
                val low = step(monoLp, monoLowState[1], step(monoLp, monoLowState[0], (l + r) / 2))
                l = step(monoHp, monoHighState[0][1], step(monoHp, monoHighState[0][0], l)) + low
                r = step(monoHp, monoHighState[1][1], step(monoHp, monoHighState[1][0], r)) + low
            }
            val a = softClip(l); val b = softClip(r)
            pcm[i] = a.toByte(); pcm[i + 1] = (a shr 8).toByte(); pcm[i + 2] = b.toByte(); pcm[i + 3] = (b shr 8).toByte()
            i += 4
        }
    }

    // ---- even volume ----

    private var loud = 0.0     // mean square over the last few seconds of music (silence skipped)
    private var levelDb = 0.0  // the gain now, moved toward the target at most RATE_DB a second

    /**
     * Measures how loud the last few seconds were and eases the gain toward [TARGET_DB]: at most 1 dB a second, between
     * [CUT_DB] and [BOOST_DB], so a loud song settles down without pumping on every drum hit. Silence and quiet gaps
     * between songs don't count and are never boosted. The limiter catches the rare peak a boost pushes too high.
     */
    private fun level(pcm: ByteArray) {
        val n = pcm.size / 4; if (n == 0) return
        var sum = 0.0; var i = 0
        while (i + 1 < pcm.size) { val x = ((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)).toDouble(); sum += x * x; i += 2 }
        val ms = sum / (n * 2)
        if (ms > GATE) loud += (ms - loud) * (n / (WINDOW_S * rate)).coerceAtMost(1.0)
        val want = if (loud <= GATE) 0.0 else (TARGET_DB - 10 * kotlin.math.log10(loud / FULL)).coerceIn(CUT_DB, BOOST_DB)
        val stepDb = RATE_DB * n / rate
        val from = levelDb
        levelDb += (want - levelDb).coerceIn(-stepDb, stepDb)
        if (from == 0.0 && levelDb == 0.0) return
        // A straight ramp from the old gain to the new across this buffer: no step to click on.
        val g0 = 10.0.pow(from / 20); val g1 = 10.0.pow(levelDb / 20)
        i = 0; var f = 0
        while (i + 3 < pcm.size) {
            val g = g0 + (g1 - g0) * f / n
            for (j in 0..1) {
                val k = i + 2 * j
                val y = softClip(((pcm[k].toInt() and 0xff) or (pcm[k + 1].toInt() shl 8)) * g)
                pcm[k] = y.toByte(); pcm[k + 1] = (y shr 8).toByte()
            }
            i += 4; f++
        }
    }

    private fun bands(x0: Double, ch: Int): Double {
        var x = x0; val st = state[ch]
        for (b in active) x = step(coef[b], st[b], x)
        return x
    }

    private fun step(c: DoubleArray, s: DoubleArray, x: Double): Double {
        val y = c[0] * x + c[1] * s[0] + c[2] * s[1] - c[3] * s[2] - c[4] * s[3]
        s[1] = s[0]; s[0] = x; s[3] = s[2]; s[2] = y
        return y
    }

    /** RBJ Butterworth low- or high-pass (Q 0.707); two in a row make a 24 dB/octave Linkwitz-Riley filter. */
    private fun pass(f: Double, low: Boolean): DoubleArray {
        val w = 2 * PI * f / rate; val cw = cos(w)
        val alpha = sin(w) / (2 * 0.7071067811865476)
        val a0 = 1 + alpha
        val b0 = (if (low) 1 - cw else 1 + cw) / 2
        return doubleArrayOf(b0 / a0, (if (low) 2 * b0 else -2 * b0) / a0, b0 / a0, -2 * cw / a0, (1 - alpha) / a0)
    }

    private fun rebuild() {
        dirty = false
        // Crossover changes start from clean filter memory: an old one would click.
        if (cutHz != cut) { cutState.forEach { ch -> ch.forEach { it.fill(0.0) } }; if (cutHz > 0) cutCoef = pass(cutHz.toDouble(), low = false) }
        cut = cutHz
        if (monoBass && !mono) { monoLowState.forEach { it.fill(0.0) }; monoHighState.forEach { ch -> ch.forEach { it.fill(0.0) } } }
        mono = monoBass
        val g = gains
        coef = Array(BANDS.size) { if (it == AIR) highShelf(BANDS[it], g[it].toDouble()) else peaking(BANDS[it], g[it].toDouble(), Q) }
        val was = active
        active = g.indices.filter { g[it] != 0f }.toIntArray()
        // A band coming back on starts clean: its old filter memory, from minutes ago, would click.
        for (b in active) if (b !in was) { state[0][b].fill(0.0); state[1][b].fill(0.0) }
        // Neighbouring boosts add up, so the headroom comes from the real peak of the whole curve, after the crossover
        // (a bass boost it cuts away needs none). Only half of it in dB: taking it all made Bass and Hip-hop 6-7 dB
        // quieter than EQ off; most music has room left below full scale, and the soft limiter eases the rest.
        val stages = if (cut > 0) coef.toList() + listOf(cutCoef, cutCoef) else coef.toList()
        val peak = (0..240).maxOf { k -> gainAt(stages, 20.0 * 1000.0.pow(k / 240.0)) }
        preamp = 1 / kotlin.math.sqrt(peak.coerceAtLeast(1.0))
    }

    /** Linear gain of [stages] in a row at [f] Hz. */
    private fun gainAt(stages: List<DoubleArray>, f: Double): Double {
        val w = 2 * PI * f / rate
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        return stages.fold(1.0) { acc, c ->
            val nr = c[0] + c[1] * c1 + c[2] * c2; val ni = -(c[1] * s1 + c[2] * s2)
            val dr = 1 + c[3] * c1 + c[4] * c2; val di = -(c[3] * s1 + c[4] * s2)
            acc * kotlin.math.sqrt((nr * nr + ni * ni) / (dr * dr + di * di))
        }
    }

    private fun peaking(f: Double, db: Double, q: Double): DoubleArray {
        val a = 10.0.pow(db / 40)
        val w = 2 * PI * f / rate
        val alpha = sin(w) / (2 * q)
        val a0 = 1 + alpha / a
        return doubleArrayOf((1 + alpha * a) / a0, -2 * cos(w) / a0, (1 - alpha * a) / a0, -2 * cos(w) / a0, (1 - alpha / a) / a0)
    }

    /** RBJ high shelf, slope [S]: the "Air" band. A 16 kHz peak barely works at 48 kHz (+12 dB gave +2 dB at 20 kHz). */
    private fun highShelf(f: Double, db: Double, s: Double = 0.7): DoubleArray {
        val a = 10.0.pow(db / 40)
        val w = 2 * PI * f / rate; val cw = cos(w)
        val alpha = sin(w) / 2 * kotlin.math.sqrt((a + 1 / a) * (1 / s - 1) + 2)
        val sa = 2 * kotlin.math.sqrt(a) * alpha
        val a0 = (a + 1) - (a - 1) * cw + sa
        return doubleArrayOf(
            a * ((a + 1) + (a - 1) * cw + sa) / a0, -2 * a * ((a - 1) + (a + 1) * cw) / a0, a * ((a + 1) + (a - 1) * cw - sa) / a0,
            2 * ((a - 1) - (a + 1) * cw) / a0, ((a + 1) - (a - 1) * cw - sa) / a0,
        )
    }

    companion object {
        /** Band centres; the last is the Air shelf's corner. */
        val BANDS = doubleArrayOf(32.0, 64.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 10000.0)
        val LABELS = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "Air")
        const val MAX_DB = 12f
        private const val Q = 1.41  // one octave wide, so neighbouring bands blend smoothly
        /** The crossover's steps on the EQ page (Sierra); 0 is off. */
        val CUTS = intArrayOf(0, 40, 50, 60, 80, 100, 120)
        /** Mono bass works below this: above every crossover step, so it always has bass left to work on. */
        const val MONO_HZ = 150.0
        private const val AIR = 9

        /** Soft limit above -1 dBFS: unchanged below it, then eased into full scale instead of clipped flat. */
        fun softClip(x: Double): Int {
            val m = kotlin.math.abs(x)
            if (m <= KNEE) return x.roundToInt()
            val y = KNEE + (32767 - KNEE) * kotlin.math.tanh((m - KNEE) / (32767 - KNEE))
            return (if (x < 0) -y else y).roundToInt().coerceIn(-32768, 32767)
        }
        private const val KNEE = 29204.0  // -1 dBFS
        // Even volume: the level it aims for (average, not peak), how far it may move, how fast, over what stretch.
        private const val FULL = 32768.0 * 32768.0
        private const val TARGET_DB = -16.0  // dBFS average: most mastered music sits at -14 to -9, talk lower
        private const val CUT_DB = -10.0
        private const val BOOST_DB = 6.0
        private const val RATE_DB = 1.0
        private const val WINDOW_S = 3.0
        private val GATE = FULL * 1e-5  // -50 dBFS: silence and fades don't count

        /**
         * Small moves on top of the truck's own Bose tuning (see the research report): no preset boosts more than +6 dB.
         * Band order: 32, 64, 125, 250, 500, 1k, 2k, 4k, 8k, Air. A dragged band becomes "Custom" (no preset lit).
         */
        val PRESETS: List<Pair<String, FloatArray>> = listOf(
            "Flat" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Bass" to floatArrayOf(3f, 5f, 3.5f, -1f, -1f, 0f, 0f, 0f, 0.5f, 1f),
            "Rock" to floatArrayOf(1.5f, 3f, 2f, -1f, -1.5f, -0.5f, 1f, 2f, 2f, 2f),
            "Pop" to floatArrayOf(1f, 2.5f, 2f, -1f, -1f, 0f, 1f, 1.5f, 2f, 2f),
            "Hip-hop" to floatArrayOf(4f, 5.5f, 3f, -1f, -1.5f, -0.5f, 0.5f, 1f, 1f, 1.5f),
            "Podcast" to floatArrayOf(-6f, -4f, -1f, -1.5f, 0f, 1f, 2.5f, 2f, 0f, -1f),
        )

        /** The one EQ on Android Auto's music; set from the settings page. Declared after BANDS, which it needs. */
        val music by lazy { Equalizer() }

        private const val RING = 64  // ~2 s of readings: more than the speaker buffer
        fun encode(g: FloatArray) = g.joinToString(",") { it.toString() }
        fun decode(s: String?): FloatArray =
            s?.split(',')?.mapNotNull { it.toFloatOrNull()?.takeIf { g -> g.isFinite() }?.coerceIn(-MAX_DB, MAX_DB) }?.takeIf { it.size == BANDS.size }?.toFloatArray()
                ?: FloatArray(BANDS.size)
    }
}
