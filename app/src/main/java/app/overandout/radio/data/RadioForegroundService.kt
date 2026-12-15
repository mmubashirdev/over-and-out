package app.overandout.radio.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import app.overandout.radio.MainActivity
import app.overandout.radio.R
import app.overandout.radio.data.audio.AudioPipeline
import app.overandout.radio.data.repository.PeerRepository
import app.overandout.radio.data.repository.SessionLogRepository
import app.overandout.radio.data.transport.TransportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Foreground service that keeps the radio transport and audio pipeline alive
 * when the screen is off or the app is backgrounded.
 *
 * # Lifecycle
 *   Activity calls [startForegroundService] → [onStartCommand] → acquires
 *   PARTIAL_WAKE_LOCK + starts [TransportManager] + [AudioPipeline].
 *   When the user exits, the activity calls [stopService]; [onDestroy] tears
 *   everything down.
 *
 * # Binding
 * Activities bind to this service via [RadioBinder] to get direct access to
 * [AudioPipeline.startTransmit] / [stopTransmit] for the PTT button.
 *
 * # Notification
 * Required on Android 8+ for foreground services.  We show a persistent
 * notification with the active transport type and peer count.
 */
class RadioForegroundService : Service() {

    companion object {
        private const val TAG             = "RadioForegroundService"
        const val CHANNEL_ID              = "over_and_out_radio"
        const val NOTIFICATION_ID         = 1001
        const val ACTION_PTT_DOWN         = "app.overandout.radio.PTT_DOWN"
        const val ACTION_PTT_UP           = "app.overandout.radio.PTT_UP"
        const val ACTION_STOP_SERVICE     = "app.overandout.radio.STOP"
    }

    inner class RadioBinder : Binder() {
        val service get() = this@RadioForegroundService
    }

    private val binder = RadioBinder()
    private val scope  = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var transportManager: TransportManager
        private set
    lateinit var audioPipeline: AudioPipeline
        private set
    lateinit var peerRepository: PeerRepository
        private set
    lateinit var sessionLogRepository: SessionLogRepository
        private set

    private val localDeviceId: String by lazy {
        UUID.randomUUID().toString().take(8).uppercase(Locale.ROOT)
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var activeChannel = 1

    // ── Service lifecycle ──────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")

        createNotificationChannel()

        transportManager     = TransportManager(applicationContext)
        sessionLogRepository = SessionLogRepository()
        peerRepository       = PeerRepository(transportManager, sessionLogRepository)

        audioPipeline = AudioPipeline(
            transport    = transportManager,
            localDeviceId = localDeviceId,
            onTxEvent    = { durationMs -> sessionLogRepository.logTx(activeChannel, durationMs) },
            onRxEvent    = { srcId       -> sessionLogRepository.logRx(activeChannel, srcId)     },
        )

        // Acquire partial wake lock — keeps CPU alive, screen can still sleep
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "OverAndOut::RadioWakeLock",
        ).apply { acquire(12 * 60 * 60 * 1000L /* 12 hours max */) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PTT_DOWN   -> audioPipeline.startTransmit()
            ACTION_PTT_UP     -> audioPipeline.stopTransmit()
            ACTION_STOP_SERVICE -> stopSelf()
            else -> {
                // First start: kick off everything
                startForeground(NOTIFICATION_ID, buildNotification("Listening…"))
                transportManager.start()
                audioPipeline.startPlayback()
                observeStats()
            }
        }
        return START_STICKY   // restart if killed
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        audioPipeline.destroy()
        transportManager.stop()
        peerRepository.destroy()
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    // ── Public API for bound Activity ──────────────────────────────────────

    fun pttDown()  = audioPipeline.startTransmit()
    fun pttUp()    = audioPipeline.stopTransmit()
    fun setChannel(channel: Int) {
        activeChannel = channel
        audioPipeline.setChannel(channel)
    }

    // ── Notification ───────────────────────────────────────────────────────

    private fun createNotificationChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Over & Out Radio",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Radio transport active"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun buildNotification(status: String): Notification {
        val tapIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, RadioForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            },
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Over & Out")
            .setContentText(status)
            .setContentIntent(tapIntent)
            .addAction(android.R.drawable.ic_delete, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotification(status: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun observeStats() {
        transportManager.stats.onEach { stats ->
            val peerCount = transportManager.peers.value.count { it.isOnline }
            val transport = stats.lastTransport.name.replace('_', ' ').lowercase()
                .replaceFirstChar { it.uppercase() }
            updateNotification("$transport · $peerCount peer${if (peerCount == 1) "" else "s"} · ${stats.latencyMs} ms")
        }.launchIn(scope)
    }
}
