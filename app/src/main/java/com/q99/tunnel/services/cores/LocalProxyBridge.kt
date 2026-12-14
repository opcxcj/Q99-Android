package com.q99.tunnel.services.cores

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * پل محلی سبک که همزمان هم درخواست‌های SOCKS5/SOCKS4 و هم HTTP/HTTPS (CONNECT و GET/POST)
 * را روی یک پورت ثابت می‌گیرد و از طریق SOCKS5 هسته فعال عبور می‌دهد.
 */
class LocalProxyBridge {
    private var serverSocket: ServerSocket? = null
    private val activeClients = CopyOnWriteArraySet<Socket>()

    @Volatile private var running = false
    @Volatile private var targetCorePort = 1819

    private val txBytes = AtomicLong(0L)
    private val rxBytes = AtomicLong(0L)

    fun start(bindHost: String, listenPort: Int, coreSocksPort: Int, log: (String) -> Unit) {
        stop()
        targetCorePort = coreSocksPort
        txBytes.set(0L)
        rxBytes.set(0L)

        val ss = ServerSocket()
        ss.reuseAddress = true
        ss.bind(InetSocketAddress(InetAddress.getByName(bindHost), listenPort), 128)
        serverSocket = ss
        running = true

        log("Local SOCKS5/HTTP proxy listening on $bindHost:$listenPort → core :$coreSocksPort")

        thread(isDaemon = true, name = "q99-proxy-accept") {
            while (running) {
                try {
                    val client = ss.accept()
                    activeClients.add(client)
                    thread(isDaemon = true, name = "q99-proxy-conn") {
                        handleClient(client)
                    }
                } catch (_: Exception) {
                    if (!running) break
                }
            }
        }
    }

    fun updateCorePort(newPort: Int) {
        targetCorePort = newPort
    }

    fun getStats(): Pair<Long, Long> = txBytes.get() to rxBytes.get()

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null

        val snapshot = activeClients.toList()
        activeClients.clear()
        snapshot.forEach { s ->
            try { s.close() } catch (_: Exception) {}
        }
    }

    private fun handleClient(client: Socket) {
        var coreSock: Socket? = null
        try {
            client.soTimeout = 15_000
            client.tcpNoDelay = true
            val pin = PushbackInputStream(BufferedInputStream(client.getInputStream()), 1)
            val first = pin.read()
            if (first < 0) return
            pin.unread(first)

            if (first == 0x05 || first == 0x04) {
                // کلاینت SOCKS5 / SOCKS4: پاس دادن مستقیم به پورت SOCKS5 هسته
                val upstream = Socket()
                upstream.tcpNoDelay = true
                upstream.connect(InetSocketAddress("127.0.0.1", targetCorePort), 10_000)
                coreSock = upstream
                client.soTimeout = 0
                relayBidirectional(pin, client.getOutputStream(), upstream.getInputStream(), upstream.getOutputStream())
            } else {
                // کلاینت HTTP Proxy (CONNECT یا متدهای عادی HTTP)
                coreSock = handleHttpProxy(pin, client)
            }
        } catch (_: Exception) {
        } finally {
            activeClients.remove(client)
            try { coreSock?.close() } catch (_: Exception) {}
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun handleHttpProxy(pin: PushbackInputStream, client: Socket): Socket? {
        val clientOut = client.getOutputStream()
        val requestLine = readAsciiLine(pin) ?: return null
        val parts = requestLine.trim().split(' ')
        if (parts.size < 3) {
            writeHttpError(clientOut, 400, "Bad Request")
            return null
        }

        val method = parts[0].uppercase()
        val target = parts[1]
        val version = parts[2]

        val headers = mutableListOf<Pair<String, String>>()
        while (true) {
            val line = readAsciiLine(pin) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers.add(line.substring(0, colon).trim() to line.substring(colon + 1).trim())
            }
        }

        if (method == "CONNECT") {
            val (host, port) = parseHostPort(target, 443) ?: run {
                writeHttpError(clientOut, 400, "Invalid Host")
                return null
            }
            val upstream = openSocks5Socket(host, port)
            clientOut.write("$version 200 Connection Established\r\n\r\n".toByteArray(Charsets.US_ASCII))
            clientOut.flush()
            client.soTimeout = 0
            relayBidirectional(pin, clientOut, upstream.getInputStream(), upstream.getOutputStream())
            return upstream
        }

        val uri = try {
            URI(target)
        } catch (_: Exception) {
            null
        }
        val hostHeader = headers.firstOrNull { it.first.equals("Host", ignoreCase = true) }?.second
        val fallbackHostPort = hostHeader?.let { parseHostPort(it, 80) }
        val host = uri?.host?.takeIf { it.isNotBlank() } ?: fallbackHostPort?.first ?: run {
            writeHttpError(clientOut, 400, "Missing Host")
            return null
        }
        val port = when {
            uri != null && uri.port in 1..65535 -> uri.port
            fallbackHostPort != null -> fallbackHostPort.second
            else -> 80
        }
        val path = buildString {
            val rawPath = uri?.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
            append(rawPath)
            if (!uri?.rawQuery.isNullOrEmpty()) {
                append('?')
                append(uri!!.rawQuery)
            }
        }

        val upstream = openSocks5Socket(host, port)
        val upOut = upstream.getOutputStream()

        val reqHeader = StringBuilder()
        reqHeader.append("$method $path $version\r\n")
        if (hostHeader == null) {
            reqHeader.append("Host: ").append(if (port == 80) host else "$host:$port").append("\r\n")
        }
        for ((k, v) in headers) {
            if (k.equals("Proxy-Connection", ignoreCase = true) ||
                k.equals("Proxy-Authorization", ignoreCase = true)
            ) continue
            reqHeader.append("$k: $v\r\n")
        }
        reqHeader.append("\r\n")
        val headerBytes = reqHeader.toString().toByteArray(Charsets.US_ASCII)
        upOut.write(headerBytes)
        upOut.flush()
        txBytes.addAndGet(headerBytes.size.toLong())

        client.soTimeout = 0
        relayBidirectional(pin, clientOut, upstream.getInputStream(), upOut)
        return upstream
    }

    private fun openSocks5Socket(targetHost: String, targetPort: Int): Socket {
        val s = Socket()
        try {
            s.tcpNoDelay = true
            s.soTimeout = 15_000
            s.connect(InetSocketAddress("127.0.0.1", targetCorePort), 10_000)
            val out = s.getOutputStream()
            val inp = s.getInputStream()

            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greet = ByteArray(2)
            readExact(inp, greet)
            check(greet[0] == 0x05.toByte() && greet[1] == 0x00.toByte())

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
            check(head[0] == 0x05.toByte() && head[1] == 0x00.toByte())

            val addrLen = when (head[3].toInt() and 0xFF) {
                1 -> 4
                4 -> 16
                3 -> {
                    val b = inp.read()
                    if (b < 0) throw EOFException()
                    b
                }
                else -> throw IllegalStateException()
            }
            readExact(inp, ByteArray(addrLen + 2))
            s.soTimeout = 0
            return s
        } catch (t: Throwable) {
            try { s.close() } catch (_: Exception) {}
            throw t
        }
    }

    private fun relayBidirectional(
        clientIn: InputStream,
        clientOut: OutputStream,
        upIn: InputStream,
        upOut: OutputStream
    ) {
        val t1 = thread(isDaemon = true, name = "q99-pipe-up") {
            pipeStream(clientIn, upOut, txBytes)
            try { upOut.flush() } catch (_: Exception) {}
        }
        pipeStream(upIn, clientOut, rxBytes)
        try { clientOut.flush() } catch (_: Exception) {}
        try { t1.join(1500) } catch (_: Exception) {}
    }

    private fun pipeStream(inp: InputStream, out: OutputStream, counter: AtomicLong) {
        val buf = ByteArray(16 * 1024)
        try {
            while (running) {
                val n = inp.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                counter.addAndGet(n.toLong())
            }
        } catch (_: Exception) {
        }
    }

    private fun parseHostPort(input: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("[")) {
            val endBracket = trimmed.indexOf(']')
            if (endBracket <= 1) return null
            val host = trimmed.substring(1, endBracket)
            val rest = trimmed.substring(endBracket + 1)
            val port = if (rest.startsWith(":")) rest.substring(1).toIntOrNull() ?: defaultPort else defaultPort
            if (port in 1..65535) host to port else null
        } else {
            val colon = trimmed.lastIndexOf(':')
            if (colon > 0) {
                val host = trimmed.substring(0, colon)
                val port = trimmed.substring(colon + 1).toIntOrNull() ?: return null
                if (port in 1..65535 && host.isNotBlank()) host to port else null
            } else {
                trimmed to defaultPort
            }
        }
    }

    private fun readAsciiLine(inp: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        while (baos.size() < 8192) {
            val b = inp.read()
            if (b < 0) return if (baos.size() == 0) null else baos.toString("US-ASCII")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString("US-ASCII")
    }

    private fun writeHttpError(out: OutputStream, code: Int, msg: String) {
        try {
            out.write("HTTP/1.1 $code $msg\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            out.flush()
        } catch (_: Exception) {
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
