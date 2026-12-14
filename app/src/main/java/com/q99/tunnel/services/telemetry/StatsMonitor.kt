package com.q99.tunnel.services.telemetry

import android.net.InetAddresses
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
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class StatsMonitor(
    private val isConnected: () -> Boolean,
    private val proxyStatsProvider: () -> Pair<Long, Long>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _stats = MutableStateFlow(TrafficStats())
    val stats: StateFlow<TrafficStats> = _stats.asStateFlow()

    private val _exitAddress = MutableStateFlow<String?>(null)
    val exitAddress: StateFlow<String?> = _exitAddress.asStateFlow()

    private var loopJob: Job? = null
    private var ipJob: Job? = null

    @Volatile private var socksPort: Int = 1819
    @Volatile private var proxyMode: Boolean = false
    @Volatile private var lastPingMs: Int? = null
    @Volatile private var pingInFlight = false
    @Volatile private var uiVisible = true
    @Volatile private var running = false

    private var accumulatedRx = 0L
    private var accumulatedTx = 0L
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

    fun start(activeSocksPort: Int, isProxyMode: Boolean = false) {
        stop()
        startInternal(activeSocksPort, isProxyMode, preserveExitIp = false)
    }

    fun pauseByUser() {
        flushDeltaToAccumulated()
        running = false
        loopJob?.cancel()
        ipJob?.cancel()
        loopJob = null
        ipJob = null
        pingInFlight = false
        lastPingMs = null
        baselineSet = false
        _stats.value = TrafficStats(0.0, 0.0, accumulatedRx, accumulatedTx, null)
    }

    fun resumeAfterPause(activeSocksPort: Int, isProxyMode: Boolean = false) {
        startInternal(activeSocksPort, isProxyMode, preserveExitIp = true)
    }

    fun pauseForReconnect() {
        flushDeltaToAccumulated()
        running = false
        loopJob?.cancel()
        ipJob?.cancel()
        loopJob = null
        ipJob = null
        pingInFlight = false
        lastPingMs = null
        baselineSet = false
        _stats.value = TrafficStats(0.0, 0.0, accumulatedRx, accumulatedTx, null)
        _exitAddress.value = null
    }

    fun resumeAfterReconnect(activeSocksPort: Int, isProxyMode: Boolean = false) {
        startInternal(activeSocksPort, isProxyMode, preserveExitIp = false)
    }

    fun stop() {
        running = false
        proxyMode = false
        loopJob?.cancel()
        ipJob?.cancel()
        loopJob = null
        ipJob = null
        pingInFlight = false
        lastPingMs = null
        accumulatedRx = 0L
        accumulatedTx = 0L
        baseRx = 0L
        baseTx = 0L
        prevRx = 0L
        prevTx = 0L
        baselineSet = false
        _stats.value = TrafficStats()
        _exitAddress.value = null
    }

    private fun flushDeltaToAccumulated() {
        if (baselineSet) {
            accumulatedRx += (prevRx - baseRx).coerceAtLeast(0L)
            accumulatedTx += (prevTx - baseTx).coerceAtLeast(0L)
            baseRx = prevRx
            baseTx = prevTx
        }
    }

    private fun startInternal(activeSocksPort: Int, isProxyMode: Boolean, preserveExitIp: Boolean) {
        loopJob?.cancel()
        ipJob?.cancel()
        socksPort = activeSocksPort
        proxyMode = isProxyMode
        running = true
        pingInFlight = false
        lastPingMs = null
        baselineSet = false

        val existingIp = _exitAddress.value
        val hasValidIp = preserveExitIp &&
            !existingIp.isNullOrBlank() &&
            existingIp != "Resolving IP..." &&
            existingIp != "IP unavailable"

        if (!hasValidIp) {
            _exitAddress.value = "Resolving IP..."
        }

        if (uiVisible) {
            startLoop()
        }
        if (!hasValidIp) {
            ipJob = scope.launch {
                delay(1200)
                fetchExitAddress()
            }
        }
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = scope.launch {
            var tick = 0
            while (isActive && running && uiVisible) {
                if (isConnected()) {
                    val raw = if (proxyMode) {
                        val (tx, rx) = proxyStatsProvider()
                        longArrayOf(0L, tx, 0L, rx)
                    } else {
                        try {
                            if (TProxyService.TProxyIsRunning()) TProxyService.TProxyGetStats() else null
                        } catch (_: Throwable) {
                            null
                        }
                    }

                    var downSpeed = 0.0
                    var upSpeed = 0.0
                    var totalRx = accumulatedRx
                    var totalTx = accumulatedTx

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
                            totalTx = accumulatedTx + (tx - baseTx).coerceAtLeast(0L)
                            totalRx = accumulatedRx + (rx - baseRx).coerceAtLeast(0L)
                        }
                    }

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

    private fun openSocks5TunnelSocket(targetHost: String, targetPort: Int, timeoutMs: Int): Socket {
        val s = Socket()
        try {
            s.soTimeout = timeoutMs
            s.connect(InetSocketAddress("127.0.0.1", socksPort), timeoutMs)
            val out = s.getOutputStream()
            val inp = s.getInputStream()

            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greet = ByteArray(2)
            readExact(inp, greet)
            check(greet[0] == 0x05.toByte() && greet[1] == 0x00.toByte()) { "SOCKS5 auth failed" }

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
            check(head[0] == 0x05.toByte() && head[1] == 0x00.toByte()) { "SOCKS5 connect failed" }

            val addrLen = when (head[3].toInt() and 0xFF) {
                1 -> 4
                4 -> 16
                3 -> {
                    val b = inp.read()
                    if (b < 0) throw EOFException()
                    b
                }
                else -> throw IllegalStateException("Unknown ATYP")
            }
            readExact(inp, ByteArray(addrLen + 2))
            return s
        } catch (t: Throwable) {
            try { s.close() } catch (_: Exception) {}
            throw t
        }
    }

    private fun httpsGetViaSocks5(host: String, path: String, timeoutMs: Int = 5500): String? {
        val raw = openSocks5TunnelSocket(host, 443, timeoutMs)
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(raw, host, 443, true) as SSLSocket
        return ssl.use { sock ->
            sock.soTimeout = timeoutMs
            sock.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, sock.session)) {
                return null
            }
            val req = "GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: Q99-Android\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n"
            sock.outputStream.write(req.toByteArray(Charsets.US_ASCII))
            sock.outputStream.flush()

            val allBytes = sock.inputStream.readBytes()
            val sepIdx = findHeaderEnd(allBytes)
            if (sepIdx < 0) return null

            val headers = String(allBytes, 0, sepIdx, Charsets.US_ASCII)
            val statusLine = headers.substringBefore("\r\n")
            if (!statusLine.contains(" 200 ")) return null

            val bodyStart = sepIdx + 4
            val isChunked = headers.contains("transfer-encoding: chunked", ignoreCase = true)
            val bodyBytes = if (isChunked) {
                decodeChunkedBytes(allBytes, bodyStart)
            } else {
                allBytes.copyOfRange(bodyStart, allBytes.size)
            }
            String(bodyBytes, Charsets.UTF_8)
        }
    }

    private fun findHeaderEnd(data: ByteArray): Int {
        for (i in 0..(data.size - 4)) {
            if (data[i] == 13.toByte() && data[i + 1] == 10.toByte() &&
                data[i + 2] == 13.toByte() && data[i + 3] == 10.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private fun decodeChunkedBytes(data: ByteArray, startOffset: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var pos = startOffset
        while (pos < data.size) {
            var lineEnd = -1
            for (i in pos until (data.size - 1)) {
                if (data[i] == 13.toByte() && data[i + 1] == 10.toByte()) {
                    lineEnd = i
                    break
                }
            }
            if (lineEnd < 0) break
            val sizeHex = String(data, pos, lineEnd - pos, Charsets.US_ASCII).substringBefore(';').trim()
            val chunkSize = sizeHex.toIntOrNull(16) ?: break
            if (chunkSize == 0) break
            val chunkStart = lineEnd + 2
            val chunkEnd = (chunkStart + chunkSize).coerceAtMost(data.size)
            out.write(data, chunkStart, chunkEnd - chunkStart)
            pos = chunkEnd + 2
        }
        return out.toByteArray()
    }

    private fun updatePing() {
        try {
            if (!isConnected() || !uiVisible) return
            val raw = openSocks5TunnelSocket("cp.cloudflare.com", 80, 4500)
            raw.use { sock ->
                val start = System.currentTimeMillis()
                val req = "GET /generate_204 HTTP/1.1\r\nHost: cp.cloudflare.com\r\nUser-Agent: Q99-Ping\r\nConnection: close\r\n\r\n"
                sock.outputStream.write(req.toByteArray(Charsets.US_ASCII))
                sock.outputStream.flush()

                val buf = ByteArray(64)
                val read = sock.inputStream.read(buf)
                val elapsed = (System.currentTimeMillis() - start).toInt()
                val line = if (read > 0) String(buf, 0, read, Charsets.US_ASCII) else ""
                lastPingMs = if (line.contains(" 204 ") || line.contains(" 200 ")) elapsed else null
            }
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
            val body = httpsGetViaSocks5("1.1.1.1", "/cdn-cgi/trace") ?: return null
            var ip: String? = null
            var loc: String? = null
            body.lines().forEach { line ->
                when {
                    line.startsWith("ip=") -> ip = line.substring(3).trim()
                    line.startsWith("loc=") -> loc = line.substring(4).trim()
                }
            }
            val validIp = ip?.takeIf { InetAddresses.isNumericAddress(it) } ?: return null
            if (!loc.isNullOrBlank()) "$validIp · ${loc!!.uppercase()}" else validIp
        } catch (_: Exception) {
            null
        }
    }

    private fun tryIpWhoIs(): String? {
        return try {
            val json = httpsGetViaSocks5("ipwho.is", "/") ?: return null
            val start = json.indexOf('{')
            val end = json.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val obj = JSONObject(json.substring(start, end + 1))
            if (!obj.optBoolean("success", true)) return null
            val ip = obj.optString("ip", "").trim()
            val cc = obj.optString("country_code", "").trim()
            if (InetAddresses.isNumericAddress(ip)) {
                if (cc.isNotBlank()) "$ip · ${cc.uppercase()}" else ip
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryIpify(): String? {
        return try {
            val ip = httpsGetViaSocks5("api.ipify.org", "/")?.trim() ?: return null
            ip.takeIf { InetAddresses.isNumericAddress(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun readExact(inp: InputStream, buf: ByteArray) {
        var offset = 0
        while (offset < buf.size) {
            val n = inp.read(buf, offset, buf.size - offset)
            if (n < 0) throw EOFException()
            offset += n
        }
    }
}
