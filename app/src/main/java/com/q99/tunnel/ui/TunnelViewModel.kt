package com.q99.tunnel.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.q99.tunnel.models.ConnectionProgress
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TrafficStats
import com.q99.tunnel.services.config.SettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class TunnelViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val logLines = ArrayDeque<String>(201)

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<Q99Settings> = _settings.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _progress = MutableStateFlow(ConnectionProgress(0, "Ready"))
    val progress: StateFlow<ConnectionProgress> = _progress.asStateFlow()

    private val _stats = MutableStateFlow(TrafficStats())
    val stats: StateFlow<TrafficStats> = _stats.asStateFlow()

    private val _exitAddress = MutableStateFlow<String?>(null)
    val exitAddress: StateFlow<String?> = _exitAddress.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _logs = MutableStateFlow("")
    val logs: StateFlow<String> = _logs.asStateFlow()

    private val _connectedSinceMs = MutableStateFlow<Long?>(null)
    val connectedSinceMs: StateFlow<Long?> = _connectedSinceMs.asStateFlow()

    private val _activeTunName = MutableStateFlow("Q99Tun")
    val activeTunName: StateFlow<String> = _activeTunName.asStateFlow()

    private var connectionJob: Job? = null
    private var telemetryJob: Job? = null

    init {
        appendLog("Q99 Android UI initialized (Phase 1 Preview).")
    }

    fun updateSettings(transform: (Q99Settings) -> Q99Settings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        store.save(updated)
    }

    fun toggleConnection() {
        if (_connectionState.value == ConnectionState.Disconnected) {
            startPreviewConnection()
        } else {
            disconnect()
        }
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    fun clearAetherCache(): Int {
        appendLog("Cleared cached gateway files (0 on Phase 1 preview).")
        return 0
    }

    fun resetTorCache(): Boolean {
        appendLog("Tor state directory cleared.")
        return true
    }

    // TODO Phase 2: Replace preview simulation with real VpnService + libbox + Aether/Tor/Psiphon cores.
    private fun startPreviewConnection() {
        _errorMessage.value = null
        connectionJob?.cancel()
        connectionJob = viewModelScope.launch {
            val cfg = _settings.value
            _connectionState.value = ConnectionState.Connecting
            appendLog("Starting ${cfg.getActiveProfileTitle()}...")

            val steps = listOf(
                15 to "Checking native core binaries...",
                35 to "Starting core (${cfg.mode.label})...",
                60 to "Verifying tunnel connectivity...",
                85 to if (cfg.enableDnsLeakGuard) "Applying DNS leak guard..." else "Preparing TUN...",
                100 to "Verified & Protected"
            )

            for ((pct, label) in steps) {
                _progress.value = ConnectionProgress(pct, label)
                appendLog(label)
                delay(320)
            }

            _connectionState.value = ConnectionState.Connected
            _connectedSinceMs.value = System.currentTimeMillis()
            _exitAddress.value = "Preview · Local UI Mode"
            appendLog("Tunnel preview active (${_activeTunName.value}).")
            startTelemetryPreview()
        }
    }

    private fun startTelemetryPreview() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch {
            var totalRx = 0L
            var totalTx = 0L
            while (isActive && _connectionState.value == ConnectionState.Connected) {
                val down = Random.nextDouble(12_000.0, 480_000.0)
                val up = Random.nextDouble(3_000.0, 95_000.0)
                totalRx += down.toLong()
                totalTx += up.toLong()
                _stats.value = TrafficStats(
                    downloadBytesPerSec = down,
                    uploadBytesPerSec = up,
                    totalReceivedBytes = totalRx,
                    totalSentBytes = totalTx,
                    pingMs = Random.nextInt(45, 110)
                )
                delay(1000)
            }
        }
    }

    fun disconnect() {
        connectionJob?.cancel()
        telemetryJob?.cancel()
        _connectionState.value = ConnectionState.Disconnected
        _connectedSinceMs.value = null
        _exitAddress.value = null
        _stats.value = TrafficStats()
        _progress.value = ConnectionProgress(0, "Ready")
        appendLog("Disconnected.")
    }

    fun appendLog(line: String) {
        val entry = "${timeFmt.format(Date())} $line"
        synchronized(logLines) {
            if (logLines.size >= 200) logLines.removeFirst()
            logLines.addLast(entry)
            _logs.value = logLines.joinToString("\n")
        }
    }
}
