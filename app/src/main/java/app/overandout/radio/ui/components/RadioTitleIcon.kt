package app.overandout.radio.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.overandout.radio.R
import app.overandout.radio.ui.theme.GreenPrimary

/**
 * The animated-radio icon shown in every screen's title row.
 */
@Composable
fun RadioTitleIcon(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter            = painterResource(R.drawable.ic_radio_waves),
        contentDescription = null,
        tint               = GreenPrimary,
        modifier           = modifier.size(size),
    )
}
