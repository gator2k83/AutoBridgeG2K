package dev.autobridge

import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.service.media.MediaBrowserService

/**
 * The phone's now playing, published to the truck as a media source, so GM's dashboard, the Media
 * card and the steering-wheel media buttons work with Android Auto.
 *
 * One MediaSession for the whole process life: GM's dashboard attaches to the session once, and a
 * replaced session leaves it frozen on an old song (SierraLink's finding).
 */
object NowPlaying {
    // Android Auto's key codes (same as Android's): next, previous, play, pause.
    private const val NEXT = 87; private const val PREVIOUS = 88
    private const val PLAY = 126; private const val PAUSE = 127

    private var session: MediaSession? = null
    private var meta = MediaMetadata.Builder()
    private var state = PlaybackState.STATE_NONE
    private var positionSec = 0
    /** The phone app playing (Android Auto's media_source, e.g. "Spotify"), for the driver display's card. */
    @Volatile var source: String? = null
        private set

    @Synchronized fun session(context: Context): MediaSession = session ?: MediaSession(context.applicationContext, "AutoBridge").also { s ->
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = key(PLAY)
            override fun onPause() = key(PAUSE)
            override fun onSkipToNext() = key(NEXT)
            override fun onSkipToPrevious() = key(PREVIOUS)
            override fun onStop() = key(PAUSE)
            override fun onMediaButtonEvent(intent: Intent): Boolean {
                val e = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return super.onMediaButtonEvent(intent)
                // Logged so a sent log shows what each steering-wheel button sends.
                Log.i("AutoBridge", "media button: ${KeyEvent.keyCodeToString(e.keyCode)} ${if (e.action == KeyEvent.ACTION_DOWN) "down" else "up"}" +
                    " repeat ${e.repeatCount} held ${e.eventTime - e.downTime} ms")
                if (e.keyCode !in MUSIC_KEYS || Settings.silverado(context.applicationContext)) return super.onMediaButtonEvent(intent)
                // Press and hold the music button: Android Auto <-> Equalizer. A short press still plays or pauses.
                val long = e.repeatCount > 0 || e.isLongPress || (e.action == KeyEvent.ACTION_UP && e.eventTime - e.downTime >= LONG_MS)
                when {
                    e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 -> held = false
                    long && !held -> { held = true; toggleEq(context.applicationContext) }
                    e.action == KeyEvent.ACTION_UP && !held -> when (e.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY -> key(PLAY)
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> key(PAUSE)
                        else -> key(if (state == PlaybackState.STATE_PLAYING) PAUSE else PLAY)
                    }
                }
                return true
            }
        })
        session = s
    }

    private fun key(code: Int) { BridgeService.instance?.key(code) }

    private val MUSIC_KEYS = setOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MUSIC)
    private const val LONG_MS = 600L
    private var held = false  // this press already switched screens: its release does nothing more

    /** AutoBridge to the front, then the Equalizer opens, or closes back to Android Auto if it's open (MainActivity). */
    private fun toggleEq(c: Context) {
        Log.i("AutoBridge", "media button held: Android Auto <-> Equalizer")
        runCatching {
            c.startActivity(Intent(c, MainActivity::class.java).setAction(MainActivity.TOGGLE_EQ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Log.w("AutoBridge", "could not bring up the Equalizer: $it") }
    }

    /** Phone connected: claim the truck's media source right away, as OCBM does, before FM can. */
    @Synchronized fun connected(context: Context) {
        val s = session(context)
        meta = MediaMetadata.Builder()  // nothing from the last drive (artist, cover) on the dashboard
        source = null
        meta.putString(MediaMetadata.METADATA_KEY_TITLE, "Android Auto").putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "Android Auto")
        s.setMetadata(meta.build())
        state = PlaybackState.STATE_BUFFERING
        publishState()
        s.isActive = true
    }

    @Synchronized fun disconnected() {
        state = PlaybackState.STATE_STOPPED
        publishState()
    }

    /** Fields the phone left out keep their last value. */
    @Synchronized fun metadata(song: String?, artist: String?, album: String?, art: ByteArray?, durationSec: Int) {
        val s = session ?: return
        song?.let { meta.putString(MediaMetadata.METADATA_KEY_TITLE, it).putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, it) }
        artist?.let { meta.putString(MediaMetadata.METADATA_KEY_ARTIST, it).putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, it) }
        album?.let { meta.putString(MediaMetadata.METADATA_KEY_ALBUM, it) }
        if (durationSec >= 0) meta.putLong(MediaMetadata.METADATA_KEY_DURATION, durationSec * 1000L)
        art?.let { bytes ->
            // Small art: full-size covers made GM's cluster show the title without a picture (OCBM).
            // Decoded at reduced size: this runs on the session thread, and a full-size cover stalled sound and picture.
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
            var sample = 1
            while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= 512) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.let { b ->
                val small = scaled(b, 512)
                meta.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, small).putBitmap(MediaMetadata.METADATA_KEY_ART, small)
            }
        }
        s.setMetadata(meta.build())
    }

    /** [phoneState]: 1 stopped, 2 playing, 3 paused (Android Auto's MediaPlaybackStatus). */
    @Synchronized fun playback(phoneState: Int, positionSec: Int, source: String? = null) {
        if (!source.isNullOrBlank()) this.source = source
        state = when (phoneState) {
            2 -> PlaybackState.STATE_PLAYING
            3 -> PlaybackState.STATE_PAUSED
            1 -> PlaybackState.STATE_STOPPED
            else -> state
        }
        if (positionSec >= 0) this.positionSec = positionSec
        publishState()
    }

    private fun publishState() {
        val s = session ?: return
        s.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
            .setState(state, positionSec * 1000L, if (state == PlaybackState.STATE_PLAYING) 1f else 0f, SystemClock.elapsedRealtime())
            .build())
    }

    internal fun scaled(b: Bitmap, max: Int): Bitmap {
        val big = maxOf(b.width, b.height)
        return if (big <= max) b else Bitmap.createScaledBitmap(b, b.width * max / big, b.height * max / big, true)
    }
}

/** Makes AutoBridge a media source the truck lists (Media card, source switcher, dashboard). Nothing to browse. */
class MediaService : MediaBrowserService() {
    override fun onCreate() {
        super.onCreate()
        sessionToken = NowPlaying.session(this).sessionToken
    }
    /**
     * Only the truck's own apps (media card, source switcher, dashboard) may control the music: another installed app
     * could otherwise pause or skip it. An app that can't be looked up is let in and logged, so GM's media card can't
     * be locked out by a lookup that fails on this truck.
     */
    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        // Our own uid, or a system uid in any driver profile (uid = profile * 100000 + app id).
        if (clientUid == android.os.Process.myUid() || clientUid % 100_000 < android.os.Process.FIRST_APPLICATION_UID) return BrowserRoot("root", null)
        val flags = runCatching { packageManager.getApplicationInfo(clientPackageName, 0).flags }
            .getOrElse { android.util.Log.w("AutoBridge", "media: can't look up $clientPackageName; letting it in"); return BrowserRoot("root", null) }
        if (flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) return BrowserRoot("root", null)
        android.util.Log.i("AutoBridge", "media: refused $clientPackageName (not one of the truck's own apps)")
        return null
    }
    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) = result.sendResult(mutableListOf())
}
