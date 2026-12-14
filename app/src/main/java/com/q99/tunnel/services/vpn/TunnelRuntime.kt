package com.q99.tunnel.services.vpn

import android.content.Context
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.TunnelMode
import com.q99.tunnel.services.config.AppPaths
import com.q99.tunnel.services.config.SettingsStore
import com.q99.tunnel.services.cores.LocalProxyBridge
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
    lateinit var proxyBridge: LocalProxyBridge
        private set

    @Volatile var activeTunnelMode: TunnelMode? = null
        private set

    private val _connectedSinceMs = MutableStateFlow<Long?>(null)
    val connectedSinceMs: StateFlow<Long?> = _connectedSinceMs.asStateFlow()

    private val _pausedElapsedMs = MutableStateFlow<Long?>(null)
    val pausedElapsedMs: StateFlow<Long?> = _pausedElapsedMs.asStateFlow()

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
            proxyBridge = LocalProxyBridge()
            statsMonitor = StatsMonitor(
                isConnected = { orchestrator.state.value == ConnectionState.Connected },
                proxyStatsProvider = { proxyBridge.getStats() }
            )
            initialized = true
        }
    }

    fun setActiveTunnelMode(mode: TunnelMode?) {
        activeTunnelMode = mode
    }

    fun setConnectedNow() {
        if (_connectedSinceMs.value == null) {
            _connectedSinceMs.value = System.currentTimeMillis()
        }
        _pausedElapsedMs.value = null
    }

    fun pauseTimer() {
        val start = _connectedSinceMs.value
        if (start != null && _pausedElapsedMs.value == null) {
            _pausedElapsedMs.value = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        }
    }

    fun resumeTimer() {
        val pausedElapsed = _pausedElapsedMs.value
        if (pausedElapsed != null) {
            _connectedSinceMs.value = System.currentTimeMillis() - pausedElapsed
            _pausedElapsedMs.value = null
        } else if (_connectedSinceMs.value == null) {
            _connectedSinceMs.value = System.currentTimeMillis()
        }
    }

    fun clearConnectedTimestamp() {
        _connectedSinceMs.value = null
        _pausedElapsedMs.value = null
    }

    fun setError(msg: String?) {
        _errorMessage.value = msg
    }
}
