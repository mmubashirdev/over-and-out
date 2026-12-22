package app.overandout.radio.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.Presence
import app.overandout.core.RadioSettings
import app.overandout.core.RadioSounds
import app.overandout.core.ReceptionSummary
import app.overandout.core.RoomCipher
import app.overandout.core.Talker
import app.overandout.radio.MainActivity
import app.overandout.radio.R
import app.overandout.radio.data.audio.AudioPipeline
import app.overandout.radio.data.device.BatteryMonitor
import app.overandout.radio.data.device.Haptics
import app.overandout.radio.data.device.LocationTracker
import app.overandout.radio.data.repository.PeerRepository
import app.overandout.radio.data.repository.SessionLogDatabase
import app.overandout.radio.data.repository.SessionLogRepository
import app.overandout.radio.data.settings.SettingsRepository
import app.overandout.radio.data.transport.TransportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** The locked room this phone is in. */
data class RoomInfo(
    val name: String,
    val code: String,
)

/** An emergency alert received from another station. */
data class IncomingAlert(
    val srcId: String,
    val callsign: String,
    val channel: Int,
)

/** Someone pressed Call on our channel. */
data class IncomingCall(
    val callsign: String,
    val atMs: Long,
)

/**
 * The radio itself. Runs in the foreground so it keeps receiving with the
 * screen off, and connects settings, network, audio, log and notifications.
 */
@Suppress("TooManyFunctions")
class RadioForegroundService : Service() {
    companion object {
        private const val TAG = "RadioForegroundService"
        private const val CHANNEL_STATUS = "over_and_out_radio"
        private const val CHANNEL_ALERTS = "over_and_out_alerts"
        private const val NOTIFICATION_STATUS = 1001
        private const val NOTIFICATION_CALL = 1002
        private const val NOTIFICATION_EMERGENCY = 1003
        const val ACTION_STOP_SERVICE = "app.overandout.radio.STOP"
        private const val EMERGENCY_REPEAT_MS = 1_000L
        private const val EMERGENCY_EXPIRY_MS = 5_000L
        private const val CANCEL_COPIES = 3
        private const val ALERT_ON = "ON"
        private const val ALERT_OFF = "OFF"
        private const val CALL_SHOWN_MS = 5_000L
        private const val ID_LENGTH = 8
    }

    inner class RadioBinder : Binder() {
        val service get() = this@RadioForegroundService
    }

    private val binder = RadioBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var transportManager: TransportManager
        private set
    lateinit var audioPipeline: AudioPipeline
        private set
    lateinit var peerRepository: PeerRepository
        private set
    lateinit var sessionLogRepository: SessionLogRepository
        private set
    lateinit var battery: BatteryMonitor
        private set
    lateinit var location: LocationTracker
        private set
    private lateinit var haptics: Haptics

    private val _room = MutableStateFlow<RoomInfo?>(null)
    val room: StateFlow<RoomInfo?> = _room.asStateFlow()

    private val _channel = MutableStateFlow(1)

    /** Wire channel: 1-11 open channels, 16-255 locked rooms. */
    val channel: StateFlow<Int> = _channel.asStateFlow()

    private val _alert = MutableStateFlow<IncomingAlert?>(null)
    val alert: StateFlow<IncomingAlert?> = _alert.asStateFlow()

    private val _call = MutableStateFlow<IncomingCall?>(null)
    val call: StateFlow<IncomingCall?> = _call.asStateFlow()

    private val _stopRequested = MutableStateFlow(false)

    /** Set by "Stop" in the notification, so a visible app closes as well. */
    val stopRequested: StateFlow<Boolean> = _stopRequested.asStateFlow()

    private val alertExpiry = HashMap<String, Long>()
    private val acknowledged = HashSet<String>()
    private var emergencyJob: Job? = null
    private var roomJob: Job? = null
    private var callJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var started = false

    // ── Lifecycle ────────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        settingsRepository = SettingsRepository.get(this)
        val deviceId = settingsRepository.deviceId
        battery = BatteryMonitor(this)
        location = LocationTracker(this)
        haptics = Haptics(this)
        sessionLogRepository = SessionLogRepository(SessionLogDatabase.get(this).dao())
        transportManager = TransportManager(applicationContext, deviceId)
        peerRepository = PeerRepository(transportManager, deviceId, ::presence)
        audioPipeline = AudioPipeline(this, deviceId, transportManager::send, audioEvents)
        _channel.value = settingsRepository.state.value.channel
        observe()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Every start must be promoted, even a stop, or Android kills the app.
        promote()
        if (intent?.action == ACTION_STOP_SERVICE) {
            shutDown()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            acquireLocks()
            battery.start()
            transportManager.start()
            audioPipeline.startPlayback()
            peerRepository.radioCheck()
        }
        location.setEnabled(settingsRepository.state.value.shareLocation) // permission may be new
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopEmergency() // nobody can cancel it once the app is swiped away
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopEmergency()
        audioPipeline.destroy()
        peerRepository.destroy()
        transportManager.stop()
        location.setEnabled(false)
        battery.stop()
        sessionLogRepository.close()
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wifiLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    fun shutDown() {
        _stopRequested.value = true
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun observe() {
        settingsRepository.state.onEach(::applySettings).launchIn(scope)
        scope.launch(Dispatchers.Default) { transportManager.inbound.collect(::onPacket) }
        combine(channel, room, transportManager.peers, audioPipeline.txActive, audioPipeline.talker) { ch, room, peers, tx, talker ->
            val where = room?.name ?: "CH %02d".format(ch)
            val doing =
                when {
                    tx -> "Transmitting"
                    talker != null -> "Receiving ${transportManager.callsignOf(talker.srcId)}"
                    else -> "Listening"
                }
            "$where · $doing · ${peers.count { it.isOnline }} nearby"
        }.distinctUntilChanged()
            .onEach { if (started && !_stopRequested.value) notify(NOTIFICATION_STATUS, statusNotification(it)) }
            .launchIn(scope)
        audioPipeline.txActive.onEach { if (it) haptics.tick() }.launchIn(scope)
        audioPipeline.notice
            .map { it != null }
            .distinctUntilChanged()
            .onEach { if (it) haptics.refused() }
            .launchIn(scope)
        scope.launch {
            while (true) {
                delay(EMERGENCY_REPEAT_MS)
                expireAlerts()
            }
        }
    }

    private fun applySettings(settings: RadioSettings) {
        audioPipeline.configure(settings)
        transportManager.applySettings(settings)
        peerRepository.setHeartbeatInterval(settings.heartbeatMs)
        haptics.enabled = settings.vibration
        location.setEnabled(settings.shareLocation)
        if (_room.value == null) tuneOpen(settings.channel)
    }

    private fun presence(): Presence {
        val here = if (settingsRepository.state.value.shareLocation) location.location.value else null
        return Presence(callsign(), latitude = here?.latitude, longitude = here?.longitude)
    }

    private fun callsign() =
        settingsRepository.state.value.callsign
            .ifBlank { settingsRepository.deviceId }

    // ── Controls used by the UI ──────────────────────────────────────────────

    fun pttDown() = audioPipeline.startTransmit()

    fun pttUp() = audioPipeline.stopTransmit()

    /** Tunes to an open channel, leaving any locked room. */
    fun setChannel(value: Int) {
        if (value !in 1..RadioSettings.MAX_CHANNEL) return
        roomJob?.cancel()
        _room.value = null
        settingsRepository.update { it.copy(channel = value) }
        tuneOpen(value)
        peerRepository.radioCheck()
    }

    private fun tuneOpen(value: Int) {
        _channel.value = value
        peerRepository.channel = value
        audioPipeline.tune(value)
    }

    fun joinRoom(
        name: String,
        code: Int,
    ) {
        val wire = RoomChannels.roomWireChannel(code)
        val info = RoomInfo(name, "%04d".format(code))
        _room.value = info
        _channel.value = wire
        peerRepository.channel = wire
        audioPipeline.tune(wire, cipherPending = true)
        roomJob?.cancel()
        roomJob =
            scope.launch {
                val cipher = withContext(Dispatchers.Default) { RoomCipher(info.name, info.code) }
                if (_room.value == info) audioPipeline.tune(wire, cipher)
            }
        peerRepository.radioCheck()
    }

    fun leaveRoom() = setChannel(settingsRepository.state.value.channel)

    /** Sends the call tone to everyone on this channel. */
    fun sendCall() {
        val packet = control(PacketType.CALL, callsign())
        audioPipeline.encrypt(packet)?.let(transportManager::send)
        audioPipeline.playCue(RadioSounds.call)
        haptics.tick()
    }

    /** Starts GPS once the user has granted the permission. */
    fun retryLocation() = location.setEnabled(settingsRepository.state.value.shareLocation)

    // ── Emergency ────────────────────────────────────────────────────────────

    /** Alerts every station on every channel until [stopEmergency]. */
    fun startEmergency() {
        if (emergencyJob?.isActive == true) return
        sessionLogRepository.logAlert(_channel.value, settingsRepository.deviceId, "You")
        haptics.emergency()
        emergencyJob =
            scope.launch {
                while (true) {
                    transportManager.send(control(PacketType.EMERGENCY, "$ALERT_ON|${callsign()}"))
                    delay(EMERGENCY_REPEAT_MS)
                }
            }
    }

    fun stopEmergency() {
        if (emergencyJob?.isActive != true) return
        emergencyJob?.cancel()
        emergencyJob = null
        repeat(CANCEL_COPIES) { transportManager.send(control(PacketType.EMERGENCY, "$ALERT_OFF|${callsign()}")) }
    }

    /** Silences the alert on this phone. A new alert from the same person shows again. */
    fun acknowledgeAlert() {
        _alert.value?.let { acknowledged.add(it.srcId) }
        clearAlert()
    }

    private fun clearAlert() {
        _alert.value = null
        audioPipeline.setSiren(false)
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_EMERGENCY)
    }

    private fun onEmergency(packet: Packet) {
        val parts = packet.payload.toString(Charsets.UTF_8).split('|', limit = 2)
        if (parts.first() == ALERT_OFF) return endAlert(packet.srcId)
        if (parts.first() != ALERT_ON) return
        val expires = System.currentTimeMillis() + EMERGENCY_EXPIRY_MS
        val isNew = alertExpiry.put(packet.srcId, expires) == null
        audioPipeline.setEmergency(packet.srcId, expires)
        if (packet.srcId in acknowledged || _alert.value != null) return
        val name = RadioSettings.cleanCallsign(parts.getOrElse(1) { "" }).ifBlank { packet.srcId }
        _alert.value = IncomingAlert(packet.srcId, name, packet.channel)
        audioPipeline.setSiren(true)
        if (isNew) sessionLogRepository.logAlert(packet.channel, packet.srcId, name)
        haptics.emergency()
        notify(NOTIFICATION_EMERGENCY, alertNotification("EMERGENCY: $name", "Emergency alert from $name"))
    }

    private fun endAlert(srcId: String) {
        alertExpiry.remove(srcId)
        acknowledged.remove(srcId)
        audioPipeline.setEmergency(srcId, null)
        if (_alert.value?.srcId == srcId) clearAlert()
    }

    private fun expireAlerts() {
        val now = System.currentTimeMillis()
        alertExpiry.filterValues { it < now }.keys.forEach(::endAlert)
    }

    // ── Incoming ─────────────────────────────────────────────────────────────

    private suspend fun onPacket(packet: Packet) {
        when (packet.type) {
            PacketType.EMERGENCY -> withContext(Dispatchers.Main.immediate) { onEmergency(packet) }
            PacketType.CALL -> {
                val opened = audioPipeline.decrypt(packet)
                if (opened != null && opened.channel == _channel.value) {
                    withContext(Dispatchers.Main.immediate) { onCall(opened) }
                }
            }
            else -> audioPipeline.onPacket(packet)
        }
    }

    private fun onCall(packet: Packet) {
        val name = RadioSettings.cleanCallsign(packet.payload.toString(Charsets.UTF_8)).ifBlank { packet.srcId }
        audioPipeline.playCue(RadioSounds.call)
        haptics.call()
        _call.value = IncomingCall(name, System.currentTimeMillis())
        notify(NOTIFICATION_CALL, alertNotification("$name is calling", "Open the radio to answer"))
        callJob?.cancel()
        callJob =
            scope.launch {
                delay(CALL_SHOWN_MS)
                _call.value = null
            }
    }

    private val audioEvents =
        object : AudioPipeline.Events {
            override fun onTransmitted(
                channel: Int,
                durationMs: Long,
            ) = sessionLogRepository.logTx(channel, durationMs)

            override fun onReceived(summary: ReceptionSummary) {
                transportManager.recordReception(summary)
                sessionLogRepository.logRx(
                    channel = summary.channel,
                    srcId = summary.srcId,
                    durationMs = summary.durationMs,
                    callsign = transportManager.callsignOf(summary.srcId),
                    lossPercent = summary.lossPercent,
                )
            }

            override fun onReceptionStarted(talker: Talker) {
                if (settingsRepository.state.value.silentMode) haptics.incoming()
            }

            override fun onScannerTuned(channel: Int) {
                _channel.value = channel
                peerRepository.channel = channel
                settingsRepository.update { it.copy(channel = channel) }
            }
        }

    private fun control(
        type: PacketType,
        text: String,
    ): Packet {
        val id = UUID.randomUUID().toString().take(ID_LENGTH)
        return Packet(
            id = id,
            srcId = settingsRepository.deviceId,
            seqNo = id.hashCode(),
            channel = _channel.value,
            type = type,
            payload = text.toByteArray(Charsets.UTF_8),
        )
    }

    // ── System integration ───────────────────────────────────────────────────

    /** Keeps CPU and Wi-Fi awake so voice arrives with the screen off. */
    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        val power = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock =
            power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OverAndOut::Radio").apply {
                setReferenceCounted(false)
                acquire(12 * 60 * 60 * 1000L)
            }
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifiLock =
            wifi?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "OverAndOut::Radio")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "Radio status", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Calls and emergencies", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun openApp(): PendingIntent =
        PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )

    private fun statusNotification(status: String): Notification {
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, RadioForegroundService::class.java).setAction(ACTION_STOP_SERVICE),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_radio_waves)
            .setContentTitle("Over & Out")
            .setContentText(status)
            .setContentIntent(openApp())
            .addAction(R.drawable.ic_delete, "Stop", stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun alertNotification(
        title: String,
        text: String,
    ): Notification =
        NotificationCompat
            .Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()

    private fun notify(
        id: Int,
        notification: Notification,
    ) {
        runCatching { getSystemService(NotificationManager::class.java).notify(id, notification) }
    }

    /**
     * Microphone access in the foreground type is only allowed with permission
     * and while the app is visible, so fall back to listening only.
     */
    private fun promote() {
        val notification = statusNotification("Listening")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return startForeground(NOTIFICATION_STATUS, notification)
        val listen = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        val canTalk =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val wanted = if (canTalk) listen or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else listen
        try {
            startForeground(NOTIFICATION_STATUS, notification, wanted)
        } catch (e: SecurityException) {
            Log.w(TAG, "Started without microphone access: ${e.message}")
            runCatching { startForeground(NOTIFICATION_STATUS, notification, listen) }.onFailure { stopSelf() }
        } catch (e: IllegalStateException) {
            // Android 12+ may refuse a restart from the background.
            Log.w(TAG, "Foreground start refused: ${e.message}")
            stopSelf()
        }
    }
}
