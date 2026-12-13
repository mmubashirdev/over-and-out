package app.overandout.radio.ui.screens.mission

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import app.overandout.radio.ui.screens.mission.components.ProfileCard
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Mission Profiles — Screen 08.
 *
 * Layout:
 *   - Top bar (back)
 *   - Profile list (4 selectable cards)
 *   - Profile Features collapsible section
 *   - Apply Profile button (pinned bottom)
 */
@Composable
fun MissionProfilesScreen(
    onNavigateUp: () -> Unit,
    viewModel: MissionProfilesViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val selectedProfile = state.profiles.firstOrNull { it.id == state.selectedProfileId }

    Scaffold(
        containerColor = Background,
        topBar         = {
            OooTopBar(title = "Mission Profiles", onNavigateUp = onNavigateUp)
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Profile cards ─────────────────────────────────────────────
            state.profiles.forEach { profile ->
                ProfileCard(
                    profile    = profile,
                    isSelected = profile.id == state.selectedProfileId,
                    onSelect   = { viewModel.selectProfile(profile.id) },
                )
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(4.dp))

            // ── Profile Features collapsible section ──────────────────────
            if (selectedProfile != null) {
                ProfileFeaturesSection(
                    features  = selectedProfile.features,
                    expanded  = state.featuresExpanded,
                    onToggle  = viewModel::toggleFeaturesExpanded,
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── Apply Profile button ──────────────────────────────────────
            Button(
                onClick  = {
                    viewModel.applyProfile()
                    onNavigateUp()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape    = RoundedCornerShape(12.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
            ) {
                Text(
                    "✓  Apply Profile",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize   = 15.sp,
                    color      = app.overandout.radio.ui.theme.Black,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ProfileFeaturesSection(
    features: List<String>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        modifier  = Modifier.fillMaxWidth(),
        color     = SurfacePanel,
        shape     = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header row (clickable to collapse)
            Row(
                modifier              = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_headphones),
                        contentDescription = null,
                        tint               = TextSecondary,
                        modifier           = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Profile Features",
                        fontWeight = FontWeight.SemiBold,
                        color      = TextPrimary,
                        fontSize   = 14.sp,
                    )
                }
                Text(
                    text  = if (expanded) "∧" else "∨",
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
            }

            // Animated feature list
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    features.forEach { feature ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier          = Modifier.padding(vertical = 4.dp),
                        ) {
                            Text("✓", color = GreenPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(feature, color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun MissionProfilesScreenPreview() {
    OverAndOutTheme {
        MissionProfilesScreen(onNavigateUp = {})
    }
}
