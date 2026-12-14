package com.q99.tunnel.services.cores

import com.q99.tunnel.models.ConnectionProgress
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.CoreMode
import com.q99.tunnel.models.PsiphonMode
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.services.config.AppPaths
import com.q99.tunnel.services.security.ProcessSupervisor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TunnelOrchestrator(private val paths: AppPaths) {
    private val supervisor = ProcessSupervisor(File(paths.runtimeDir, "child.pids"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val torBootstrapRegex = Regex("""Bootstrapped\s+(\d{1,3})%""")

    private val logBuffer = ArrayDeque<String>(201)
    private val recentErrors = ArrayDeque<String>(8)
    private val logLock = Any()

    private val _state = MutableStateFlow(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(ConnectionProgress(0, "Ready"))
    val progress: StateFlow<ConnectionProgress> = _progress.asStateFlow()

    private val _logs = MutableStateFlow("")
    val logs: StateFlow<String> = _logs.asStateFlow()

    private val _connectionLost = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val connectionLost: SharedFlow<String> = _connectionLost.asSharedFlow()

    @Volatile private var activeCfg: Q99Settings? = null
    @Volatile private var activeAether: Process? = null
    @Volatile private var activeTor: Process? = null
    @Volatile private var activeProbeSocket: Socket? = null
    @Volatile private var torBootstrapped: Boolean = false
    @Volatile private var userStopping: Boolean = false
    @Volatile private var isPausedState: Boolean = false
    @Volatile var activeSocksPort: Int = 1819
        private set

    private var watchdogJob: Job? = null

    suspend fun startCoresAndVerify(cfg: Q99Settings): Int = withContext(Dispatchers.IO) {
        userStopping = false
        isPausedState = false
        activeCfg = cfg
        synchronized(logLock) { recentErrors.clear() }
        setState(ConnectionState.Connecting)

        try {
            supervisor.cleanupRecordedOrphans()
            val port = startCoresInternal(
                cfg = cfg,
                isAutoReconnect = false,
                preserveGatewayCache = cfg.quickReconnect
            )
            activeSocksPort = port
            port
        } catch (t: Throwable) {
            closeActiveProbe()
            stopCoresOnly()
            ensureCacheClean(logAlways = false, preserveGatewayCache = false)
            setState(ConnectionState.Disconnected)
            reportProgress(0, if (t is CancellationException) "Connection cancelled." else "Failed to connect")
            throw t
        }
    }

    fun markTunActive(
        stageText: String = "Verified & Protected",
        logMessage: String = "Q99 tunnel verified and active (Q99Tun).",
        onReconnecting: () -> Unit,
        onUnexpectedDrop: suspend (Q99Settings) -> Unit,
        onReconnectFailed: suspend (String) -> Unit
    ) {
        isPausedState = false
        reportProgress(100, stageText)
        setState(ConnectionState.Connected)
        log(logMessage)
        startWatchdog(onReconnecting, onUnexpectedDrop, onReconnectFailed)
    }

    fun setPaused() {
        isPausedState = true
        setState(ConnectionState.Paused)
        reportProgress(100, "Paused · Core Standby")
        log("Tunnel paused (cores kept alive to preserve exit IP).")
    }

    fun setResumed(stageText: String = "Verified & Protected") {
        isPausedState = false
        setState(ConnectionState.Connected)
        reportProgress(100, stageText)
        log("Tunnel resumed with preserved exit session.")
    }

    fun areCoresAlive(cfg: Q99Settings): Boolean {
        val needAether = cfg.mode != CoreMode.TorOnly
        val needTor = cfg.mode == CoreMode.TorOnly || cfg.mode == CoreMode.WarpThenTor || cfg.mode == CoreMode.TorThenPsiphon
        val aetherOk = !needAether || supervisor.isRunning(activeAether)
        val torOk = !needTor || supervisor.isRunning(activeTor)
        return aetherOk && torOk
    }

    fun cancelOngoingProbes() {
        userStopping = true
        isPausedState = false
        closeActiveProbe()
    }

    suspend fun stopAll() = withContext(Dispatchers.IO) {
        userStopping = true
        isPausedState = false
        closeActiveProbe()
        watchdogJob?.cancel()
        watchdogJob = null
        stopCoresOnly()

        val preserveCache = activeCfg?.quickReconnect == true
        ensureCacheClean(logAlways = false, preserveGatewayCache = preserveCache)
        reportProgress(0, "Ready")
        if (_state.value != ConnectionState.Disconnected) {
            setState(ConnectionState.Disconnected)
            log(if (preserveCache) "Disconnected." else "Disconnected (gateway cache cleared).")
        }
    }

    fun clearGatewayCache(silent: Boolean = false): Int {
        var removed = 0
        paths.aetherDir.listFiles { _, name -> name.endsWith("-lastconn.toml") }?.forEach { file ->
            try {
                if (file.delete()) removed++
            } catch (_: Exception) {
            }
        }
        if (!silent || removed > 0) {
            log("Cleared $removed cached gateway file(s).")
        }
        return removed
    }

    fun clearLogs() {
        synchronized(logLock) {
            logBuffer.clear()
            recentErrors.clear()
            _logs.value = ""
        }
    }

    private suspend fun startCoresInternal(
        cfg: Q99Settings,
        isAutoReconnect: Boolean,
        preserveGatewayCache: Boolean
    ): Int {
        reportProgress(8, "Checking cache & core binaries...")
        validateRequiredBinaries(cfg)
        ensureCacheClean(logAlways = !isAutoReconnect, preserveGatewayCache = preserveGatewayCache)

        return when (cfg.mode) {
            CoreMode.TorOnly -> {
                startAndVerifyTor(cfg, upstreamSocksPort = null, baseProgress = 18, maxProgress = 82)
            }
            CoreMode.WarpThenTor -> {
                val warpPort = startAndVerifyAether(cfg, minProgress = 20, maxProgress = 48)
                startAndVerifyTor(cfg, upstreamSocksPort = warpPort, baseProgress = 50, maxProgress = 84)
            }
            CoreMode.TorThenPsiphon -> {
                val torPort = startAndVerifyTor(cfg, upstreamSocksPort = null, baseProgress = 16, maxProgress = 54)
                startAndVerifyPsiphonOverTor(cfg, torPort)
            }
            CoreMode.AetherOnly, CoreMode.ChainedAetherFirst -> {
                startAndVerifyAether(cfg, minProgress = 20, maxProgress = 82)
            }
        }
    }

    private suspend fun startAndVerifyAether(
        cfg: Q99Settings,
        minProgress: Int,
        maxProgress: Int,
        upstreamOverride: String? = null
    ): Int {
        val aetherPort = resolveAvailablePort(Q99Settings.sanitizePort(cfg.aetherSocksPort, 1819))
        val psiphonPort = resolveAvailablePort(Q99Settings.sanitizePort(cfg.psiphonSocksPort, 10808), exclude = aetherPort)

        reportProgress(minProgress, "Starting Aether core...")
        val res = AetherRunner.start(supervisor, paths, cfg, aetherPort, psiphonPort, ::onAetherOutput, upstreamOverride)
        activeAether = res.process

        val timeoutMs = if (cfg.mode == CoreMode.ChainedAetherFirst) {
            75_000L
        } else {
            maxOf(50, cfg.masqueStartupSecs + 25) * 1000L
        }

        reportProgress(minProgress + 6, "Waiting for Aether SOCKS5 listener...")
        waitForPort(res.process, res.targetSocksPort, 25_000L)

        reportProgress(minProgress + 12, "Verifying Aether tunnel connectivity...")
        verifySocksConnectivity(res.process, res.targetSocksPort, timeoutMs, minProgress + 12, maxProgress)
        return res.targetSocksPort
    }

    private suspend fun startAndVerifyPsiphonOverTor(cfg: Q99Settings, torPort: Int): Int {
        val upstream = "socks5://127.0.0.1:$torPort"
        val firstTimeoutMs = if (cfg.psiphonTransportMode == PsiphonMode.Auto) 40_000L else 75_000L
        return try {
            launchPsiphonOverTorOnce(cfg, upstream, null, firstTimeoutMs, torPort)
        } catch (ex: Exception) {
            if (cfg.psiphonTransportMode == PsiphonMode.Auto && !userStopping) {
                log("Psiphon Auto over Tor failed (${ex.message}). Retrying via CDN fronting...")
                supervisor.stopProcess(activeAether)
                activeAether = null
                delay(500)
                launchPsiphonOverTorOnce(cfg, upstream, PsiphonMode.Cdn, 70_000L, torPort)
            } else {
                throw ex
            }
        }
    }

    private suspend fun launchPsiphonOverTorOnce(
        cfg: Q99Settings,
        upstream: String,
        modeOverride: PsiphonMode?,
        timeoutMs: Long,
        torPort: Int
    ): Int {
        reportProgress(
            58,
            if (modeOverride == PsiphonMode.Cdn) "Retrying Psiphon via CDN over Tor..." else "Starting Psiphon over Tor..."
        )
        val psPort = resolveAvailablePort(Q99Settings.sanitizePort(cfg.psiphonSocksPort, 10808), exclude = torPort)
        val aePort = resolveAvailablePort(Q99Settings.sanitizePort(cfg.aetherSocksPort, 1819), exclude = psPort)
        val res = AetherRunner.start(supervisor, paths, cfg, aePort, psPort, ::onAetherOutput, upstream, modeOverride)
        activeAether = res.process
        waitForPort(res.process, res.targetSocksPort, 25_000L)
        verifySocksConnectivity(res.process, res.targetSocksPort, timeoutMs, 64, 83)
        return res.targetSocksPort
    }

    private suspend fun startAndVerifyTor(
        cfg: Q99Settings,
        upstreamSocksPort: Int?,
        baseProgress: Int,
        maxProgress: Int
    ): Int {
        torBootstrapped = false
        val torPort = resolveAvailablePort(Q99Settings.sanitizePort(cfg.torSocksPort, 9050), exclude = upstreamSocksPort ?: -1)
        reportProgress(baseProgress, "Starting official Tor core...")
        val res = TorRunner.start(supervisor, paths, cfg, torPort, upstreamSocksPort) { msg ->
            onTorOutput(msg, baseProgress, maxProgress - 3)
        }
        activeTor = res.process

        waitForPort(res.process, res.torSocksPort, 25_000L)

        val bootstrapTimeoutMs = if (cfg.torBridgeMode == com.q99.tunnel.models.TorBridgeType.Direct) 95_000L else 150_000L
        val deadline = System.currentTimeMillis() + bootstrapTimeoutMs

        while (!torBootstrapped && System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            throwIfExited(res.process, "Tor")
            activeAether?.let { throwIfExited(it, "Aether") }
            delay(350)
        }

        if (!torBootstrapped) {
            val hint = if (cfg.mode != CoreMode.TorThenPsiphon && cfg.torExitCountry.isNotBlank()) {
                " (Exit country '${cfg.torExitCountry.uppercase()}' may have no reachable exits; try Auto)"
            } else ""
            throw IllegalStateException("Tor did not finish bootstrapping within ${bootstrapTimeoutMs / 1000}s.$hint${formatLastLineHint()}")
        }

        reportProgress(maxProgress - 2, "Verifying internet through Tor...")
        verifySocksConnectivity(res.process, res.torSocksPort, 45_000L, maxProgress - 2, maxProgress)
        return res.torSocksPort
    }

    private fun startWatchdog(
        onReconnecting: () -> Unit,
        onUnexpectedDrop: suspend (Q99Settings) -> Unit,
        onReconnectFailed: suspend (String) -> Unit
    ) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(5000)
                val cfg = activeCfg ?: return@launch
                if (userStopping) return@launch

                val needAether = cfg.mode != CoreMode.TorOnly
                val needTor = cfg.mode == CoreMode.TorOnly || cfg.mode == CoreMode.WarpThenTor || cfg.mode == CoreMode.TorThenPsiphon

                val aetherDead = needAether && !supervisor.isRunning(activeAether)
                val torDead = needTor && !supervisor.isRunning(activeTor)

                if (aetherDead || torDead) {
                    val who = if (aetherDead) {
                        if (cfg.mode == CoreMode.TorThenPsiphon) "Psiphon core" else "Aether core"
                    } else "Tor core"
                    log("$who exited unexpectedly. Attempting reconnect...")
                    handleUnexpectedDrop(cfg, onReconnecting, onUnexpectedDrop, onReconnectFailed)
                    return@launch
                }
            }
        }
    }

    private suspend fun handleUnexpectedDrop(
        cfg: Q99Settings,
        onReconnecting: () -> Unit,
        onUnexpectedDrop: suspend (Q99Settings) -> Unit,
        onReconnectFailed: suspend (String) -> Unit
    ) {
        if (userStopping) return
        val wasPaused = isPausedState
        setState(ConnectionState.Reconnecting)
        reportProgress(35, "Connection lost, reconnecting...")
        onReconnecting()

        val retryDelays = longArrayOf(1500L, 3000L, 5000L, 8000L)
        for ((idx, waitMs) in retryDelays.withIndex()) {
            val attempt = idx + 1
            if (userStopping) return
            try {
                stopCoresOnly()
                delay(waitMs)
                if (userStopping) return
                val preserveCache = attempt == 1 && cfg.quickReconnect
                reportProgress(45, "Reconnecting (attempt $attempt/${retryDelays.size})...")
                val port = startCoresInternal(
                    cfg = cfg,
                    isAutoReconnect = true,
                    preserveGatewayCache = preserveCache
                )
                activeSocksPort = port
                isPausedState = wasPaused
                onUnexpectedDrop(cfg)
                return
            } catch (c: CancellationException) {
                throw c
            } catch (ex: Exception) {
                log("Auto-reconnect attempt $attempt failed: ${ex.message}")
            }
        }

        if (!userStopping) {
            val reason = "Tunnel connection dropped and automatic reconnect failed."
            log(reason)
            _connectionLost.tryEmit(reason)
            onReconnectFailed(reason)
        }
    }

    private fun stopCoresOnly() {
        activeAether = null
        activeTor = null
        torBootstrapped = false
        supervisor.stopAll()
        cleanupRuntimeArtifacts()
    }

    private fun resolveAvailablePort(preferred: Int, exclude: Int = -1): Int {
        if (preferred != exclude) {
            try {
                ServerSocket().use { ss ->
                    ss.reuseAddress = true
                    ss.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), preferred))
                    return preferred
                }
            } catch (_: Exception) {
            }
        }
        return ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { ss ->
            val p = ss.localPort
            if (p != exclude) p else ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        }
    }

    private fun validateRequiredBinaries(cfg: Q99Settings) {
        if (cfg.mode != CoreMode.TorOnly) {
            check(paths.aetherExe.exists()) { "Missing native core: libaether.so" }
        }
        if (cfg.mode == CoreMode.ChainedAetherFirst || cfg.mode == CoreMode.TorThenPsiphon) {
            check(paths.psiphonExe.exists()) { "Missing native core: libpsiphon-tunnel-core.so" }
        }
        if (cfg.mode == CoreMode.TorOnly || cfg.mode == CoreMode.WarpThenTor || cfg.mode == CoreMode.TorThenPsiphon) {
            check(paths.torExe.exists()) { "Missing native core: libtor.so" }
        }
    }

    private fun ensureCacheClean(logAlways: Boolean, preserveGatewayCache: Boolean) {
        cleanupRuntimeArtifacts()
        val removed = if (preserveGatewayCache) 0 else clearGatewayCache(silent = true)
        val remaining = paths.aetherDir.listFiles { _, name -> name.endsWith("-lastconn.toml") }?.size ?: 0
        if (logAlways || removed > 0) {
            log("Cache check: cleared $removed, remaining $remaining cached gateway file(s).")
        }
    }

    private fun cleanupRuntimeArtifacts() {
        listOf("torrc", "psiphon-upstream.json", "hev-tunnel.yml").forEach { name ->
            try {
                val f = File(paths.runtimeDir, name)
                if (f.exists()) f.delete()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun waitForPort(proc: Process, port: Int, timeoutMs: Long) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            throwIfExited(proc, "Core")
            try {
                val s = Socket()
                activeProbeSocket = s
                s.use {
                    it.connect(InetSocketAddress("127.0.0.1", port), 800)
                }
                return
            } catch (_: Exception) {
                delay(300)
            } finally {
                activeProbeSocket = null
            }
        }
        throw IllegalStateException("Core did not open local port 127.0.0.1:$port in time.${formatLastLineHint()}")
    }

    private suspend fun verifySocksConnectivity(
        proc: Process,
        socksPort: Int,
        timeoutMs: Long,
        minPct: Int,
        maxPct: Int
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var attempt = 0
        while (System.currentTimeMillis() < deadline) {
            currentCoroutineContext().ensureActive()
            throwIfExited(proc, "Core")
            activeTor?.takeIf { it != proc }?.let { throwIfExited(it, "Tor") }
            activeAether?.takeIf { it != proc }?.let { throwIfExited(it, "Aether") }

            attempt++
            val pct = minOf(maxPct, minPct + minOf(maxPct - minPct, attempt * 2))
            reportProgress(pct, "Verifying internet through tunnel (try $attempt)...")

            val host = if (attempt % 2 == 1) "cp.cloudflare.com" else "www.gstatic.com"
            if (probeHttpThroughSocks5(socksPort, host, 80, "/generate_204")) {
                log("Connectivity probe succeeded via $host (attempt $attempt).")
                return
            }
            delay(1500)
        }
        throw IllegalStateException("Core started but could not reach the internet within ${timeoutMs / 1000}s.${formatLastLineHint()}")
    }

    private fun probeHttpThroughSocks5(socksPort: Int, targetHost: String, targetPort: Int, path: String): Boolean {
        val s = Socket()
        activeProbeSocket = s
        return try {
            s.use { sock ->
                sock.soTimeout = 7000
                sock.connect(InetSocketAddress("127.0.0.1", socksPort), 5000)
                val out = sock.getOutputStream()
                val inp = sock.getInputStream()

                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                val greet = ByteArray(2)
                readExact(inp, greet)
                if (greet[0] != 0x05.toByte() || greet[1] != 0x00.toByte()) return false

                val hostBytes = targetHost.toByteArray(Charsets.US_ASCII)
                val req = ByteArray(4 + 1 + hostBytes.size + 2)
                req[0] = 0x05
                req[1] = 0x01
                req[2] = 0x00
                req[3] = 0x03
                req[4] = hostBytes.size.toByte()
                System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
                req[req.size - 2] = (targetPort shr 8).toByte()
                req[req.size - 1] = (targetPort and 0xFF).toByte()
                out.write(req)
                out.flush()

                val head = ByteArray(4)
                readExact(inp, head)
                if (head[0] != 0x05.toByte() || head[1] != 0x00.toByte()) return false

                val addrLen = when (head[3].toInt() and 0xFF) {
                    1 -> 4
                    4 -> 16
                    3 -> {
                        val b = inp.read()
                        if (b < 0) return false
                        b
                    }
                    else -> return false
                }
                readExact(inp, ByteArray(addrLen + 2))

                val httpReq = "GET $path HTTP/1.1\r\nHost: $targetHost\r\nUser-Agent: Q99-Probe\r\nConnection: close\r\n\r\n"
                out.write(httpReq.toByteArray(Charsets.US_ASCII))
                out.flush()

                val buf = ByteArray(64)
                val read = inp.read(buf)
                if (read <= 0) return false
                val line = String(buf, 0, read, Charsets.US_ASCII)
                line.startsWith("HTTP/1.", ignoreCase = true) && (line.contains(" 204 ") || line.contains(" 200 "))
            }
        } catch (_: Exception) {
            false
        } finally {
            activeProbeSocket = null
        }
    }

    private fun closeActiveProbe() {
        try {
            activeProbeSocket?.close()
        } catch (_: Exception) {
        }
        activeProbeSocket = null
    }

    private fun readExact(inp: java.io.InputStream, buf: ByteArray) {
        var offset = 0
        while (offset < buf.size) {
            val n = inp.read(buf, offset, buf.size - offset)
            if (n < 0) throw java.io.EOFException("Unexpected EOF from SOCKS5")
            offset += n
        }
    }

    private fun throwIfExited(proc: Process, name: String) {
        if (!supervisor.isRunning(proc)) {
            val code = try { proc.exitValue() } catch (_: Exception) { -1 }
            throw IllegalStateException("$name exited (code $code).${formatLastLineHint()}")
        }
    }

    private fun onTorOutput(msg: String, baseProgress: Int, maxBootstrapProgress: Int) {
        log("[tor] $msg")
        if (userStopping) return
        val m = torBootstrapRegex.find(msg) ?: return
        val pct = m.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return
        if (pct >= 100) torBootstrapped = true
        if (_state.value == ConnectionState.Connecting || _state.value == ConnectionState.Reconnecting) {
            val span = maxOf(10, maxBootstrapProgress - baseProgress)
            val bar = baseProgress + (pct * span / 100)
            reportProgress(bar, "Tor bootstrapping ($pct%)...")
        }
    }

    private fun onAetherOutput(msg: String) {
        log("[aether] $msg")
        if (userStopping || isPausedState) return
        if (_state.value == ConnectionState.Connected &&
            (msg.contains("reconnecting", ignoreCase = true) || msg.contains("connection lost", ignoreCase = true))
        ) {
            setState(ConnectionState.Reconnecting)
            reportProgress(60, "Core reconnecting...")
        } else if (_state.value == ConnectionState.Reconnecting &&
            (msg.contains("reconnected", ignoreCase = true) ||
                msg.contains("tunnel ready", ignoreCase = true) ||
                msg.contains("socks5 listening", ignoreCase = true))
        ) {
            setState(ConnectionState.Connected)
            reportProgress(100, "Verified & Protected")
        }
    }

    private fun setState(state: ConnectionState) {
        _state.value = state
    }

    private fun reportProgress(percent: Int, stage: String) {
        _progress.value = ConnectionProgress(percent, stage)
    }

    fun log(line: String) {
        val entry = "${timeFmt.format(Date())} $line"
        synchronized(logLock) {
            if (logBuffer.size >= 200) logBuffer.removeFirst()
            logBuffer.addLast(entry)
            if (recentErrors.size >= 6) recentErrors.removeFirst()
            recentErrors.addLast(line)
            _logs.value = logBuffer.joinToString("\n")
        }
    }

    private fun formatLastLineHint(): String = synchronized(logLock) {
        if (recentErrors.isEmpty()) "" else " Last log: ${recentErrors.last()}"
    }
}
