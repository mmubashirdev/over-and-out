package app.overandout.radio

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.navigation.AppActions
import app.overandout.radio.ui.navigation.AppScaffold
import app.overandout.radio.ui.navigation.AppViewModel
import app.overandout.radio.ui.screens.diagnostics.DiagnosticsViewModel
import app.overandout.radio.ui.screens.emergency.EmergencyAlertViewModel
import app.overandout.radio.ui.screens.map.SquadMapViewModel
import app.overandout.radio.ui.screens.mission.MissionProfilesViewModel
import app.overandout.radio.ui.screens.peers.PeersViewModel
import app.overandout.radio.ui.screens.radio.RadioMainViewModel
import app.overandout.radio.ui.screens.sessionlog.SessionLogViewModel
import app.overandout.radio.ui.screens.settings.SettingsViewModel
import app.overandout.radio.ui.theme.OverAndOutTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single-activity host.
 *
 * It asks for permissions, starts [RadioForegroundService] and binds to it, and
 * connects every ViewModel to the service. The radio works with any permission
 * missing; the parts that need it stay off.
 */
class MainActivity : ComponentActivity() {
    // Created here, in the activity's scope; the navigation graph uses the same instances.
    private val appVm: AppViewModel by viewModels()
    private val radioVm: RadioMainViewModel by viewModels()
    private val peersVm: PeersViewModel by viewModels()
    private val mapVm: SquadMapViewModel by viewModels()
    private val sessionLogVm: SessionLogViewModel by viewModels()
    private val diagnosticsVm: DiagnosticsViewModel by viewModels()
    private val settingsVm: SettingsViewModel by viewModels()
    private val emergencyVm: EmergencyAlertViewModel by viewModels()
    private val missionVm: MissionProfilesViewModel by viewModels()

    private val serviceViewModels by lazy {
        listOf(appVm, radioVm, peersVm, mapVm, sessionLogVm, diagnosticsVm, settingsVm, emergencyVm, missionVm)
    }

    private var radioService: RadioForegroundService? = null
    private var bound = false
    private var turningOff = false
    private var stopWatcher: Job? = null

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                val service = (binder as RadioForegroundService.RadioBinder).service
                radioService = service
                serviceViewModels.forEach { it.attachService(service) }
                stopWatcher?.cancel()
                stopWatcher =
                    lifecycleScope.launch {
                        service.stopRequested.first { it }
                        close()
                    }
            }

            override fun onServiceDisconnected(name: ComponentName) = detach()
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            startRadio() // applies what was just granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val actions =
            AppActions(
                onCallsign = appVm::setCallsign,
                onSkipCallsign = appVm::skipCallsign,
                onAcknowledgeAlert = appVm::acknowledgeAlert,
                onExit = { radioService?.shutDown() ?: close() },
            )
        setContent {
            val state by appVm.uiState.collectAsState()
            OverAndOutTheme(state.theme) {
                AppScaffold(state, actions)
            }
        }
        val missing = missingPermissions()
        if (savedInstanceState == null && missing.isNotEmpty()) permissionLauncher.launch(missing)
    }

    override fun onResume() {
        super.onResume()
        // Also covers permissions changed in the system settings.
        if (!turningOff) startRadio()
    }

    override fun onStop() {
        radioVm.onPttUp() // never keep transmitting from the background
        super.onStop()
    }

    override fun onDestroy() {
        // The countdown and the cancel button go away with the screen, so the alert must too.
        if (isFinishing) radioService?.stopEmergency()
        unbind()
        super.onDestroy()
    }

    private fun startRadio() {
        val intent = Intent(this, RadioForegroundService::class.java)
        ContextCompat.startForegroundService(this, intent)
        if (!bound) bound = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    private fun close() {
        turningOff = true
        unbind()
        finishAndRemoveTask()
    }

    private fun unbind() {
        detach()
        if (bound) unbindService(serviceConnection)
        bound = false
    }

    private fun detach() {
        stopWatcher?.cancel()
        radioService = null
        serviceViewModels.forEach { it.detachService() }
    }

    private fun missingPermissions(): Array<String> =
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            // Android requires location for the Wi-Fi name and, before 13, for Wi-Fi Direct and Aware.
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
            .toTypedArray()
}
