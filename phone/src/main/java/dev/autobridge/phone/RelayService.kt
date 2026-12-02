package dev.autobridge.phone

import dev.autobridge.Pairing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Semaphore
import kotlin.concurrent.thread

/**
 * The car's Wi-Fi hotspot blocks connections from the phone to the car, so Android Auto can't reach
 * the car app directly. Instead the car tells Android Auto to connect to this relay on the phone
 * itself (127.0.0.1:AA_PORT), the car connects out to us on CAR_PORT, and we join the two sockets.
 */
class RelayService : Service() {
    companion object {
        const val AA_PORT = 5280   // must match Wireless.PHONE_AA_PORT in the car app
        const val CAR_PORT = 5300  // must match Wireless.PHONE_CAR_PORT in the car app
        const val LOG_PORT = 5301  // must match Wireless.PHONE_LOG_PORT in the car app
        const val LOG_REQUEST_PORT = 5302  // must match Wireless.PHONE_LOG_REQUEST_PORT in the car app
        const val SETUP_PORT = 5303  // must match Wireless.PHONE_SETUP_PORT in the car app
        /** As the truck's FIRST_PING_MS: room for a slow search for the phone on the hotspot. */
        private const val AA_WAIT_MS = 60_000L
        private const val AA_GRACE_MS = 2_500L
        /** A waiting Android Auto connection younger than this, and still open, isn't replaced by a newer one. */
        private const val AA_FRESH_MS = 10_000L
        /** A truck handshake on 5300 or 5303 gets this long in all, so slow senders can't hold the slots. */
        private const val HANDSHAKE_MS = 10_000L
        /** The status line when a session starts. */
        const val RUNNING = "Android Auto is running through the truck"
        /** True while Android Auto runs through the relay (the app's headline; a status line can scroll out of the history). */
        @Volatile var aaRunning = false
        @Volatile private var carLine: Socket? = null

        /** Asks the truck for its log over the line the truck keeps open; false if the truck isn't connected. */
        fun requestLog() = ask('L')
        /** Asks the truck for a screenshot of AutoBridge's screen; it arrives like a log. */
        fun requestScreenshot() = ask('S')

        private fun ask(what: Char): Boolean {
            val s = carLine ?: return false
            return try { s.getOutputStream().apply { write(what.code); flush() }; true }
                   catch (_: IOException) { runCatching { s.close() }; carLine = null; false }
        }
        @Volatile var status = "Starting…"
        /** The same steps with when they happened (epoch ms), for the app's "Last hour" list. */
        @Volatile var events: List<Pair<Long, String>> = emptyList()
        var onStatus: ((String) -> Unit)? = null

        fun start(context: Context) = context.startForegroundService(Intent(context, RelayService::class.java))
    }

    private val lock = Any()
    private var waitingAa: Socket? = null
    private var waitingAaSince = 0L
    private var waitingCar: Socket? = null
    @Volatile private var running = true
    private val servers = mutableListOf<ServerSocket>()
    /** The address the truck's session came from; only it may send logs or hold the log-request line. */
    @Volatile private var carAddress: InetAddress? = null
    /** This phone's own address on that network: on another Wi-Fi (a hotel) a device that took the truck's old address doesn't count. */
    @Volatile private var phoneAddress: InetAddress? = null
    /** Counts sessions, so an old pipe ending late can't mark a newer session stopped. */
    private var sessions = 0

    private fun fromCar(s: Socket): Boolean {
        val car = carAddress
        if (s.inetAddress == car && s.localAddress == phoneAddress) return true
        // No session yet (the relay just restarted): the truck retries every few seconds, so stay quiet until it connects.
        if (car != null) say("Ignored a connection from ${s.inetAddress?.hostAddress}: not the truck")
        runCatching { s.close() }
        return false
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("relay", "AutoBridge relay", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "relay").setSmallIcon(R.drawable.ic_bridge)
            .setContentTitle("AutoBridge relay is ready").build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        // Must be IPv4 127.0.0.1: the address the car hands Android Auto. getLoopbackAddress() is ::1 on Android.
        listen("Android Auto", "Android Auto on this phone is ready", InetSocketAddress(InetAddress.getByName("127.0.0.1"), AA_PORT)) { offer(aa = it) }
        listen("car", "", InetSocketAddress(CAR_PORT)) { s -> limited(pairing, s, job = ::pair) }
        // Logs and the log-request line only from the truck we're relaying for; each upload on its own thread.
        listen("car log", "The truck is sending a file", InetSocketAddress(LOG_PORT)) { s -> if (fromCar(s)) limited(uploads, s, handshake = false, job = ::saveLog) else s.close() }
        listen("new truck", "", InetSocketAddress(SETUP_PORT)) { s -> limited(setups, s, job = ::sendSetup) }
        listen("car log line", "The truck is ready to send logs", InetSocketAddress(LOG_REQUEST_PORT)) { s -> if (fromCar(s)) { carLine?.let { runCatching { it.close() } }; carLine = s; tellVersion(s) } }
        say("Ready. Waiting for the truck.")
    }

    override fun onDestroy() {
        running = false
        synchronized(servers) { servers.toList() }.forEach { runCatching { it.close() } }
        runCatching { sound.release() }
        super.onDestroy()
    }

    private val deadlines = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "relay-deadline").apply { isDaemon = true } }

    /**
     * 'V', this app's version and release date, a newline: for trucks on 0.8.26 (later ones read it from the setup answer). Older trucks only act on 'L'
     * and 'S' on this line and skip everything else, so the text must never hold those two letters.
     */
    private fun tellVersion(s: Socket) {
        val name = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"
        val line = "V$name|${BuildConfig.RELEASE_DATE}".filter { it != 'L' && it != 'S' } + "\n"
        runCatching { s.getOutputStream().apply { write(line.toByteArray()); flush() } }
    }

    /** [arrived] is what the status screen says when this side connects, in plain words. */
    private fun listen(who: String, arrived: String, address: InetSocketAddress, onSocket: (Socket) -> Unit) = thread(name = "relay-$who") {
        while (running) {
            try {
                ServerSocket().use { server ->
                    synchronized(servers) { servers += server }
                    try {
                    server.reuseAddress = true
                    server.bind(address)
                    while (running) {
                        val s = server.accept().apply { tcpNoDelay = true }
                        if (arrived.isNotEmpty()) say(arrived)
                        onSocket(s)
                    }
                    } finally { synchronized(servers) { servers -= server } }  // a failed bind retries every 2 s
                }
            } catch (e: IOException) {
                if (running) { say("Relay error ($who): ${e.message}"); Thread.sleep(2000) }
            }
        }
    }

    // A few at a time per port: these listen on any Wi-Fi the phone joins, so a flood from another device can't start
    // unlimited threads or have each upload buffer up to 20 MB. The truck itself never needs more.
    private val pairing = Semaphore(4)
    private val uploads = Semaphore(2)
    private val setups = Semaphore(4)
    /** [handshake]: closed after [HANDSHAKE_MS] in all, since a per-read timeout alone lets a slow sender hold a slot (not for uploads). */
    private fun limited(slots: Semaphore, s: Socket, handshake: Boolean = true, job: (Socket) -> Unit) {
        if (!slots.tryAcquire()) { runCatching { s.close() }; return }
        val deadline = if (handshake) deadlines.schedule({ runCatching { s.close() } }, HANDSHAKE_MS, java.util.concurrent.TimeUnit.MILLISECONDS) else null
        thread { try { job(s) } finally { deadline?.cancel(false); slots.release() } }
    }

    /** Holds whichever side arrives first; a newer socket replaces an older waiting one (car sockets are paired first). */
    private fun offer(aa: Socket? = null, car: Socket? = null) {
        val pair = synchronized(lock) {
            aa?.let {
                val waiting = waitingAa
                // Any app on the phone can connect here. A newer connection doesn't push out one that is still open and
                // fresh: a bad app can then at most block a session, visibly, instead of taking it over. A closed or old
                // one (Android Auto retrying) is replaced as before.
                if (waiting != null && android.os.SystemClock.elapsedRealtime() - waitingAaSince < AA_FRESH_MS && open(waiting)) {
                    runCatching { it.close() }
                    say("Another app on this phone tried the Android Auto port; ignored it")
                    return
                }
                waiting?.close(); aaFirstByte = -1; waitingAa = it; waitingAaSince = android.os.SystemClock.elapsedRealtime()
            }
            car?.let { waitingCar?.close(); waitingCar = it }
            // Any app on this phone can connect here, not just Android Auto (nothing tells them apart), but Android Auto
            // connects only once the truck has invited it, seconds before the truck arrives. A connection parked here
            // longer is dropped, so a stray app can't sit waiting to be handed the truck.
            if (waitingAa != null && android.os.SystemClock.elapsedRealtime() - waitingAaSince > AA_WAIT_MS) {
                runCatching { waitingAa?.close() }; waitingAa = null; aaFirstByte = -1
                Log.i("AutoBridgePhone", "dropped a connection to the Android Auto port that waited too long for the truck")
            }
            val a = waitingAa ?: return
            val c = waitingCar ?: return
            waitingAa = null
            waitingCar = null
            carAddress = c.inetAddress  // set only once Android Auto really runs through it: a stray connect can't claim it
            phoneAddress = c.localAddress
            aaRunning = true
            Triple(a, c, ++sessions)
        }
        say(RUNNING)
        pipe(pair.first, pair.second, pair.third)
    }

    /** Only a truck that proves it knows the pairing code (until one is typed: a saved hotspot password) reaches Android Auto. */
    private fun pair(s: Socket) {
        // Two phones on the hotspot: only the one whose Android Auto the truck just started over Bluetooth has
        // Android Auto waiting here. The other stays quiet, so the truck's search finds the right phone. If the truck
        // beats Android Auto by a moment, this waits for it (under the truck's 3 s pairing timeout).
        fun aaWaiting() = synchronized(lock) { waitingAa != null && android.os.SystemClock.elapsedRealtime() - waitingAaSince <= AA_WAIT_MS }
        val until = android.os.SystemClock.elapsedRealtime() + AA_GRACE_MS
        while (!aaWaiting() && android.os.SystemClock.elapsedRealtime() < until) Thread.sleep(50)
        if (!aaWaiting()) {
            runCatching { s.close() }
            Log.i("AutoBridgePhone", "the truck asked, but Android Auto isn't starting on this phone; left it for the other phone")
            return
        }
        val code = WifiDetails.pairCode(this)
        val passwords = WifiDetails.savedPasswords(this)
        val ok = (code != null || passwords.isNotEmpty()) && try {
            s.soTimeout = 5000
            Pairing.phone(s, code, passwords) != null
        } catch (_: IOException) { false }
        if (!ok) {
            runCatching { s.close() }
            return say(when {
                code == null && passwords.isEmpty() -> "The truck connected, but no pairing code is saved here: tap Pairing code"
                code != null -> "Ignored a connection from ${s.inetAddress?.hostAddress}: it doesn't know the pairing code"
                else -> "Ignored a connection from ${s.inetAddress?.hostAddress}: it doesn't know a saved hotspot password"
            })
        }
        s.soTimeout = 0
        say("The truck connected")
        offer(car = s)
    }

    /** A truck without Wi-Fi details asks for the hotspot we're on; only answered once its password is saved here. */
    private fun sendSetup(s: Socket) = s.use {
        // A truck first sends a nonce; the answer is then signed with the pairing code, so the truck can tell it's us.
        val nonce = runCatching { it.soTimeout = 3000; ByteArray(16).also { b -> java.io.DataInputStream(it.getInputStream()).readFully(b) } }.getOrNull()
        val code = WifiDetails.pairCode(this)
        val located = checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val now = runCatching { WifiDetails.current(getSystemService(android.net.wifi.WifiManager::class.java)) }.getOrNull()
        val d = WifiDetails.pick(now, WifiDetails.remembered(this))
        val (reply, note) = WifiDetails.setupReply(located || d != null, d, d?.let { WifiDetails.password(this, it.ssid) })
        // Our version and release date for the truck's Settings; trucks read only the lines they know.
        val message = reply + "PHONE-VERSION ${BuildConfig.VERSION_NAME} ${BuildConfig.RELEASE_DATE}\n"
        val signed = if (code != null && nonce != null) Pairing.signSetup(code, nonce, message) else message
        runCatching { it.getOutputStream().write(signed.toByteArray()) }  // the truck shows the error line to the owner
        say(note)
    }

    /** One player for every saved file: each new one held a native sound pool that was never freed. */
    private val sound by lazy { android.media.MediaActionSound() }

    private fun saveLog(s: Socket) = s.use {
        try {
            it.soTimeout = 15_000
            val name = LogSaver.receive(this, it.getInputStream(), WifiDetails.pairCode(this))
            it.getOutputStream().write('K'.code)  // tells the car it's saved
            say("Saved the car's log: $name")
            saved(screenshot = name.endsWith(".png"))
        } catch (e: Exception) {  // not just IOException: a lost folder grant throws SecurityException, which would kill the relay
            say("Couldn't save the car's log: ${e.message}")
        }
    }

    /** Says "done" without a message: a camera shutter for a screenshot, a short chime for a log, and a double buzz. */
    private fun saved(screenshot: Boolean) {
        runCatching { sound.play(if (screenshot) android.media.MediaActionSound.SHUTTER_CLICK else android.media.MediaActionSound.FOCUS_COMPLETE) }
        runCatching {
            getSystemService(android.os.Vibrator::class.java)?.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_DOUBLE_CLICK))
        }
    }

    /**
     * True while the waiting socket is still open. Android Auto sends nothing until the truck speaks, so a 1 ms read
     * times out on a live one and ends (-1) on a closed one. A byte that does arrive is kept for the truck.
     */
    private fun open(s: Socket): Boolean = try {
        s.soTimeout = 1
        val b = s.getInputStream().read()
        if (b >= 0) aaFirstByte = b
        b >= 0
    } catch (_: java.net.SocketTimeoutException) { true } catch (_: IOException) { false } finally { runCatching { s.soTimeout = 0 } }

    /** A byte [open] read from the waiting Android Auto socket, sent to the truck first. */
    private var aaFirstByte = -1

    private fun pipe(a: Socket, b: Socket, session: Int) {
        synchronized(lock) { aaFirstByte.also { aaFirstByte = -1 } }.takeIf { it >= 0 }?.let { runCatching { b.getOutputStream().write(it) } }
        fun copy(from: Socket, to: Socket) = thread {
            try { from.getInputStream().copyTo(to.getOutputStream(), 64 * 1024) } catch (_: IOException) {}
            runCatching { a.close() }
            runCatching { b.close() }
            synchronized(lock) { if (session == sessions) aaRunning = false }
            say("Android Auto stopped. Waiting for the truck.")
        }
        copy(a, b)
        copy(b, a)
    }

    private val recent = ArrayDeque<String>()
    private val recentAt = ArrayDeque<Long>()

    /** Keeps the last few steps on screen, so a screenshot shows which side never arrived. */
    @Synchronized private fun say(text: String) {
        Log.i("AutoBridgePhone", text)
        if (recent.lastOrNull()?.endsWith("  $text") == true) return  // both pipe directions report the same end
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        recent.addLast("$time  $text"); recentAt.addLast(System.currentTimeMillis())
        if (recent.size > 20) { recent.removeFirst(); recentAt.removeFirst() }  // the app shows 3, and the last hour's 10 on tap
        events = recentAt.zip(recent)
        status = recent.joinToString("\n")
        onStatus?.invoke(status)
    }
}
