package com.q99.tunnel.services.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.q99.tunnel.MainActivity
import com.q99.tunnel.R
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TunnelMode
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

class Q99ProxyService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private var connectJob: Job? = null

    @Volatile private var userStopRequested = false
    @Volatile private var isPaused = false
    @Volatile private var sessionCfg: Q99Settings? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TunnelRuntime.ensureInit(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                userStopRequested = true
                isPaused = false
                stopProxyAndService()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                handlePause()
                return START_STICKY
            }
            ACTION_RESUME -> {
                handleResume()
                return START_STICKY
            }
            ACTION_START -> {
                userStopRequested = false
                isPaused = false
                val cfg = TunnelRuntime.settingsStore.load()
                sessionCfg = cfg
                TunnelRuntime.setActiveTunnelMode(TunnelMode.ProxyOnly)
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Connecting...", cfg.getActiveProfileTitle(), isPaused = false)
                )
                Q99TileService.requestUpdate(this)
                startProxy(cfg)
                return START_STICKY
            }
        }
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        TunnelRuntime.proxyBridge.stop()
        TunnelRuntime.statsMonitor.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startProxy(cfg: Q99Settings) {
        connectJob?.cancel()
        TunnelRuntime.setError(null)
        connectJob = serviceScope.launch {
            stateMutex.withLock {
                if (userStopRequested) {
                    cleanupAndStopInternal()
                    return@withLock
                }
                try {
                    val socksPort = TunnelRuntime.orchestrator.startCoresAndVerify(cfg)
                    if (userStopRequested) {
                        cleanupAndStopInternal()
                        return@withLock
                    }
                    isPaused = false
                    val bindHost = cfg.getProxyBindAddress()
                    val listenPort = Q99Settings.sanitizePort(cfg.localProxyPort, 9940)
                    TunnelRuntime.proxyBridge.start(bindHost, listenPort, socksPort) { msg ->
                        TunnelRuntime.orchestrator.log(msg)
                    }
                    TunnelRuntime.setConnectedNow()
                    activateWatchdogFor(cfg, bindHost, listenPort)
                    TunnelRuntime.statsMonitor.start(socksPort, isProxyMode = true)
                    updateNotification(
                        "Proxy Active ($bindHost:$listenPort)",
                        cfg.getActiveProfileTitle(),
                        isPaused = false
                    )
                    Q99TileService.requestUpdate(this@Q99ProxyService)
                } catch (_: CancellationException) {
                    cleanupAndStopInternal()
                } catch (ex: Throwable) {
                    TunnelRuntime.orchestrator.log("Proxy start failed: ${ex.message}")
                    TunnelRuntime.setError(ex.message ?: "Failed to start local proxy.")
                    cleanupAndStopInternal()
                }
            }
        }
    }

    private fun handlePause() {
        if (TunnelRuntime.orchestrator.state.value != ConnectionState.Connected) return
        serviceScope.launch {
            stateMutex.withLock {
                if (userStopRequested || isPaused) return@withLock
                if (TunnelRuntime.orchestrator.state.value != ConnectionState.Connected) return@withLock

                isPaused = true
                val cfg = sessionCfg ?: TunnelRuntime.settingsStore.load()
                TunnelRuntime.pauseTimer()
                TunnelRuntime.statsMonitor.pauseByUser()
                TunnelRuntime.proxyBridge.stop()
                TunnelRuntime.orchestrator.setPaused()
                updateNotification(
                    "Paused",
                    "${cfg.getActiveProfileTitle()} · Session preserved",
                    isPaused = true
                )
                Q99TileService.requestUpdate(this@Q99ProxyService)
            }
        }
    }

    private fun handleResume() {
        serviceScope.launch {
            stateMutex.withLock {
                if (userStopRequested || !isPaused) return@withLock
                val cfg = sessionCfg ?: TunnelRuntime.settingsStore.load()
                val bindHost = cfg.getProxyBindAddress()
                val listenPort = Q99Settings.sanitizePort(cfg.localProxyPort, 9940)

                if (TunnelRuntime.orchestrator.areCoresAlive(cfg)) {
                    try {
                        isPaused = false
                        val corePort = TunnelRuntime.orchestrator.activeSocksPort
                        TunnelRuntime.proxyBridge.start(bindHost, listenPort, corePort) { msg ->
                            TunnelRuntime.orchestrator.log(msg)
                        }
                        TunnelRuntime.resumeTimer()
                        TunnelRuntime.orchestrator.setResumed("Proxy Active · $bindHost:$listenPort")
                        TunnelRuntime.statsMonitor.resumeAfterPause(corePort, isProxyMode = true)
                        updateNotification(
                            "Proxy Active ($bindHost:$listenPort)",
                            cfg.getActiveProfileTitle(),
                            isPaused = false
                        )
                        Q99TileService.requestUpdate(this@Q99ProxyService)
                    } catch (ex: Throwable) {
                        TunnelRuntime.orchestrator.log("Fast proxy resume failed (${ex.message}), reconnecting...")
                        isPaused = false
                        launchFullReconnect(cfg)
                    }
                } else {
                    TunnelRuntime.orchestrator.log("Cores exited while paused, reconnecting...")
                    isPaused = false
                    launchFullReconnect(cfg)
                }
            }
        }
    }

    private fun launchFullReconnect(cfg: Q99Settings) {
        updateNotification("Connecting...", cfg.getActiveProfileTitle(), isPaused = false)
        Q99TileService.requestUpdate(this)
        serviceScope.launch { startProxy(cfg) }
    }

    private fun activateWatchdogFor(cfg: Q99Settings, bindHost: String, listenPort: Int) {
        TunnelRuntime.orchestrator.markTunActive(
            stageText = "Proxy Active · $bindHost:$listenPort",
            logMessage = "Q99 SOCKS5/HTTP proxy ready on $bindHost:$listenPort.",
            onReconnecting = {
                TunnelRuntime.statsMonitor.pauseForReconnect()
                updateNotification("Reconnecting...", cfg.getActiveProfileTitle(), isPaused = false)
                Q99TileService.requestUpdate(this@Q99ProxyService)
            },
            onUnexpectedDrop = { reconnectCfg ->
                stateMutex.withLock {
                    if (!userStopRequested) {
                        onProxyReconnected(reconnectCfg)
                    }
                }
            },
            onReconnectFailed = { reason ->
                serviceScope.launch {
                    stateMutex.withLock {
                        isPaused = false
                        if (!userStopRequested) {
                            TunnelRuntime.setError(reason)
                        }
                        cleanupAndStopInternal()
                    }
                }
            }
        )
    }

    private fun onProxyReconnected(reconnectCfg: Q99Settings) {
        val corePort = TunnelRuntime.orchestrator.activeSocksPort
        val bindHost = reconnectCfg.getProxyBindAddress()
        val listenPort = Q99Settings.sanitizePort(reconnectCfg.localProxyPort, 9940)

        if (isPaused) {
            activateWatchdogFor(reconnectCfg, bindHost, listenPort)
            TunnelRuntime.orchestrator.setPaused()
            updateNotification(
                "Paused",
                "${reconnectCfg.getActiveProfileTitle()} · Session preserved",
                isPaused = true
            )
            Q99TileService.requestUpdate(this@Q99ProxyService)
            return
        }

        TunnelRuntime.proxyBridge.start(bindHost, listenPort, corePort) { msg ->
            TunnelRuntime.orchestrator.log(msg)
        }
        activateWatchdogFor(reconnectCfg, bindHost, listenPort)
        TunnelRuntime.statsMonitor.resumeAfterReconnect(corePort, isProxyMode = true)
        updateNotification(
            "Proxy Active ($bindHost:$listenPort)",
            reconnectCfg.getActiveProfileTitle(),
            isPaused = false
        )
        Q99TileService.requestUpdate(this@Q99ProxyService)
    }

    private fun stopProxyAndService() {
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
        isPaused = false
        sessionCfg = null
        TunnelRuntime.clearConnectedTimestamp()
        TunnelRuntime.statsMonitor.stop()
        TunnelRuntime.proxyBridge.stop()
        TunnelRuntime.orchestrator.stopAll()
        TunnelRuntime.setActiveTunnelMode(null)
        Q99TileService.requestUpdate(this@Q99ProxyService)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Q99 Proxy Server",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active Q99 local SOCKS5/HTTP proxy status"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(status: String, profile: String, isPaused: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(status, profile, isPaused))
    }

    private fun buildNotification(status: String, profile: String, isPaused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, Q99ProxyService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_q99)
            .setContentTitle("Q99 — $status")
            .setContentText(profile)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)

        if (isPaused) {
            val resumeIntent = PendingIntent.getService(
                this,
                12,
                Intent(this, Q99ProxyService::class.java).apply { action = ACTION_RESUME },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Resume", resumeIntent)
        } else if (status.startsWith("Proxy Active")) {
            val pauseIntent = PendingIntent.getService(
                this,
                13,
                Intent(this, Q99ProxyService::class.java).apply { action = ACTION_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Pause", pauseIntent)
        }

        builder.addAction(0, "Disconnect", stopIntent)
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "q99_proxy_channel"
        private const val NOTIFICATION_ID = 9902
        const val ACTION_START = "com.q99.tunnel.PROXY_ACTION_START"
        const val ACTION_STOP = "com.q99.tunnel.PROXY_ACTION_STOP"
        const val ACTION_PAUSE = "com.q99.tunnel.PROXY_ACTION_PAUSE"
        const val ACTION_RESUME = "com.q99.tunnel.PROXY_ACTION_RESUME"

        fun start(context: Context) {
            val intent = Intent(context, Q99ProxyService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, Q99ProxyService::class.java).apply { action = ACTION_PAUSE }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, Q99ProxyService::class.java).apply { action = ACTION_RESUME }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, Q99ProxyService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
