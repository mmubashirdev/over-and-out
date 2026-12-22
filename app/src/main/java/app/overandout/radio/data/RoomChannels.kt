package app.overandout.radio.data

/**
 * Maps user-facing radio concepts onto the single-byte `channel` field that
 * travels inside every [app.overandout.core.Packet].
 *
 * # Channel plan (wire values)
 * - `1`              — GUARD net: the open "general" frequency. Anyone who
 *                      installs the app defaults here and can listen/free-talk
 *                      like an ATIS/guard channel on an airband radio.
 * - `2..11`          — squad nets (open channels, everyone on the same number
 *                      hears each other).
 * - `16..255`        — locked rooms. A room is identified by a name + numeric
 *                      code; the code alone determines the wire channel, so
 *                      two rooms with different codes never hear each other
 *                      even if they picked the same squad channel number.
 *
 * Values 12–15 are reserved for future use (e.g. emergency nets).
 */
object RoomChannels {
    const val GUARD_CHANNEL = 1
    const val SQUAD_MIN = 1
    const val SQUAD_MAX = 11
    const val ROOM_BASE = 16
    const val ROOM_MAX = 255
    const val ROOM_RANGE = ROOM_MAX - ROOM_BASE + 1 // 16..255 inclusive

    /** Wire channel for a squad/guard net — identity for 1..11. */
    fun squadWireChannel(channel: Int): Int = channel

    /**
     * Wire channel for a locked room. Deterministic: the same code always
     * lands on the same channel on every device. Codes are reduced modulo
     * [ROOM_RANGE], so collisions are possible but rare for small groups;
     * a colliding pair simply shares a channel (they can pick a new code).
     */
    fun roomWireChannel(code: Int): Int = ROOM_BASE + Math.floorMod(code, ROOM_RANGE)

    fun isRoomChannel(wireChannel: Int): Boolean = wireChannel in ROOM_BASE..ROOM_MAX

    fun isSquadChannel(channel: Int): Boolean = channel in SQUAD_MIN..SQUAD_MAX

    /** Human label for the channel picker / LCD. */
    fun displayName(
        wireChannel: Int,
        roomName: String? = null,
    ): String =
        when {
            roomName != null -> roomName
            wireChannel == GUARD_CHANNEL -> "GUARD"
            isRoomChannel(wireChannel) -> "ROOM"
            else -> "CH %02d".format(wireChannel)
        }
}
