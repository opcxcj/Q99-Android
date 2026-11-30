package com.q99.tunnel.services.telemetry

import com.q99.tunnel.models.TrafficStats
import hev.htproxy.TProxyService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

class StatsMonitor(private val isConnected: () -> Boolean) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _stats = MutableStateFlow(TrafficStats())
    val stats: StateFlow<TrafficStats> = _stats.asStateFlow()

    private val _exitAddress = MutableStateFlow<String?>(null)
    val exitAddress: StateFlow<String?> = _exitAddress.asStateFlow()

    private var loopJob: Job? = null
    private var ipJob: Job? = null

    @Volatile private var socksPort: Int = 1819
    @Volatile private var lastPingMs: Int? = null
    @Volatile private var pingInFlight = false
    @Volatile private var uiVisible = true
    @Volatile private var running = false

    private var baseTx = 0L
    private var baseRx = 0L
    private var prevTx = 0L
    private var prevRx = 0L
    private var baselineSet = false

    fun setUiVisible(visible: Boolean) {
        uiVisible = visible
        if (!running) return
        if (visible) {
            if (loopJob?.isActive != true) {
                startLoop()
            }
        } else {
            loopJob?.cancel()
            loopJob = null
        }
    }

    fun start(activeSocksPort: Int) {
        stop()
        socksPort = activeSocksPort
        running = true
        lastPingMs = null
        baselineSet = false
        _exitAddress.value = "Resolving IP..."

        if (uiVisible) {
            startLoop()
        }
        ipJob = scope.launch {
            delay(1200)
            fetchExitAddress()
        }
    }

    fun stop() {
        running = false
        loopJob?.cancel()
        ipJob?.cancel()
        loopJob = null
        ipJob = null
        lastPingMs = null
        baselineSet = false
        _stats.value = TrafficStats()
        _exitAddress.value = null
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = scope.launch {
            var tick = 0
            while (isActive && running && uiVisible) {
                if (isConnected()) {
                    val raw = try {
                        if (TProxyService.TProxyIsRunning()) TProxyService.TProxyGetStats() else null
                    } catch (_: Throwable) {
                        null
                    }

                    var downSpeed = 0.0
                    var upSpeed = 0.0
                    var totalRx = 0L
                    var totalTx = 0L

                    if (raw != null && raw.size >= 4) {
                        val tx = raw[1]
                        val rx = raw[3]
                        if (!baselineSet) {
                            baseTx = tx
                            prevTx = tx
                            baseRx = rx
                            prevRx = rx
                            baselineSet = true
                        } else {
                            upSpeed = (tx - prevTx).coerceAtLeast(0L).toDouble()
                            downSpeed = (rx - prevRx).coerceAtLeast(0L).toDouble()
                            prevTx = tx
                            prevRx = rx
                            totalTx = (tx - baseTx).coerceAtLeast(0L)
                            totalRx = (rx - baseRx).coerceAtLeast(0L)
                        }
                    }

                    // وقتی برنامه روی صفحه باز است هر ۵ ثانیه پینگ بگیر (در پس‌زمینه کاملاً خاموش می‌شود)
                    if (tick % 5 == 0 && !pingInFlight) {
                        pingInFlight = true
                        launch { updatePing() }
                    }

                    _stats.value = TrafficStats(
                        downloadBytesPerSec = downSpeed,
                        uploadBytesPerSec = upSpeed,
                        totalReceivedBytes = totalRx,
                        totalSentBytes = totalTx,
                        pingMs = lastPingMs
                    )
                    tick++
                }
                delay(1000)
            }
        }
    }

    private fun socksProxy(): Proxy =
        Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort))

    private fun httpGetThroughTunnel(urlStr: String, timeoutMs: Int = 5000): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection(socksProxy()) as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Q99-Android")
        }
        return try {
            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else ""
            code to body
        } finally {
            conn.disconnect()
        }
    }

    private fun updatePing() {
        try {
            if (!isConnected() || !uiVisible) {
                return
            }
            val start = System.currentTimeMillis()
            val (code, _) = httpGetThroughTunnel("https://cp.cloudflare.com/generate_204", 4500)
            val elapsed = (System.currentTimeMillis() - start).toInt()
            lastPingMs = if (code in 200..299) elapsed else null
        } catch (_: Exception) {
            lastPingMs = null
        } finally {
            pingInFlight = false
        }
    }

    private suspend fun fetchExitAddress() {
        for (attempt in 0 until 3) {
            if (!isConnected()) return
            if (attempt > 0) delay(2000)
            val info = tryCloudflareTrace() ?: tryIpWhoIs() ?: tryIpify()
            if (!info.isNullOrBlank()) {
                if (isConnected()) _exitAddress.value = info
                return
            }
        }
        if (isConnected()) _exitAddress.value = "IP unavailable"
    }

    private fun tryCloudflareTrace(): String? {
        return try {
            val (code, body) = httpGetThroughTunnel("https://1.1.1.1/cdn-cgi/trace")
            if (code !in 200..299) return null
            var ip: String? = null
            var loc: String? = null
            body.lines().forEach { line ->
                when {
                    line.startsWith("ip=") -> ip = line.substring(3).trim()
                    line.startsWith("loc=") -> loc = line.substring(4).trim()
                }
            }
            if (!ip.isNullOrBlank()) {
                if (!loc.isNullOrBlank()) "$ip · ${loc!!.uppercase()}" else ip
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryIpWhoIs(): String? {
        return try {
            val (code, json) = httpGetThroughTunnel("https://ipwho.is/")
            if (code !in 200..299) return null
            val obj = JSONObject(json)
            if (!obj.optBoolean("success", true)) return null
            val ip = obj.optString("ip", "")
            val cc = obj.optString("country_code", "")
            if (ip.isNotBlank()) {
                if (cc.isNotBlank()) "$ip · ${cc.uppercase()}" else ip
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryIpify(): String? {
        return try {
            val (code, ip) = httpGetThroughTunnel("https://api.ipify.org")
            if (code in 200..299 && ip.isNotBlank()) ip.trim() else null
        } catch (_: Exception) {
            null
        }
    }
}
