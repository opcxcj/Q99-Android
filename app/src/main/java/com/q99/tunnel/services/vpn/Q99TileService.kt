package com.q99.tunnel.services.vpn

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.q99.tunnel.MainActivity
import com.q99.tunnel.models.ConnectionState

class Q99TileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        TunnelRuntime.ensureInit(this)
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        TunnelRuntime.ensureInit(this)

        val state = TunnelRuntime.orchestrator.state.value
        if (state == ConnectionState.Disconnected) {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                openAppForConsent()
            } else {
                Q99VpnService.start(this)
                updateTileState(ConnectionState.Connecting)
            }
        } else {
            Q99VpnService.stop(this)
            updateTileState(ConnectionState.Disconnected)
        }
    }

    private fun openAppForConsent() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_AUTO_CONNECT, true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                99,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTileState(overrideState: ConnectionState? = null) {
        val tile = qsTile ?: return
        val state = overrideState ?: TunnelRuntime.orchestrator.state.value
        val cfg = TunnelRuntime.settingsStore.load()

        tile.label = "Q99"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (state) {
                ConnectionState.Connected -> cfg.getActiveProfileTitle()
                ConnectionState.Connecting -> "Connecting..."
                ConnectionState.Reconnecting -> "Reconnecting..."
                ConnectionState.Disconnected -> "Off"
            }
        }
        tile.state = when (state) {
            ConnectionState.Connected,
            ConnectionState.Connecting,
            ConnectionState.Reconnecting -> Tile.STATE_ACTIVE
            ConnectionState.Disconnected -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    companion object {
        fun requestUpdate(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, Q99TileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }
}
