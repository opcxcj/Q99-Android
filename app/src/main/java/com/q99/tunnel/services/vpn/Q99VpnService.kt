package com.q99.tunnel.services.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.q99.tunnel.MainActivity
import com.q99.tunnel.R
import com.q99.tunnel.models.CoreMode
import com.q99.tunnel.models.Q99Settings
import hev.htproxy.TProxyService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class Q99VpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private var connectJob: Job? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var userStopRequested = false

    override fun onCreate() {
        super.onCreate()
        TunnelRuntime.ensureInit(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            userStopRequested = true
            setShouldStayConnected(false)
            stopVpnAndService()
            return START_NOT_STICKY
        }

        val isStickyRestart = intent == null
        val isAlwaysOn = action == SERVICE_INTERFACE

        if (isStickyRestart && !shouldStayConnected()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == ACTION_START || isAlwaysOn || isStickyRestart) {
            userStopRequested = false
            setShouldStayConnected(true)
            val cfg = TunnelRuntime.settingsStore.load()
            startForeground(NOTIFICATION_ID, buildNotification("Connecting...", cfg.getActiveProfileTitle()))
            Q99TileService.requestUpdate(this)
            startVpn(cfg)
            return START_STICKY
        }

        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
    }

    override fun onRevoke() {
        userStopRequested = true
        setShouldStayConnected(false)
        TunnelRuntime.orchestrator.log("VPN permission revoked by system.")
        stopVpnAndService()
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterNetworkMonitor()
        TunnelRuntime.statsMonitor.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startVpn(cfg: Q99Settings) {
        connectJob?.cancel()
        TunnelRuntime.setError(null)
        connectJob = serviceScope.launch {
            stateMutex.withLock {
                if (userStopRequested) {
                    cleanupAndStopInternal()
                    return@withLock
                }
                try {
                    if (cfg.preConnectKillSwitch) {
                        startConnectingShield(cfg)
                    }
                    val socksPort = TunnelRuntime.orchestrator.startCoresAndVerify(cfg)
                    if (userStopRequested) {
                        cleanupAndStopInternal()
                        return@withLock
                    }
                    startTunBridge(cfg, socksPort)
                    registerNetworkMonitor()
                    TunnelRuntime.setConnectedNow()
                    activateWatchdogFor(cfg)
                    TunnelRuntime.statsMonitor.start(socksPort)
                    updateNotification("Connected", cfg.getActiveProfileTitle())
                    Q99TileService.requestUpdate(this@Q99VpnService)
                } catch (_: CancellationException) {
                    cleanupAndStopInternal()
                } catch (ex: Throwable) {
                    setShouldStayConnected(false)
                    TunnelRuntime.orchestrator.log("Connection failed: ${ex.message}")
                    TunnelRuntime.setError(ex.message ?: "Failed to connect.")
                    cleanupAndStopInternal()
                }
            }
        }
    }

    private fun activateWatchdogFor(cfg: Q99Settings) {
        TunnelRuntime.orchestrator.markTunActive(
            onReconnecting = {
                TunnelRuntime.statsMonitor.pauseForReconnect()
                updateNotification("Reconnecting...", cfg.getActiveProfileTitle())
                Q99TileService.requestUpdate(this@Q99VpnService)
            },
            onUnexpectedDrop = { reconnectCfg ->
                stateMutex.withLock {
                    if (!userStopRequested) {
                        onTunnelReconnected(reconnectCfg)
                    }
                }
            },
            onReconnectFailed = { reason ->
                serviceScope.launch {
                    stateMutex.withLock {
                        setShouldStayConnected(false)
                        if (!userStopRequested) {
                            TunnelRuntime.setError(reason)
                        }
                        cleanupAndStopInternal()
                    }
                }
            }
        )
    }

    private fun onTunnelReconnected(reconnectCfg: Q99Settings) {
        val port = TunnelRuntime.orchestrator.activeSocksPort
        startTunBridge(reconnectCfg, port)
        activateWatchdogFor(reconnectCfg)
        TunnelRuntime.statsMonitor.resumeAfterReconnect(port)
        updateNotification("Connected", reconnectCfg.getActiveProfileTitle())
        Q99TileService.requestUpdate(this@Q99VpnService)
    }

    private fun startConnectingShield(cfg: Q99Settings) {
        try {
            stopTunOnly()
            val builder = buildBaseVpnBuilder(cfg, useMapDns = true, fallbackDns = "198.18.0.2")
            tunInterface = builder.establish()
            if (tunInterface != null) {
                TunnelRuntime.orchestrator.log("Pre-connect Kill-Switch shield active.")
            }
        } catch (ex: Exception) {
            TunnelRuntime.orchestrator.log("Warning: failed to start pre-connect shield: ${ex.message}")
        }
    }

    private fun startTunBridge(cfg: Q99Settings, socksPort: Int) {
        try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        } catch (_: Throwable) {
        }

        val isTorExit = cfg.mode == CoreMode.TorOnly || cfg.mode == CoreMode.WarpThenTor
        val useMapDns = cfg.enableDnsLeakGuard || isTorExit
        val fallbackDns = cfg.tunnelDns.split(',').firstOrNull()?.trim()
            ?.takeIf { isValidIpv4(it) } ?: "1.1.1.1"

        val builder = buildBaseVpnBuilder(cfg, useMapDns, fallbackDns)
        val newTun = builder.establish()
            ?: throw IllegalStateException("Android refused to establish VPN TUN interface.")

        val oldTun = tunInterface
        tunInterface = newTun

        val hevConfigFile = File(TunnelRuntime.paths.runtimeDir, "hev-tunnel.yml")
        hevConfigFile.writeText(buildHevConfigYaml(socksPort, useMapDns, forwardIpv6 = !cfg.blockIpv6Traffic))

        val started = TProxyService.TProxyStartService(hevConfigFile.absolutePath, newTun.fd)
        try {
            oldTun?.close()
        } catch (_: Exception) {
        }

        if (!started) {
            throw IllegalStateException("Failed to start hev-socks5-tunnel native bridge.")
        }
    }

    private fun buildBaseVpnBuilder(
        cfg: Q99Settings,
        useMapDns: Boolean,
        fallbackDns: String
    ): Builder {
        val builder = Builder()
            .setSession("Q99")
            .setMtu(1400)
            .addAddress("198.18.0.1", 24)
            .addDnsServer(if (useMapDns) "198.18.0.2" else fallbackDns)

        if (cfg.bypassLan) {
            addPublicIpv4Routes(builder)
        } else {
            builder.addRoute("0.0.0.0", 0)
        }

        builder.addAddress("fdfe:dcba:9876::1", 126)
        builder.addRoute("::", 0)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        try {
            builder.addDisallowedApplication(packageName)
        } catch (ex: Exception) {
            TunnelRuntime.orchestrator.log("Warning: addDisallowedApplication failed: ${ex.message}")
        }

        return builder
    }

    private fun buildHevConfigYaml(socksPort: Int, useMapDns: Boolean, forwardIpv6: Boolean): String = buildString {
        appendLine("tunnel:")
        appendLine("  mtu: 1400")
        appendLine("  ipv4: 198.18.0.1")
        if (forwardIpv6) {
            appendLine("  ipv6: 'fdfe:dcba:9876::1'")
        }
        appendLine("socks5:")
        appendLine("  port: $socksPort")
        appendLine("  address: 127.0.0.1")
        appendLine("  udp: 'udp'")
        if (useMapDns) {
            appendLine("mapdns:")
            appendLine("  address: 198.18.0.2")
            appendLine("  port: 53")
            appendLine("  network: 100.64.0.0")
            appendLine("  netmask: 255.192.0.0")
            appendLine("  cache-size: 10000")
        }
        appendLine("misc:")
        appendLine("  task-stack-size: 81920")
        appendLine("  log-level: warn")
    }

    private fun addPublicIpv4Routes(builder: Builder) {
        val excluded = listOf(
            cidrRange("10.0.0.0", 8),
            cidrRange("127.0.0.0", 8),
            cidrRange("169.254.0.0", 16),
            cidrRange("172.16.0.0", 12),
            cidrRange("192.168.0.0", 16),
            cidrRange("224.0.0.0", 3)
        ).sortedBy { it.first }

        var cursor = 0L
        val maxIp = 0xFFFFFFFFL
        for ((exStart, exEnd) in excluded) {
            if (cursor < exStart) {
                emitCidrs(builder, cursor, exStart - 1L)
            }
            if (exEnd >= cursor) cursor = exEnd + 1L
        }
        if (cursor <= maxIp) {
            emitCidrs(builder, cursor, maxIp)
        }
    }

    private fun cidrRange(ip: String, prefix: Int): Pair<Long, Long> {
        val parts = ip.split('.').map { it.toLong() }
        val base = (parts[0] shl 24) or (parts[1] shl 16) or (parts[2] shl 8) or parts[3]
        val hostBits = 32 - prefix
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl hostBits) and 0xFFFFFFFFL
        val start = base and mask
        val end = start or ((1L shl hostBits) - 1L)
        return start to end
    }

    private fun emitCidrs(builder: Builder, startIp: Long, endIp: Long) {
        var cur = startIp
        while (cur <= endIp) {
            var maxSize = 32
            while (maxSize > 0) {
                val mask = 1L shl (maxSize - 1)
                if ((cur and (mask - 1L)) != 0L || cur + mask - 1L > endIp) {
                    maxSize--
                } else {
                    break
                }
            }
            val prefixLen = 32 - maxSize
            val ipStr = "${(cur shr 24) and 0xFF}.${(cur shr 16) and 0xFF}.${(cur shr 8) and 0xFF}.${cur and 0xFF}"
            builder.addRoute(ipStr, prefixLen)
            cur += (1L shl maxSize)
        }
    }

    private fun registerNetworkMonitor() {
        if (networkCallback != null) return
        try {
            val cm = getSystemService(ConnectivityManager::class.java) ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()

            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    try {
                        setUnderlyingNetworks(arrayOf(network))
                    } catch (_: Exception) {
                    }
                }

                override fun onLost(network: Network) {
                    try {
                        val active = cm.activeNetwork
                        setUnderlyingNetworks(if (active != null) arrayOf(active) else null)
                    } catch (_: Exception) {
                    }
                }
            }
            cm.registerNetworkCallback(request, cb)
            networkCallback = cb
        } catch (_: Exception) {
        }
    }

    private fun unregisterNetworkMonitor() {
        val cb = networkCallback ?: return
        networkCallback = null
        try {
            getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    private fun stopTunOnly() {
        try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        } catch (_: Throwable) {
        }
        try {
            tunInterface?.close()
        } catch (_: Exception) {
        }
        tunInterface = null
    }

    private fun stopVpnAndService() {
        TunnelRuntime.orchestrator.cancelOngoingProbes()
        connectJob?.cancel()
        connectJob = null
        serviceScope.launch {
            stateMutex.withLock {
                cleanupAndStopInternal()
            }
        }
    }

    private suspend fun cleanupAndStopInternal() = withContext(NonCancellable) {
        unregisterNetworkMonitor()
        TunnelRuntime.clearConnectedTimestamp()
        TunnelRuntime.statsMonitor.stop()
        stopTunOnly()
        TunnelRuntime.orchestrator.stopAll()
        Q99TileService.requestUpdate(this@Q99VpnService)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun shouldStayConnected(): Boolean =
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(KEY_SHOULD_STAY_CONNECTED, false)

    private fun setShouldStayConnected(value: Boolean) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOULD_STAY_CONNECTED, value)
            .apply()
    }

    private fun isValidIpv4(ip: String): Boolean {
        val parts = ip.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            val n = part.toIntOrNull() ?: return false
            n in 0..255 && part == n.toString()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Q99 VPN Tunnel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active Q99 tunnel status"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(status: String, profile: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(status, profile))
    }

    private fun buildNotification(status: String, profile: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, Q99VpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_q99)
            .setContentTitle("Q99 — $status")
            .setContentText(profile)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Disconnect", stopIntent)
            .build()
    }

    companion object {
        private const val PREFS_NAME = "q99_vpn_prefs"
        private const val KEY_SHOULD_STAY_CONNECTED = "should_stay_connected"
        private const val CHANNEL_ID = "q99_vpn_channel"
        private const val NOTIFICATION_ID = 9901
        const val ACTION_START = "com.q99.tunnel.ACTION_START"
        const val ACTION_STOP = "com.q99.tunnel.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, Q99VpnService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, Q99VpnService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
