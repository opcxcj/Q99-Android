package com.q99.tunnel.services.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.InetAddress

class Q99VpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private var connectJob: Job? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        TunnelRuntime.ensureInit(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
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
                try {
                    val socksPort = TunnelRuntime.orchestrator.startCoresAndVerify(cfg)
                    startTunBridge(cfg, socksPort)
                    registerNetworkMonitor()
                    TunnelRuntime.setConnectedNow()
                    TunnelRuntime.orchestrator.markTunActive(
                        onReconnecting = {
                            updateNotification("Reconnecting...", cfg.getActiveProfileTitle())
                            Q99TileService.requestUpdate(this@Q99VpnService)
                        },
                        onUnexpectedDrop = { reconnectCfg ->
                            stateMutex.withLock {
                                onTunnelReconnected(reconnectCfg)
                            }
                        }
                    )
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

    private suspend fun onTunnelReconnected(reconnectCfg: Q99Settings) {
        stopTunOnly()
        val port = TunnelRuntime.orchestrator.activeSocksPort
        startTunBridge(reconnectCfg, port)
        TunnelRuntime.orchestrator.markTunActive(
            onReconnecting = {
                updateNotification("Reconnecting...", reconnectCfg.getActiveProfileTitle())
                Q99TileService.requestUpdate(this@Q99VpnService)
            },
            onUnexpectedDrop = { nextCfg ->
                stateMutex.withLock {
                    onTunnelReconnected(nextCfg)
                }
            }
        )
        TunnelRuntime.statsMonitor.start(port)
        updateNotification("Connected", reconnectCfg.getActiveProfileTitle())
        Q99TileService.requestUpdate(this@Q99VpnService)
    }

    private fun startTunBridge(cfg: Q99Settings, socksPort: Int) {
        stopTunOnly()

        val isTorExit = cfg.mode == CoreMode.TorOnly || cfg.mode == CoreMode.WarpThenTor
        val useMapDns = cfg.enableDnsLeakGuard || isTorExit
        val fallbackDns = cfg.tunnelDns.split(',').firstOrNull()?.trim()
            ?.takeIf { isValidIpv4(it) } ?: "1.1.1.1"

        val builder = Builder()
            .setSession("Q99")
            .setMtu(1400)
            .addAddress("198.18.0.1", 24)
            .addDnsServer(if (useMapDns) "198.18.0.2" else fallbackDns)

        if (cfg.bypassLan) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                builder.addRoute("0.0.0.0", 0)
                applyLanBypassApi33(builder)
            } else {
                PUBLIC_IPV4_ROUTES_WITHOUT_LAN.forEach { (ip, prefix) ->
                    builder.addRoute(ip, prefix)
                }
            }
        } else {
            builder.addRoute("0.0.0.0", 0)
        }

        // IPv6 همیشه داخل TUN هدایت می‌شود تا هیچ‌وقت به ISP نشت نکند:
        // اگر blockIpv6Traffic روشن باشد داخل hev-tunnel بلاک می‌شود؛ اگر خاموش باشد از تونل رد می‌شود.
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

        val pfd = builder.establish()
            ?: throw IllegalStateException("Android refused to establish VPN TUN interface.")
        tunInterface = pfd

        val hevConfigFile = File(TunnelRuntime.paths.runtimeDir, "hev-tunnel.yml")
        hevConfigFile.writeText(buildHevConfigYaml(socksPort, useMapDns, tunnelIpv6 = !cfg.blockIpv6Traffic))

        val started = TProxyService.TProxyStartService(hevConfigFile.absolutePath, pfd.fd)
        if (!started) {
            throw IllegalStateException("Failed to start hev-socks5-tunnel native bridge.")
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun applyLanBypassApi33(builder: Builder) {
        val lanPrefixes = listOf(
            "10.0.0.0" to 8,
            "169.254.0.0" to 16,
            "172.16.0.0" to 12,
            "192.168.0.0" to 16,
            "224.0.0.0" to 4
        )
        lanPrefixes.forEach { (ip, prefix) ->
            builder.excludeRoute(IpPrefix(InetAddress.getByName(ip), prefix))
        }
    }

    private fun buildHevConfigYaml(socksPort: Int, useMapDns: Boolean, tunnelIpv6: Boolean): String = buildString {
        appendLine("tunnel:")
        appendLine("  mtu: 1400")
        appendLine("  ipv4: 198.18.0.1")
        if (tunnelIpv6) {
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

    private suspend fun cleanupAndStopInternal() {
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
        return try {
            val addr = InetAddress.getByName(ip)
            addr.address.size == 4 && ip.count { it == '.' } == 3
        } catch (_: Exception) {
            false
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

        private val PUBLIC_IPV4_ROUTES_WITHOUT_LAN = listOf(
            "0.0.0.0" to 5,
            "8.0.0.0" to 7,
            "11.0.0.0" to 8,
            "12.0.0.0" to 6,
            "16.0.0.0" to 4,
            "32.0.0.0" to 3,
            "64.0.0.0" to 2,
            "128.0.0.0" to 3,
            "160.0.0.0" to 5,
            "168.0.0.0" to 8,
            "169.0.0.0" to 9,
            "169.128.0.0" to 10,
            "169.192.0.0" to 11,
            "169.224.0.0" to 12,
            "169.240.0.0" to 13,
            "169.248.0.0" to 14,
            "169.252.0.0" to 15,
            "169.255.0.0" to 16,
            "170.0.0.0" to 7,
            "172.0.0.0" to 12,
            "172.32.0.0" to 11,
            "172.64.0.0" to 10,
            "172.128.0.0" to 9,
            "173.0.0.0" to 8,
            "174.0.0.0" to 7,
            "176.0.0.0" to 4,
            "192.0.0.0" to 9,
            "192.128.0.0" to 11,
            "192.160.0.0" to 13,
            "192.169.0.0" to 16,
            "192.170.0.0" to 15,
            "192.172.0.0" to 14,
            "192.176.0.0" to 12,
            "192.192.0.0" to 10,
            "193.0.0.0" to 8,
            "194.0.0.0" to 7,
            "196.0.0.0" to 6,
            "200.0.0.0" to 5,
            "208.0.0.0" to 4
        )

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
