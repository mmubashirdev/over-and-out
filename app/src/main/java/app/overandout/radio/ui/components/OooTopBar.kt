package app.overandout.radio.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.TextPrimary

/**
 * Shared top app bar used by all secondary screens (Settings, Session Log, etc.).
 *
 * @param title      Screen title text.
 * @param onNavigateUp Invoked when the back arrow is pressed. Pass null to hide the arrow.
 * @param actions    Optional trailing action icons supplied by each screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OooTopBar(
    title: String,
    onNavigateUp: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            Text(
                text       = title,
                fontWeight = FontWeight.Bold,
                color      = TextPrimary,
            )
        },
        navigationIcon = {
            if (onNavigateUp != null) {
                IconButton(onClick = onNavigateUp) {
                    Icon(
                        imageVector        = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Navigate up",
                        tint               = TextPrimary,
                    )
                }
            }
        },
        actions = actions,
        colors  = TopAppBarDefaults.topAppBarColors(
            containerColor    = Background,
            titleContentColor = TextPrimary,
        ),
    )
}
