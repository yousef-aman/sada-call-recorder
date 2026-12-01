package app.sada.ui.setup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sada.SadaApp
import app.sada.recorder.EngineStartResult
import app.sada.recorder.EngineStartService
import app.sada.recorder.EngineStartTrigger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SetupViewModel(app: Application) : AndroidViewModel(app) {
    private val starter = (app as SadaApp).container.engineStarter
    private val state = MutableStateFlow(Requirements.read(app, engineRunning = false))

    val status: StateFlow<SetupStatus> = state.asStateFlow()
    val starting: StateFlow<Boolean> = starter.starting
    val lastResult: StateFlow<EngineStartResult?> = starter.lastResult

    init {
        // After any attempt, whatever its source, pairing and engine state may have changed
        viewModelScope.launch { starter.starting.collect { if (!it) refresh() } }
    }

    fun refresh() {
        state.update { Requirements.read(getApplication(), it.engineRunning) }
        viewModelScope.launch {
            val running = starter.isRunning()
            state.update { it.copy(engineRunning = running) }
        }
    }

    fun startEngine() {
        EngineStartService.start(getApplication(), EngineStartTrigger.APP)
    }
}
