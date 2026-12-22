package app.overandout.radio.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * LoRa extender bridge via Bluetooth Classic (SPP).
 *
 * # Physical setup
 * A cheap HC-05 / HC-06 / RYLR998 LoRa module is connected to a spare Android
 * phone's headphone jack or via a USB-OTG UART adapter, exposed as a Bluetooth
 * SPP (Serial Port Profile) device.  This phone bridges Over & Out packets
 * over LoRa RF at 433/868/915 MHz, giving a range of 1–5 km line-of-sight.
 *
 * # Framing
 * The LoRa module's UART link is byte-serial.  We use a simple framing:
 *
 *   [2 magic 0x4F4F] [2 length LE] [length bytes of PacketCodec frame] [1 XOR checksum]
 *
 * Total overhead: 5 bytes.  The LoRa module's payload limit is typically 255
 * bytes (LoRaWAN) or up to 240 bytes (raw LoRa) so we cap audio frames to
 * 220 bytes (~9 ms of 16kHz 16-bit PCM) over this transport.
 *
 * # Device selection
 * The user picks the paired BT device in Settings.  [deviceAddress] is
 * persisted via DataStore.  On start we look up the paired device by address
 * and connect.  Reconnect retries every [RECONNECT_DELAY_MS] on failure.
 *
 * # Power
 * LoRa hardware TX power is set by AT command on connect:
 *   AT+CRFOP=20   (20 dBm = 100 mW — maximum for most modules)
 * This gives maximum range on the LoRa link.
 */
@SuppressLint("MissingPermission") // calls are wrapped; without permission the bridge stays off
class LoRaBridgeTransport(
    private val context: Context,
) {
    companion object {
        private const val TAG = "LoRaBridgeTransport"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val RECONNECT_DELAY_MS = 5_000L
        internal const val MAX_LORA_PAYLOAD = 220 // bytes
        private val FRAME_MAGIC = byteArrayOf(0x4F, 0x4F)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // adapter is null when Bluetooth is absent or BLUETOOTH_CONNECT was denied
    private val btAdapter: BluetoothAdapter? =
        runCatching {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        }.getOrNull()

    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 64)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var ins: InputStream? = null
    private var outs: OutputStream? = null

    // MAC address of the paired LoRa BT module (set via setDevice before start)
    @Volatile private var deviceAddress: String? = null
    private val writeLock = Any()

    /** Paired devices the user can pick as the bridge: address to name. */
    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<Pair<String, String>> =
        runCatching { btAdapter?.bondedDevices.orEmpty().map { it.address to (it.name ?: it.address) } }
            .getOrDefault(emptyList())

    fun setDevice(address: String?) {
        if (address == deviceAddress) return
        deviceAddress = address
        closeSocket() // the connect loop picks up the new address
    }

    fun start() {
        scope.launch { connectLoop() }
    }

    fun stop() {
        scope.cancel()
        closeSocket()
    }

    fun send(packet: Packet) {
        if (!_connected.value) return
        val payload = PacketCodec.encode(packet)
        if (payload.size > MAX_LORA_PAYLOAD) {
            return // voice does not fit; LoRa only carries control packets
        }
        scope.launch {
            try {
                synchronized(writeLock) { outs?.let { writeFrame(it, payload) } }
            } catch (e: IOException) {
                Log.w(TAG, "LoRa send failed: ${e.message}")
                _connected.value = false
            }
        }
    }

    // ── Connection loop ────────────────────────────────────────────────────

    private suspend fun connectLoop() {
        while (true) {
            val addr = deviceAddress
            if (addr == null) {
                delay(RECONNECT_DELAY_MS)
                continue
            }
            val adapter = btAdapter
            // isEnabled/getRemoteDevice throw SecurityException without BLUETOOTH_CONNECT
            if (adapter == null || !runCatching { adapter.isEnabled }.getOrDefault(false)) {
                delay(RECONNECT_DELAY_MS)
                continue
            }
            try {
                val device: BluetoothDevice = adapter.getRemoteDevice(addr)
                Log.d(TAG, "Connecting to LoRa module at $addr")
                val sock = device.createRfcommSocketToServiceRecord(SPP_UUID)
                adapter.cancelDiscovery()
                sock.connect()
                socket = sock
                ins = sock.inputStream
                outs = sock.outputStream
                _connected.value = true
                Log.d(TAG, "Connected to LoRa bridge $addr")
                sendAtCommands(sock.outputStream)
                readLoop(sock.inputStream) // blocks until disconnect
            } catch (e: Exception) {
                Log.w(TAG, "LoRa connect failed: ${e.message}")
            } finally {
                _connected.value = false
                closeSocket()
            }
            delay(RECONNECT_DELAY_MS)
        }
    }

    /** Send AT commands to maximise LoRa TX power and set the right frequency. */
    private fun sendAtCommands(out: OutputStream) {
        try {
            // RYLR998 / AT command set:
            //   AT+CRFOP=20   → 20 dBm TX power (max)
            //   AT+PARAMETER=10,7,1,12 → SF10, BW125, CR4/5, preamble 12 → ~5km range
            listOf("AT+CRFOP=20\r\n", "AT+PARAMETER=10,7,1,12\r\n").forEach {
                out.write(it.toByteArray(Charsets.US_ASCII))
                Thread.sleep(200)
            }
        } catch (e: Exception) {
            Log.w(TAG, "AT command error: ${e.message}")
        }
    }

    // ── Read loop ──────────────────────────────────────────────────────────

    private fun readLoop(inp: InputStream) {
        try {
            while (true) {
                val frame = readFrame(inp) ?: break
                if (frame.isEmpty()) continue // damaged frame: resynchronise
                PacketCodec.decode(frame)?.let { pkt ->
                    _inbound.tryEmit(pkt.copy(transport = TransportChannel.LORA_BRIDGE))
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "LoRa read loop ended: ${e.message}")
        }
    }

    // ── Framing ────────────────────────────────────────────────────────────

    /**
     * Write a framed packet: [0x4F][0x4F][lenLo][lenHi][...payload...][xor_checksum]
     */
    private fun writeFrame(
        out: OutputStream,
        payload: ByteArray,
    ) {
        val len = payload.size
        val frame = ByteArray(FRAME_MAGIC.size + 2 + len + 1)
        var i = 0
        FRAME_MAGIC.forEach { frame[i++] = it }
        frame[i++] = (len and 0xFF).toByte()
        frame[i++] = ((len shr 8) and 0xFF).toByte()
        payload.forEach { frame[i++] = it }
        frame[i] = payload.fold(0.toByte()) { acc, b -> (acc.toInt() xor b.toInt()).toByte() }
        out.write(frame)
        out.flush()
    }

    /**
     * Read a framed packet from the serial stream.
     * Returns null on EOF or framing error.
     */
    private fun readFrame(inp: InputStream): ByteArray? {
        // Sync to magic bytes
        var b0 = inp.read()
        if (b0 == -1) return null
        var b1 = inp.read()
        if (b1 == -1) return null
        while (!(b0 == 0x4F && b1 == 0x4F)) {
            b0 = b1
            b1 = inp.read()
            if (b1 == -1) return null
        }
        val lenLo = inp.read()
        if (lenLo == -1) return null
        val lenHi = inp.read()
        if (lenHi == -1) return null
        val len = lenLo or (lenHi shl 8)
        if (len <= 0 || len > MAX_LORA_PAYLOAD) return ByteArray(0)
        val payload = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = inp.read(payload, read, len - read)
            if (n == -1) return null
            read += n
        }
        val checksum = inp.read()
        if (checksum == -1) return null
        val expected = payload.fold(0) { acc, b -> acc xor (b.toInt() and 0xFF) }
        if (checksum != expected) {
            Log.w(TAG, "LoRa checksum mismatch, dropping frame")
            return ByteArray(0)
        }
        return payload
    }

    private fun closeSocket() {
        runCatching { ins?.close() }
        runCatching { outs?.close() }
        runCatching { socket?.close() }
        socket = null
        ins = null
        outs = null
    }
}
