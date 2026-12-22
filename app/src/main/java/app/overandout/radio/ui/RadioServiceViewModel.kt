package app.overandout.radio.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Base for screens that show live radio data. The activity attaches the service
 * every time it binds, so attaching again replaces the previous collectors.
 */
abstract class RadioServiceViewModel : ViewModel() {
    protected var service: RadioForegroundService? = null
        private set
    private var observers: Job? = null

    fun attachService(svc: RadioForegroundService) {
        detachService()
        service = svc
        observers = viewModelScope.launch { observe(svc) }
    }

    fun detachService() {
        observers?.cancel()
        service = null
    }

    /** Start collecting from [svc]; cancelled when the service is detached. */
    protected abstract fun CoroutineScope.observe(svc: RadioForegroundService)
}
