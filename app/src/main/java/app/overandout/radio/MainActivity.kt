package app.overandout.radio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.overandout.radio.ui.navigation.AppScaffold
import app.overandout.radio.ui.theme.OverAndOutTheme

/**
 * Single-activity host for the entire Over & Out application.
 *
 * All navigation is handled by [AppScaffold] → [OverAndOutNavHost].
 * The activity does not hold any UI state; everything lives in ViewModels.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OverAndOutTheme {
                AppScaffold()
            }
        }
    }
}
