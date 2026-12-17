package app.overandout.radio

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.navigation.AppScaffold
import app.overandout.radio.ui.screens.diagnostics.DiagnosticsViewModel
import app.overandout.radio.ui.screens.map.SquadMapViewModel
import app.overandout.radio.ui.screens.peers.PeersViewModel
import app.overandout.radio.ui.screens.radio.RadioMainViewModel
import app.overandout.radio.ui.screens.sessionlog.SessionLogViewModel
import app.overandout.radio.ui.screens.settings.SettingsViewModel
import app.overandout.radio.ui.theme.OverAndOutTheme

/**
 * Single-activity host.
 *
 * On create:
 *   1. Request runtime permissions (audio, location, Bluetooth, notifications).
 *   2. Start [RadioForegroundService] as a foreground service.
 *   3. Bind to it; once connected, wire it into every ViewModel.
 *   4. Set content with [AppScaffold].
 */
class MainActivity : ComponentActivity() {
    // ViewModels — created here so they survive configuration changes
    private val radioVm: RadioMainViewModel by viewModels()
    private val peersVm: PeersViewModel by viewModels()
    private val mapVm: SquadMapViewModel by viewModels()
    private val sessionLogVm: SessionLogViewModel by viewModels()
    private val diagnosticsVm: DiagnosticsViewModel by viewModels()
    private val settingsVm: SettingsViewModel by viewModels()

    private var radioService: RadioForegroundService? = null
    private var serviceBound = false

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                binder: IBinder,
            ) {
                val service = (binder as RadioForegroundService.RadioBinder).service
                radioService = service
                serviceBound = true
                // Wire all ViewModels to live data from the service
                radioVm.attachService(service)
                peersVm.attachService(service)
                mapVm.attachService(service)
                sessionLogVm.attachService(service)
                diagnosticsVm.attachService(service)
                settingsVm.attachService(service)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                radioService = null
                serviceBound = false
            }
        }

    // Permissions needed at runtime
    private val requiredPermissions =
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            // Start service regardless — missing perms degrade gracefully
            startRadioService()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OverAndOutTheme {
                AppScaffold()
            }
        }
        requestPermissionsIfNeeded()
    }

    override fun onDestroy() {
        if (serviceBound) {
            unbindService(serviceConnection)
            serviceBound = false
        }
        super.onDestroy()
    }

    private fun requestPermissionsIfNeeded() {
        val missing =
            requiredPermissions.filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
        if (missing.isEmpty()) {
            startRadioService()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startRadioService() {
        val intent = Intent(this, RadioForegroundService::class.java)
        ContextCompat.startForegroundService(this, intent)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }
}
