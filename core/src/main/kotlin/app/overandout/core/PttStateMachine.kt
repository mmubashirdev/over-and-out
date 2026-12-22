package app.overandout.core

enum class PttState { IDLE, TRANSMITTING, BLOCKED, TIMED_OUT }

/** Decides what pressing, holding and releasing the talk button does. */
class PttStateMachine {
    @Volatile
    var state: PttState = PttState.IDLE
        private set

    private var startedAtMs = 0L

    /** @return the new state, or null when the button was already down. */
    @Synchronized
    fun press(
        channelBusy: Boolean,
        busyLockout: Boolean,
        nowMs: Long,
    ): PttState? {
        if (state != PttState.IDLE) return null
        state = if (channelBusy && busyLockout) PttState.BLOCKED else PttState.TRANSMITTING
        startedAtMs = nowMs
        return state
    }

    /** @return true exactly once, when the talk limit is reached. */
    @Synchronized
    fun checkTimeout(
        limitSeconds: Int,
        nowMs: Long,
    ): Boolean {
        if (state != PttState.TRANSMITTING || nowMs - startedAtMs < limitSeconds * 1000L) return false
        state = PttState.TIMED_OUT // stays here until the button is released
        return true
    }

    /** @return true when a transmission was in progress. */
    @Synchronized
    fun release(): Boolean {
        val wasTransmitting = state == PttState.TRANSMITTING
        state = PttState.IDLE
        return wasTransmitting
    }
}
