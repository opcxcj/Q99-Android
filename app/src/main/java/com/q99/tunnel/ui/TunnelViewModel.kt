package com.q99.tunnel.ui

import android.app.Application
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import com.q99.tunnel.models.ConnectionProgress
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TrafficStats
import com.q99.tunnel.models.TunnelMode
import com.q99.tunnel.services.cores.TorRunner
import com.q99.tunnel.services.vpn.Q99ProxyService
import com.q99.tunnel.services.vpn.Q99VpnService
import com.q99.tunnel.services.vpn.TunnelRuntime
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class TunnelViewModel(application: Application) : AndroidViewModel(application) {
    init {
        TunnelRuntime.ensureInit(application)
    }

    private val _settings = MutableStateFlow(TunnelRuntime.settingsStore.load())
    val settings: StateFlow<Q99Settings> = _settings.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = TunnelRuntime.orchestrator.state
    val progress: StateFlow<ConnectionProgress> = TunnelRuntime.orchestrator.progress
    val stats: StateFlow<TrafficStats> = TunnelRuntime.statsMonitor.stats
    val exitAddress: StateFlow<String?> = TunnelRuntime.statsMonitor.exitAddress
    val errorMessage: StateFlow<String?> = TunnelRuntime.errorMessage
    val logs: StateFlow<String> = TunnelRuntime.orchestrator.logs
    val connectedSinceMs: StateFlow<Long?> = TunnelRuntime.connectedSinceMs
    val pausedElapsedMs: StateFlow<Long?> = TunnelRuntime.pausedElapsedMs

    private val _activeTunName = MutableStateFlow("Q99Tun")
    val activeTunName: StateFlow<String> = _activeTunName.asStateFlow()

    private val _vpnConsentRequest = MutableSharedFlow<android.content.Intent>(extraBufferCapacity = 1)
    val vpnConsentRequest: SharedFlow<android.content.Intent> = _vpnConsentRequest.asSharedFlow()

    fun updateSettings(transform: (Q99Settings) -> Q99Settings) {
        val old = _settings.value
        val updated = transform(old)
        _settings.value = updated
        TunnelRuntime.settingsStore.save(updated)

        if (old.mode != updated.mode || old.aetherProto != updated.aetherProto || old.ipMode != updated.ipMode) {
            TunnelRuntime.orchestrator.clearGatewayCache(silent = true)
        }
    }

    fun toggleConnection() {
        val app = getApplication<Application>()
        val state = connectionState.value
        val cfg = _settings.value

        when (state) {
            ConnectionState.Disconnected -> {
                if (cfg.tunnelMode == TunnelMode.ProxyOnly) {
                    Q99ProxyService.start(app)
                } else {
                    val prepareIntent = VpnService.prepare(app)
                    if (prepareIntent != null) {
                        _vpnConsentRequest.tryEmit(prepareIntent)
                    } else {
                        Q99VpnService.start(app)
                    }
                }
            }
            ConnectionState.Paused -> resumeConnection()
            ConnectionState.Connected,
            ConnectionState.Connecting,
            ConnectionState.Reconnecting -> disconnect()
        }
    }

    fun pauseConnection() {
        if (connectionState.value != ConnectionState.Connected) return
        val app = getApplication<Application>()
        val activeMode = TunnelRuntime.activeTunnelMode ?: _settings.value.tunnelMode
        if (activeMode == TunnelMode.ProxyOnly) {
            Q99ProxyService.pause(app)
        } else {
            Q99VpnService.pause(app)
        }
    }

    fun resumeConnection() {
        if (connectionState.value != ConnectionState.Paused) return
        val app = getApplication<Application>()
        val activeMode = TunnelRuntime.activeTunnelMode ?: _settings.value.tunnelMode
        if (activeMode == TunnelMode.ProxyOnly) {
            Q99ProxyService.resume(app)
        } else {
            Q99VpnService.resume(app)
        }
    }

    fun disconnect() {
        val app = getApplication<Application>()
        val activeMode = TunnelRuntime.activeTunnelMode ?: _settings.value.tunnelMode
        if (activeMode == TunnelMode.ProxyOnly) {
            Q99ProxyService.stop(app)
        } else {
            Q99VpnService.stop(app)
        }
    }

    fun onVpnPermissionGranted() {
        Q99VpnService.start(getApplication())
    }

    fun dismissError() {
        TunnelRuntime.setError(null)
    }

    fun clearAetherCache(): Int = TunnelRuntime.orchestrator.clearGatewayCache()

    fun resetTorCache(): Boolean = TorRunner.clearStateDirectory(TunnelRuntime.paths)

    fun clearLogs() = TunnelRuntime.orchestrator.clearLogs()
}
