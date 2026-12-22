package app.overandout.radio.ui.screens.peers.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.data.RoomChannels
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.components.timeAgo
import app.overandout.radio.ui.screens.peers.Peer
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * A single row in the peers list. Works for both online and last-seen peers.
 */
@Composable
fun PeerListItem(
    peer: Peer,
    now: Long,
    modifier: Modifier = Modifier,
) {
    val where = if (RoomChannels.isRoomChannel(peer.channel)) "Room" else "CH %02d".format(peer.channel)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Online indicator dot
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .background(
                        color = if (peer.isOnline) GreenIndicator else TextSecondary.copy(alpha = 0.4f),
                        shape = CircleShape,
                    ),
        )

        Spacer(Modifier.width(10.dp))

        // Avatar placeholder
        PeerAvatar(callsign = peer.callsign)

        Spacer(Modifier.width(12.dp))

        // Name + unit
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = peer.callsign,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Text(
                text = listOf(where, peer.via, peer.unitId).filter { it.isNotEmpty() }.joinToString(" • "),
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }

        // Trailing: signal bars (online) or last-seen label (offline)
        if (peer.isOnline) {
            if (!peer.isYou) SignalBars(level = peer.signalLevel)
        } else {
            Text(
                text = timeAgo(peer.seenAtMs, now),
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun PeerAvatar(callsign: String) {
    // Tactical helmet placeholder — replace with real avatar image when available
    Box(
        modifier =
            Modifier
                .size(42.dp)
                .background(
                    color =
                        androidx.compose.ui.graphics
                            .Color(0xFF2A3A2A),
                    shape = CircleShape,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = callsign.take(1).uppercase(),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = GreenIndicator,
        )
    }
}
