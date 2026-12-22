package app.overandout.radio.data.transport

import app.overandout.core.Packet
import app.overandout.core.TransportChannel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Local loopback transport.
 *
 * Every packet that [TransportManager.send] dispatches is also fed back into
 * the inbound flow on the same device.  This makes single-device PTT testing
 * work: when you press the button and speak, the captured audio is transmitted
 * AND played back through the speaker on the same phone — exactly as it would
 * sound to a peer on the other end.
 *
 * The loopback packet has [TransportChannel.NONE] as its transport so that
 * [TransportManager.updateActiveTransport] never mistakes a loopback for a
 * real network path, and the LCD correctly shows "Offline" when no network
 * peer is present.
 *
 * The [RelayPhoneTransport] dedup logic is bypassed for loopback packets
 * (they are emitted directly by [TransportManager] after the normal inbound
 * merge) so that they are never accidentally relayed back out over the network.
 */
class LocalLoopbackTransport {
    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 128)

    /** Packets delivered directly by [TransportManager.send] on this device. */
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    /**
     * Called by [TransportManager.send] for every outgoing packet.
     * Returns immediately; the packet is enqueued in the shared flow buffer.
     */
    fun loop(packet: Packet) {
        // Tag with NONE so it is never counted as a live network transport.
        _inbound.tryEmit(packet.copy(transport = TransportChannel.NONE))
    }
}
