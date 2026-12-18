package app.pwdr.tracking

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.pwdr.MainActivity
import app.pwdr.R
import app.pwdr.data.PwdrDatabase
import app.pwdr.data.TrackingRepository
import app.pwdr.social.ShareSender
import app.pwdr.social.Social
import app.pwdr.voice.DayBase
import app.pwdr.voice.VoiceController
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withContext

/**
 * Zeichnet im Vordergrund-Dienst die Position auf, auch bei gesperrtem Bildschirm.
 * Der Dienst wird nur aus der sichtbaren App gestartet, deshalb reicht die Standort-Berechtigung
 * "Beim Verwenden der App" (kein Hintergrund-Standort nötig).
 */
class TrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: TrackingRepository
    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }

    private var wakeLock: PowerManager.WakeLock? = null
    private var recorder = LiveRecorder()
    private var baro = BarometerAltitude()
    private var gForce = GForceTracker()
    private var gForceOn = true
    private var carry = CarryPosition.POCKET
    private var batteryStart: Int? = null
    private var voice: VoiceController? = null
    private var shareSender: ShareSender? = null
    /** Wird nur in Aufträgen von [writer] gesetzt und gelesen. */
    @Volatile private var sessionId: Long = -1
    private var altFill = AltitudeFill()
    @Volatile private var lastFix: Sample? = null
    private var reportJob: kotlinx.coroutines.Job? = null
    /** Alles nach dem Anlegen der Session (Freigabe, Sprachausgabe, Meldungen, Standort-Updates). */
    private var setupJob: kotlinx.coroutines.Job? = null
    /** Datenbank-Schreibvorgänge der Aufzeichnung, strikt nacheinander (Session anlegen, Punkte, Abschluss). */
    private val writer = SerialWriter(scope)
    private val buffer = mutableListOf<Sample>()
    @Volatile private var recording = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            for (loc in result.locations) onLocation(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = TrackingRepository(PwdrDatabase.get(this))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording()
            ACTION_BUTTON -> voice?.onButtonPress()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startRecording() {
        if (recording) return
        recording = true
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pwdr:tracking")
            .apply { acquire(MAX_RECORDING_MS) }

        recorder = LiveRecorder()
        baro = BarometerAltitude()
        altFill = AltitudeFill()
        lastFix = null
        sessionId = -1
        val gPrefs = GForcePrefs(this)
        gForceOn = gPrefs.enabled
        carry = gPrefs.position
        gForce = GForceTracker(carry.smoothing)
        startBarometer()
        if (gForceOn) startAccelerometer()
        batteryStart = batteryPercent()
        voice = VoiceController(this)
        shareSender = ShareSender(scope)
        TrackingStore.setRecording(true)
        val startMs = System.currentTimeMillis()
        val withG = gForceOn
        val carryKey = if (gForceOn) carry.key else null
        val battery = batteryStart
        val created = writer.submit {
            sessionId = repository.startSession(startMs, gForce = withG, carry = carryKey, batteryStartPct = battery)
        }
        setupJob = scope.launch {
            created.join()
            if (!recording) return@launch
            // Freunde sehen die Position, solange die Aufzeichnung läuft (läuft parallel, Fehler stören nicht).
            launch { Social.startAutoShare() }
            val dayBase = loadDayBase()
            withContext(Dispatchers.Main) { voice?.begin(dayBase) }
            reportJob = launch { watchReports() }
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                .setMinUpdateIntervalMillis(500L)
                .setWaitForAccurateLocation(false)
                .build()
            withContext(Dispatchers.Main) {
                // Auf dem Main-Thread geprüft, wie stopRecording(): wurde inzwischen gestoppt, nicht mehr anmelden.
                if (recording) client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            }
        }
    }

    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.isNotEmpty()) baro.onPressure(event.values[0])
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun startBarometer() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) ?: return
        sm.registerListener(pressureListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    private fun stopBarometer() {
        (getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(pressureListener)
    }

    private val accelListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size >= 3) gForce.onAccel(event.values[0], event.values[1], event.values[2])
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /** Beschleunigungssensor für G-Force (Grundlage, PLAN.md Phase 8). Ohne Sensor gibt es einfach keine G-Werte. */
    /** Akkustand in Prozent oder null, wenn das System keinen liefert. */
    private fun batteryPercent(): Int? = try {
        val bm = getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
    } catch (e: Exception) {
        null
    }

    private fun startAccelerometer() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sm.registerListener(accelListener, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    private fun stopAccelerometer() {
        (getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(accelListener)
    }

    private fun onLocation(loc: Location) {
        if (!recording) return
        val accuracy = if (loc.hasAccuracy()) loc.accuracy else 50f
        val gpsAlt = if (loc.hasAltitude()) loc.altitude else null
        val fused = baro.altitude(loc.time, gpsAlt, accuracy)
        val prev = lastFix
        val speed = when {
            loc.hasSpeed() -> loc.speed.toDouble()
            prev != null -> {
                val dt = (loc.time - prev.timeMs) / 1000.0
                if (dt > 0) haversineM(prev.lat, prev.lon, loc.latitude, loc.longitude) / dt else 0.0
            }
            else -> 0.0
        }
        val g = if (gForceOn) gForce.drain() else null
        val sample = Sample(
            timeMs = loc.time,
            lat = loc.latitude,
            lon = loc.longitude,
            // Platzhalter: die echte Höhe setzt altFill, Punkte ohne bekannte Höhe hält es zurück.
            altM = fused ?: 0.0,
            speedMs = speed,
            accuracyM = accuracy,
            gpsAltM = gpsAlt,
            gMax = g?.max,
            gMean = g?.mean,
        )
        lastFix = sample
        val ready = altFill.offer(sample, fused)
        if (ready.isEmpty()) {
            // Noch keine Höhe: Position trotzdem live teilen, Auswertung und Speichern folgen mit der ersten Höhe.
            shareSender?.onLocation(loc, TrackingStore.live.value.activity)
            return
        }
        var live = TrackingStore.live.value
        for (s in ready) {
            live = recorder.onSample(s)
            buffer.add(s)
        }
        TrackingStore.update(live)
        voice?.onLive(live, loc.time)
        shareSender?.onLocation(loc, live.activity)
        voice?.onPosition(loc.latitude, loc.longitude, gpsAlt, live.activity)

        if (buffer.size >= FLUSH_EVERY) flush()
    }

    /**
     * Fragt während der Aufzeichnung regelmässig die Meldungen in der Nähe ab. Neue Meldungen anderer erscheinen als
     * Benachrichtigung und werden angesagt, wenn das in der Sprachausgabe eingeschaltet ist.
     */
    private suspend fun watchReports() {
        val news = app.pwdr.social.ReportNews()
        kotlinx.coroutines.delay(REPORT_FIRST_DELAY_MS)
        while (recording) {
            val fix = lastFix
            if (fix != null) {
                val rows = Social.fetchReports(fix.lat, fix.lon)
                if (rows != null) {
                    for (item in news.onList(rows, fix.lat, fix.lon, System.currentTimeMillis())) {
                        notifyReport(item)
                        withContext(Dispatchers.Main) { voice?.onReportNews(item) }
                    }
                }
            }
            kotlinx.coroutines.delay(REPORT_POLL_MS)
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifyReport(item: app.pwdr.social.ReportNewsItem) {
        val nm = androidx.core.app.NotificationManagerCompat.from(this)
        if (!nm.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, REPORTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(app.pwdr.social.ReportNews.title(item))
            .setContentText(app.pwdr.social.ReportNews.body(item))
            .setStyle(NotificationCompat.BigTextStyle().bigText(app.pwdr.social.ReportNews.body(item)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .build()
        try {
            nm.notify(REPORT_NOTIFICATION_BASE + (item.row.id.hashCode() and 0xFFFF), n)
        } catch (_: SecurityException) {
        }
    }

    /** Werte früherer Aufzeichnungen des heutigen Tages (Ortszeit), für Rekord und Tageszusammenfassung. */
    private suspend fun loadDayBase(): DayBase = try {
        val startOfDay = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val runs = PwdrDatabase.get(this).runs().downhillsSince(startOfDay).filter { it.vertDownM >= 10.0 }
        DayBase(runs.size, runs.sumOf { it.vertDownM }, runs.maxOfOrNull { it.maxSpeedMs } ?: 0.0)
    } catch (e: Exception) {
        DayBase()
    }

    private fun flush() {
        if (buffer.isEmpty()) return
        val batch = buffer.toList()
        buffer.clear()
        // Läuft nach dem Anlegen der Session und vor dem Abschluss, siehe [writer].
        writer.submit { sessionId.takeIf { it >= 0 }?.let { repository.appendPoints(it, batch) } }
    }

    private fun stopRecording() {
        if (!recording) {
            stopSelf()
            return
        }
        recording = false
        reportJob?.cancel()
        reportJob = null
        client.removeLocationUpdates(callback)
        stopBarometer()
        stopAccelerometer()
        voice?.release()
        voice = null
        val batch = buffer.toList()
        buffer.clear()
        val endMs = System.currentTimeMillis()
        val batteryEnd = batteryPercent()
        val setup = setupJob
        setupJob = null
        // Abschluss erst nach allen früheren Schreibaufträgen (Session anlegen, offene Punkte-Chargen).
        val finished = writer.submit {
            val id = sessionId
            if (id >= 0) {
                repository.appendPoints(id, batch)
                repository.finishSession(id, endMs, batteryEnd)
            }
        }
        scope.launch {
            // Ein noch laufender Start (z. B. Stopp direkt nach Start) darf die Freigabe nicht danach einschalten.
            setup?.cancelAndJoin()
            // Mit dem Ende der Aufzeichnung endet die Freigabe (PLAN.md 5c), die Live-Zeile wird gelöscht.
            Social.stopShareQuietly()
            finished.join()
            withContext(Dispatchers.Main) {
                TrackingStore.setRecording(false)
                wakeLock?.let { if (it.isHeld) it.release() }
                ServiceCompat.stopForeground(this@TrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        client.removeLocationUpdates(callback)
        stopBarometer()
        stopAccelerometer()
        voice?.release()
        voice = null
        wakeLock?.let { if (it.isHeld) it.release() }
        // Läuft die Aufzeichnung noch (Dienst wurde vom System beendet), bleibt die Session
        // unfertig und wird beim nächsten App-Start wiederhergestellt.
        TrackingStore.setRecording(false)
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        nm.createNotificationChannel(
            NotificationChannel(
                REPORTS_CHANNEL_ID,
                getString(R.string.reports_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.tracking_notification_title))
            .setContentText(getString(R.string.tracking_notification_text))
            .setOngoing(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        const val ACTION_START = "app.pwdr.action.START"
        const val ACTION_STOP = "app.pwdr.action.STOP"
        const val ACTION_BUTTON = "app.pwdr.action.BUTTON"
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 1
        private const val REPORTS_CHANNEL_ID = "reports"
        private const val REPORT_NOTIFICATION_BASE = 10_000
        private const val REPORT_FIRST_DELAY_MS = 20_000L
        private const val REPORT_POLL_MS = 120_000L
        private const val FLUSH_EVERY = 10
        private const val MAX_RECORDING_MS = 12 * 60 * 60 * 1000L

        fun start(context: Context) {
            context.startForegroundService(
                Intent(context, TrackingService::class.java).setAction(ACTION_START),
            )
        }

        /** Kopfhörer-Taste: nur sinnvoll, wenn der Dienst läuft. Startet ihn nicht neu. */
        fun sendButtonPress(context: Context) {
            if (!TrackingStore.recording.value) return
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_BUTTON))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, TrackingService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
