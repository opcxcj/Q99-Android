package com.q99.tunnel.services.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.q99.tunnel.MainActivity
import com.q99.tunnel.R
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

class Q99VpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private var connectJob: Job? = null
    private var tunInterface: ParcelFileDescriptor? = null

    override fun onCreate() {
        super.onCreate()
        TunnelRuntime.ensureInit(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopVpnAndService()
            return START_NOT_STICKY
        }

        if (action == ACTION_START || action == null || action == SERVICE_INTERFACE) {
            val cfg = TunnelRuntime.settingsStore.load()
            startForeground(NOTIFICATION_ID, buildNotification("Connecting...", cfg.getActiveProfileTitle()))
            Q99TileService.requestUpdate(this)
            startVpn(cfg)
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        TunnelRuntime.orchestrator.log("VPN permission revoked by system.")
        stopVpnAndService()
        super.onRevoke()
    }

    override fun onDestroy() {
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
                    TunnelRuntime.setConnectedNow()
                    TunnelRuntime.orchestrator.markTunActive(::onTunnelReconnected)
                    TunnelRuntime.statsMonitor.start(socksPort)
                    updateNotification("Connected", cfg.getActiveProfileTitle())
                    Q99TileService.requestUpdate(this@Q99VpnService)
                } catch (_: CancellationException) {
                    cleanupAndStopInternal()
                } catch (ex: Throwable) {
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
        TunnelRuntime.orchestrator.markTunActive(::onTunnelReconnected)
        TunnelRuntime.statsMonitor.start(port)
        updateNotification("Connected", reconnectCfg.getActiveProfileTitle())
        Q99TileService.requestUpdate(this@Q99VpnService)
    }

    private fun startTunBridge(cfg: Q99Settings, socksPort: Int) {
        stopTunOnly()

        val builder = Builder()
            .setSession("Q99")
            .setMtu(1400)
            .addAddress("198.18.0.1", 24)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("198.18.0.2")

        if (cfg.blockIpv6Traffic) {
            builder.addAddress("fdfe:dcba:9876::1", 126)
            builder.addRoute("::", 0)
        }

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
        hevConfigFile.writeText(buildHevConfigYaml(socksPort))

        val started = TProxyService.TProxyStartService(hevConfigFile.absolutePath, pfd.fd)
        if (!started) {
            throw IllegalStateException("Failed to start hev-socks5-tunnel native bridge.")
        }
    }

    private fun buildHevConfigYaml(socksPort: Int): String = buildString {
        appendLine("tunnel:")
        appendLine("  mtu: 1400")
        appendLine("  ipv4: 198.18.0.1")
        appendLine("socks5:")
        appendLine("  port: $socksPort")
        appendLine("  address: 127.0.0.1")
        appendLine("  udp: 'udp'")
        appendLine("mapdns:")
        appendLine("  address: 198.18.0.2")
        appendLine("  port: 53")
        appendLine("  network: 100.64.0.0")
        appendLine("  netmask: 255.192.0.0")
        appendLine("  cache-size: 10000")
        appendLine("misc:")
        appendLine("  task-stack-size: 81920")
        appendLine("  log-level: warn")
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
        connectJob?.cancel()
        connectJob = null
        serviceScope.launch {
            stateMutex.withLock {
                cleanupAndStopInternal()
            }
        }
    }

    private suspend fun cleanupAndStopInternal() {
        TunnelRuntime.clearConnectedTimestamp()
        TunnelRuntime.statsMonitor.stop()
        stopTunOnly()
        TunnelRuntime.orchestrator.stopAll()
        Q99TileService.requestUpdate(this@Q99VpnService)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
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
