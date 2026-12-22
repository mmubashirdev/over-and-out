package app.overandout.radio.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L
private const val SECONDS_PER_DAY = 86_400L

fun timeAgo(
    thenMs: Long,
    nowMs: Long,
): String {
    val seconds = ((nowMs - thenMs) / 1_000L).coerceAtLeast(0L)
    return when {
        seconds < 5 -> "just now"
        seconds < SECONDS_PER_MINUTE -> "$seconds sec ago"
        seconds < SECONDS_PER_HOUR -> "${seconds / SECONDS_PER_MINUTE} min ago"
        seconds < SECONDS_PER_DAY -> "${seconds / SECONDS_PER_HOUR} hr ago"
        else -> "${seconds / SECONDS_PER_DAY} d ago"
    }
}

/** The current time, refreshed so that "2 min ago" labels stay correct. */
@Composable
fun rememberNow(periodMs: Long = 5_000L): State<Long> =
    produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(periodMs)
        }
    }
