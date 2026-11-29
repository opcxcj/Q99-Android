package com.q99.tunnel.services.vpn

import android.content.Context
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.services.config.AppPaths
import com.q99.tunnel.services.config.SettingsStore
import com.q99.tunnel.services.cores.TunnelOrchestrator
import com.q99.tunnel.services.telemetry.StatsMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object TunnelRuntime {
    @Volatile private var initialized = false

    lateinit var paths: AppPaths
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var orchestrator: TunnelOrchestrator
        private set
    lateinit var statsMonitor: StatsMonitor
        private set

    private val _connectedSinceMs = MutableStateFlow<Long?>(null)
    val connectedSinceMs: StateFlow<Long?> = _connectedSinceMs.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            paths = AppPaths(appCtx)
            settingsStore = SettingsStore(appCtx)
            orchestrator = TunnelOrchestrator(paths)
            statsMonitor = StatsMonitor { orchestrator.state.value == ConnectionState.Connected }
            initialized = true
        }
    }

    fun setConnectedNow() {
        if (_connectedSinceMs.value == null) {
            _connectedSinceMs.value = System.currentTimeMillis()
        }
    }

    fun clearConnectedTimestamp() {
        _connectedSinceMs.value = null
    }

    fun setError(msg: String?) {
        _errorMessage.value = msg
    }
}
