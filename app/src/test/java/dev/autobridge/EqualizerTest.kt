package dev.autobridge

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerTest {
    /** One second of a stereo sine at [f] Hz and amplitude [amp], as 16-bit PCM. */
    private fun sine(f: Double, amp: Double): ByteArray {
        val out = ByteArray(48_000 * 4)
        for (n in 0 until 48_000) {
            val v = (amp * sin(2 * PI * f * n / 48_000)).toInt()
            for (c in 0..1) { val i = n * 4 + c * 2; out[i] = v.toByte(); out[i + 1] = (v shr 8).toByte() }
        }
        return out
    }

    /** RMS of the left channel, skipping the first 0.1 s while the filters settle. */
    private fun rms(pcm: ByteArray): Double {
        var sum = 0.0; var n = 0
        for (i in 4800 * 4 until pcm.size step 4) {
            val v = ((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)).toDouble()
            sum += v * v; n++
        }
        return sqrt(sum / n)
    }

    private fun db(after: Double, before: Double) = 20 * kotlin.math.log10(after / before)

    @Test fun aBandSwitchedBackOnStartsSilent() {
        val eq = Equalizer()
        val bass = FloatArray(Equalizer.BANDS.size).also { it[1] = 6f }
        eq.gains = bass; eq.process(sine(70.0, 20000.0))  // loud bass fills the 64 Hz band's filter memory
        eq.gains = FloatArray(Equalizer.BANDS.size); eq.process(ByteArray(4800 * 4))  // Flat: the band is skipped
        eq.gains = bass
        val after = ByteArray(4800 * 4); eq.process(after)  // back on, over silence: no thump from the old memory
        assertTrue(after.all { it == 0.toByte() })
    }

    @Test fun savedGainsThatArentNumbersAreIgnored() {
        val g = Equalizer.decode(List(Equalizer.BANDS.size) { if (it == 3) "NaN" else "1.5" }.joinToString(","))
        assertTrue(g.all { it == 0f })  // a damaged list falls back to Flat instead of reaching the audio thread
    }

    @Test fun flatLeavesTheMusicUntouched() {
        val pcm = sine(1000.0, 8000.0); val copy = pcm.copyOf()
        Equalizer().process(pcm)
        assertArrayEquals(copy, pcm)
    }

    @Test fun aBandMovesItsOwnFrequencyNotOthers() {
        val eq = Equalizer().apply { gains = FloatArray(10).also { it[5] = -6f } }  // 1 kHz down 6 dB
        val at1k = sine(1000.0, 8000.0); val before = rms(at1k)
        eq.process(at1k)
        assertEquals(-6.0, db(rms(at1k), before), 0.3)
        val eq2 = Equalizer().apply { gains = FloatArray(10).also { it[5] = -6f } }
        val at8k = sine(8000.0, 8000.0); val before8 = rms(at8k)
        eq2.process(at8k)
        assertEquals(0.0, db(rms(at8k), before8), 0.5)  // three octaves away: barely touched
    }

    @Test fun boostsNeverClip() {
        val eq = Equalizer().apply { gains = FloatArray(10) { 12f } }  // everything +12 dB
        val loud = sine(1000.0, 30000.0); val before = rms(loud)
        eq.process(loud)
        // The preamp takes half (6 dB) off first; the limiter eases the rest into full scale instead of wrapping around.
        assertEquals(1.5, db(rms(loud), before), 1.5)
    }

    /** dB change of the last of [seconds] one-second buffers of a 1 kHz tone at [amp], through Even volume only. */
    private fun evened(amp: Double, seconds: Int): Double {
        val eq = Equalizer().apply { enabled = false; level = true }
        var change = 0.0
        repeat(seconds) { val pcm = sine(1000.0, amp); val before = rms(pcm); eq.process(pcm); change = db(rms(pcm), before) }
        return change
    }

    @Test fun evenVolumeSettlesLoudAndQuietSongsTowardOneLevel() {
        assertEquals(-1.0, evened(16000.0, 1), 0.6)     // about -9 dBFS: turned down slowly, 1 dB a second...
        assertEquals(-6.8, evened(16000.0, 15), 0.5)    // ...until it sits at -16 dBFS
        assertEquals(-10.0, evened(32000.0, 20), 0.5)   // very loud: no more than 10 dB down
        assertEquals(6.0, evened(1000.0, 15), 0.5)      // quiet (about -33 dBFS): at most 6 dB up
        val silence = ByteArray(48_000 * 4)
        Equalizer().apply { enabled = false; level = true }.process(silence)
        assertTrue(silence.all { it == 0.toByte() })   // silence is never boosted
    }

    @Test fun thePreampTakesHalfTheBoostAndSkipsWhatTheCrossoverCuts() {
        val bass = FloatArray(10).also { it[0] = 12f }  // 32 Hz +12 dB
        assertEquals(-6.0, through(Equalizer().apply { gains = bass }, 1000.0), 0.5)  // half of 12 dB off everything
        // A 120 Hz crossover cuts that boost away, so the rest of the music isn't turned down for it.
        assertEquals(0.0, through(Equalizer().apply { gains = bass; cutHz = 120 }, 1000.0), 0.5)
    }

    @Test fun offIsBypassAndSettingsSurviveEncoding() {
        val eq = Equalizer().apply { gains = FloatArray(10) { 6f }; enabled = false }
        val pcm = sine(100.0, 8000.0); val copy = pcm.copyOf()
        eq.process(pcm)
        assertArrayEquals(copy, pcm)
        val g = floatArrayOf(1f, -2f, 3f, 0f, 0f, 0f, 0f, 0f, 12f, -12f)
        assertArrayEquals(g, Equalizer.decode(Equalizer.encode(g)), 0f)
        assertTrue(Equalizer.decode("junk").all { it == 0f })
    }

    @Test fun theMeterLightsTheBandThatIsPlaying() {
        val eq = Equalizer().apply { metering = true }
        eq.process(sine(1000.0, 16000.0))
        val loudest = eq.levels.indices.maxByOrNull { eq.levels[it] }
        assertEquals(5, loudest)  // the 1 kHz band
        assertTrue(eq.levels[0] < eq.levels[5] - 0.2f)  // 32 Hz stays far lower
    }

    @Test fun theLightsWaitForTheSpeakers() {
        val eq = Equalizer().apply { metering = true }
        eq.process(sine(1000.0, 16000.0))  // 1 s of music, then 1 s of silence
        eq.process(ByteArray(48_000 * 4))
        eq.heard(unheard = 48_000, atNanos = 0)  // the speakers are a second behind: still on the music
        val playing = eq.levelsHeard(0)!!
        assertEquals(5, playing.indices.maxByOrNull { playing[it] })
        eq.heard(unheard = 0, atNanos = 0)  // caught up: silence
        assertTrue(eq.levelsHeard(0)!!.all { it < 0.05f })
        assertEquals(null, eq.levelsHeard(1_000_000_000))  // a second past anything processed: the music stopped
    }

    @Test fun airShelfLiftsTheTopEndAndLeavesTheMids() {
        val up = { f: Double -> Equalizer().apply { gains = FloatArray(10).also { it[9] = 6f } }.let { eq ->
            val pcm = sine(f, 4000.0); val before = rms(pcm); eq.process(pcm); db(rms(pcm), before) } }
        // Measured after the automatic preamp (-3 dB here), so the lift shows as the gap between 16 kHz and 1 kHz.
        assertEquals(6.0, up(16_000.0) - up(1000.0), 1.0)
        assertEquals(0.0, up(1000.0) - up(250.0), 0.3)
    }

    @Test fun limiterEasesPeaksInsteadOfClipping() {
        assertEquals(1000, Equalizer.softClip(1000.0))  // untouched below -1 dBFS
        assertEquals(-29000, Equalizer.softClip(-29000.0))
        val hot = listOf(30000.0, 40000.0, 100000.0).map(Equalizer::softClip)
        assertTrue(hot == hot.sorted() && hot.all { it <= 32767 } && hot[0] < 30000)  // rising, never past full scale
    }

    @Test fun presetsStayGentle() {
        assertTrue(Equalizer.PRESETS.all { (_, g) -> g.size == 10 && g.all { it <= 6f } })
    }

    /** Like [rms] for channel [ch] (0 left, 1 right). */
    private fun rmsOf(pcm: ByteArray, ch: Int): Double {
        var sum = 0.0; var n = 0
        for (i in 4800 * 4 + ch * 2 until pcm.size step 4) {
            val v = ((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)).toDouble(); sum += v * v; n++
        }
        return sqrt(sum / n)
    }

    private fun through(eq: Equalizer, f: Double) = sine(f, 4000.0).let { pcm -> val before = rms(pcm); eq.process(pcm); db(rms(pcm), before) }

    @Test fun crossoverCutsTheBassBelowItAndLeavesTheRest() {
        val eq = Equalizer().apply { cutHz = 80 }
        assertTrue(through(eq, 30.0) < -20)  // an octave and a half below: mostly gone
        assertEquals(-6.0, through(Equalizer().apply { cutHz = 80 }, 80.0), 0.5)  // -6 dB right at the point (Linkwitz-Riley)
        assertEquals(0.0, through(Equalizer().apply { cutHz = 80 }, 1000.0), 0.2)
        assertEquals(0.0, through(Equalizer(), 30.0), 0.2)  // off by default
    }

    @Test fun monoBassPutsOneSidesBassOnBoth() {
        val left = { f: Double -> ByteArray(48_000 * 4).also { out -> val s = sine(f, 4000.0); for (n in 0 until 48_000) { out[n * 4] = s[n * 4]; out[n * 4 + 1] = s[n * 4 + 1] } } }
        val bass = left(50.0); Equalizer().apply { monoBass = true }.process(bass)
        assertEquals(0.0, db(rmsOf(bass, 1), rmsOf(bass, 0)), 1.0)  // the bass now plays on the right too, as loud
        val treble = left(2000.0); Equalizer().apply { monoBass = true }.process(treble)
        assertTrue(db(rmsOf(treble, 1), rmsOf(treble, 0)) < -40)  // above 150 Hz it stays on its own side
    }

    @Test fun monoBassLeavesSongsWithEvenBassUnchanged() {
        for (f in listOf(40.0, 150.0, 1000.0)) assertEquals(0.0, through(Equalizer().apply { monoBass = true }, f), 0.3)  // no dip at the split
    }
}
