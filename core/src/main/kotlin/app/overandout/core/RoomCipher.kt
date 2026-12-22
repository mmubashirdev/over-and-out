package app.overandout.core

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts what is said in a locked room (AES-128-GCM, key derived from the room
 * name and code). Two rooms that land on the same wire channel therefore stay
 * silent to each other. A four-digit code keeps casual listeners out; it is not
 * strong enough to stop a determined attacker who records the traffic.
 */
class RoomCipher(
    name: String,
    code: String,
) {
    private val random = SecureRandom()
    private val key: SecretKeySpec

    init {
        val salt = "over-and-out/room/${name.trim().lowercase(Locale.ROOT)}".toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(code.toCharArray(), salt, ITERATIONS, KEY_BITS)
        key = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun seal(packet: Packet): Packet {
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header(packet))
        return packet.copy(payload = nonce + cipher.doFinal(packet.payload))
    }

    /** Null when the packet was not sealed with this room's key. */
    fun open(packet: Packet): Packet? {
        if (packet.payload.size < NONCE_BYTES + TAG_BITS / Byte.SIZE_BITS) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, packet.payload, 0, NONCE_BYTES))
            cipher.updateAAD(header(packet))
            packet.copy(payload = cipher.doFinal(packet.payload, NONCE_BYTES, packet.payload.size - NONCE_BYTES))
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    private fun header(p: Packet) = "${p.srcId}|${p.id}|${p.seqNo}|${p.channel}|${p.type.wire}".toByteArray(Charsets.UTF_8)

    private companion object {
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val ITERATIONS = 20_000
        const val KEY_BITS = 128
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
    }
}
