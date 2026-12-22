package app.overandout.radio.ui.screens.sessionlog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.OooTopBar
import app.overandout.radio.ui.components.rememberNow
import app.overandout.radio.ui.components.timeAgo
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.BorderSubtle
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.PeerBlue
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Session Log — Screen 05.
 *
 * Layout:
 *   - Top bar with back + delete actions
 *   - All / Transmit / Receive filter tabs
 *   - LazyColumn of log entries (direction arrow + channel + time + duration)
 *   - Emergency Alert row styled in red
 */
@Composable
fun SessionLogScreen(
    onNavigateUp: () -> Unit,
    viewModel: SessionLogViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val now by rememberNow()
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = Background,
        topBar = {
            OooTopBar(
                title = "Session Log",
                onNavigateUp = onNavigateUp,
                actions = {
                    IconButton(onClick = { confirmClear = true }, enabled = state.entries.isNotEmpty()) {
                        Icon(
                            painterResource(R.drawable.ic_delete),
                            "Clear log",
                            tint = TextSecondary,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Background)
                    .padding(innerPadding),
        ) {
            // ── Filter tabs ───────────────────────────────────────────────
            LogFilterTabRow(
                selectedFilter = state.selectedFilter,
                onFilterSelected = viewModel::selectFilter,
            )

            // ── Entries ───────────────────────────────────────────────────
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(state.filteredEntries) { entry ->
                    LogEntryRow(entry = entry, now = now)
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
                }
                if (state.filteredEntries.isEmpty()) {
                    item {
                        Text("Nothing here yet.", color = TextSecondary, modifier = Modifier.padding(16.dp))
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = SurfacePanel,
            title = { Text("Clear the session log?", color = TextPrimary) },
            text = { Text("All entries on this phone are deleted.", color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearLog()
                        confirmClear = false
                    },
                ) { Text("Clear", color = AlertRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun LogFilterTabRow(
    selectedFilter: LogFilter,
    onFilterSelected: (LogFilter) -> Unit,
) {
    val filters = LogFilter.entries
    val selectedIndex = filters.indexOf(selectedFilter)

    ScrollableTabRow(
        selectedTabIndex = selectedIndex,
        containerColor = Background,
        contentColor = GreenPrimary,
        edgePadding = 16.dp,
        indicator = { tabPositions ->
            Box(
                Modifier
                    .tabIndicatorOffset(tabPositions[selectedIndex])
                    .height(2.dp)
                    .background(GreenPrimary),
            )
        },
        divider = {},
    ) {
        filters.forEachIndexed { index, filter ->
            Tab(
                selected = index == selectedIndex,
                onClick = { onFilterSelected(filter) },
                text = {
                    Text(
                        text = filter.label,
                        color = if (index == selectedIndex) GreenPrimary else TextSecondary,
                        fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}

@Composable
private fun LogEntryRow(
    entry: LogEntry,
    now: Long,
) {
    val isAlert = entry.direction == LogDirection.ALERT
    val iconRes =
        when (entry.direction) {
            LogDirection.TRANSMIT -> R.drawable.ic_arrow_up
            LogDirection.RECEIVE -> R.drawable.ic_arrow_down
            LogDirection.ALERT -> R.drawable.ic_warning
        }
    val iconColor =
        when (entry.direction) {
            LogDirection.TRANSMIT -> GreenPrimary
            LogDirection.RECEIVE -> PeerBlue
            LogDirection.ALERT -> AlertRed
        }
    val textColor = if (isAlert) AlertRed else TextPrimary

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Direction icon
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(24.dp),
        )

        // Label, channel, time, duration
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                fontSize = 14.sp,
            )
            val details =
                buildList {
                    add(timeAgo(entry.timestampMs, now))
                    if (!isAlert) add("%.1f s".format(entry.durationSeconds))
                    if (entry.lossPercent >= 1.0) add("%.0f%% lost".format(entry.lossPercent))
                }
            Text(
                text = details.joinToString(" • "),
                color = if (isAlert) AlertRed.copy(alpha = 0.8f) else TextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun SessionLogScreenPreview() {
    OverAndOutTheme {
        SessionLogScreen(onNavigateUp = {})
    }
}
