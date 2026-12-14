package com.q99.tunnel.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.q99.tunnel.models.ConnectionProgress
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TrafficStats
import com.q99.tunnel.models.TunnelMode
import com.q99.tunnel.ui.components.Q99Button
import com.q99.tunnel.ui.components.Q99Card
import com.q99.tunnel.ui.theme.Q99Theme
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun HomeScreen(
    settings: Q99Settings,
    state: ConnectionState,
    progress: ConnectionProgress,
    stats: TrafficStats,
    exitAddress: String?,
    errorMessage: String?,
    connectedSinceMs: Long?,
    pausedElapsedMs: Long?,
    activeTunName: String,
    onToggleConnect: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenLogs: () -> Unit,
    onDismissError: () -> Unit
) {
    val c = Q99Theme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(state, connectedSinceMs) {
        if (state == ConnectionState.Connected && connectedSinceMs != null) {
            nowMs = System.currentTimeMillis()
            while (state == ConnectionState.Connected) {
                nowMs = System.currentTimeMillis()
                delay(1000)
            }
        }
    }

    val ringColor = when (state) {
        ConnectionState.Disconnected -> c.accent
        ConnectionState.Connecting -> c.warning
        ConnectionState.Paused -> c.warning
        ConnectionState.Reconnecting -> c.reconnecting
        ConnectionState.Connected -> c.connectedProgress
    }

    val guardLabel = when {
        settings.preConnectKillSwitch && settings.enableDnsLeakGuard -> "Guard: Strict"
        settings.enableDnsLeakGuard -> "Guard: ON"
        else -> "Guard: OFF"
    }

    val proxyPort = Q99Settings.sanitizePort(settings.localProxyPort, 9940)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Profile & Mode Summary Card
        Q99Card(padding = 14.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ACTIVE PROFILE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (settings.tunnelMode == TunnelMode.ProxyOnly) {
                    StatusChip(
                        text = "SOCKS/HTTP :$proxyPort",
                        onClick = {
                            val addr = "127.0.0.1:$proxyPort"
                            clipboard.setText(AnnotatedString(addr))
                            Toast.makeText(context, "Copied: $addr", Toast.LENGTH_SHORT).show()
                        }
                    )
                    if (settings.proxyAllowLan) {
                        Spacer(Modifier.width(6.dp))
                        StatusChip("LAN")
                    }
                } else {
                    StatusChip("TUN: $activeTunName")
                    Spacer(Modifier.width(6.dp))
                    StatusChip(guardLabel)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = settings.getActiveProfileTitle(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (settings.upstreamProxy.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Upstream: ${settings.getNormalizedUpstream()}",
                    fontSize = 10.5.sp,
                    color = c.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Center Connection Ring + Pause/Resume + Progress + Timer + Exit IP
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(186.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(182.dp)) {
                    val strokePx = 4.5.dp.toPx()
                    drawCircle(
                        color = c.track,
                        style = Stroke(width = strokePx)
                    )
                    if (progress.percent > 0) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (progress.percent.coerceIn(0, 100) * 3.6f),
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }

                val circleBg = when (state) {
                    ConnectionState.Disconnected -> c.surface
                    ConnectionState.Connecting -> c.warningSoft
                    ConnectionState.Paused -> c.warningSoft
                    ConnectionState.Reconnecting -> c.reconnectingSoft
                    ConnectionState.Connected -> c.connectedButtonBg
                }
                val circleBorder = when (state) {
                    ConnectionState.Disconnected -> c.border
                    ConnectionState.Connecting -> c.warning
                    ConnectionState.Paused -> c.warning
                    ConnectionState.Reconnecting -> c.reconnecting
                    ConnectionState.Connected -> c.connectedProgress
                }
                val mainLabel = when (state) {
                    ConnectionState.Disconnected -> "CONNECT"
                    ConnectionState.Connecting -> "CANCEL"
                    ConnectionState.Paused -> "RESUME"
                    ConnectionState.Reconnecting -> "CANCEL"
                    ConnectionState.Connected -> "ON"
                }
                val subLabel = when (state) {
                    ConnectionState.Disconnected -> if (settings.tunnelMode == TunnelMode.ProxyOnly) {
                        "Tap to start proxy"
                    } else {
                        "Tap to start"
                    }
                    ConnectionState.Connecting -> "Connecting..."
                    ConnectionState.Paused -> "IP Preserved · Tap"
                    ConnectionState.Reconnecting -> "Reconnecting..."
                    ConnectionState.Connected -> "Tap to disconnect"
                }
                val mainColor = when (state) {
                    ConnectionState.Disconnected -> c.textPrimary
                    ConnectionState.Connecting -> c.warning
                    ConnectionState.Paused -> c.warning
                    ConnectionState.Reconnecting -> c.reconnecting
                    ConnectionState.Connected -> c.connectedButtonFg
                }
                val subColor = if (state == ConnectionState.Connected) c.connectedButtonSubFg else c.textSecondary

                Box(
                    modifier = Modifier
                        .size(158.dp)
                        .clip(CircleShape)
                        .background(circleBg)
                        .border(1.dp, circleBorder, CircleShape)
                        .clickable {
                            if (state == ConnectionState.Paused) onResume() else onToggleConnect()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = mainLabel,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = mainColor
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subLabel,
                            fontSize = 11.sp,
                            color = subColor
                        )
                    }
                }
            }

            if (state == ConnectionState.Connected || state == ConnectionState.Paused) {
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state == ConnectionState.Connected) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(c.surfaceAlt)
                                .border(1.dp, c.border, RoundedCornerShape(20.dp))
                                .clickable(onClick = onPause)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Pause (Keep IP)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textPrimary
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(c.dangerSoft)
                                .border(1.dp, c.danger, RoundedCornerShape(20.dp))
                                .clickable(onClick = onDisconnect)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Disconnect",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.danger
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier.width(250.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LinearProgressIndicator(
                    progress = { progress.percent.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = ringColor,
                    trackColor = c.track
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = progress.stage,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val elapsedMs: Long? = when {
                    state == ConnectionState.Connected && connectedSinceMs != null ->
                        (nowMs - connectedSinceMs).coerceAtLeast(0L)
                    state == ConnectionState.Paused && pausedElapsedMs != null ->
                        pausedElapsedMs.coerceAtLeast(0L)
                    else -> null
                }

                if (elapsedMs != null) {
                    val elapsedSec = elapsedMs / 1000L
                    val h = elapsedSec / 3600
                    val m = (elapsedSec % 3600) / 60
                    val s = elapsedSec % 60
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d:%02d", h, m, s) +
                            if (state == ConnectionState.Paused) "  (PAUSED)" else "",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state == ConnectionState.Paused) c.warning else c.textPrimary
                    )
                }
            }

            if ((state == ConnectionState.Connected || state == ConnectionState.Paused) && !exitAddress.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                        .clickable {
                            val cleanIp = exitAddress.substringBefore(" ·").trim()
                            clipboard.setText(AnnotatedString(cleanIp))
                            Toast.makeText(context, "Copied: $cleanIp", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = exitAddress,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                }
            }
        }

        // Error Alert Banner
        if (!errorMessage.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.dangerSoft)
                    .border(1.dp, c.danger, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Connection Failed", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.danger)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = errorMessage,
                        fontSize = 11.sp,
                        color = c.textPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Q99Button("Logs", onClick = onOpenLogs)
                    Q99Button("Dismiss", onClick = onDismissError)
                }
            }
        }

        // Bottom Bento Telemetry Cards (Equal Height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Q99Card(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                padding = 11.dp,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("SPEED", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "↓ ${TrafficStats.formatSpeed(stats.downloadBytesPerSec)}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "↑ ${TrafficStats.formatSpeed(stats.uploadBytesPerSec)}",
                        fontSize = 10.5.sp,
                        color = c.textSecondary,
                        maxLines = 1
                    )
                }
            }

            Q99Card(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                padding = 11.dp,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("DATA USED", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        TrafficStats.formatBytes(stats.totalReceivedBytes + stats.totalSentBytes),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                }
            }

            Q99Card(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                padding = 11.dp,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("PING", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stats.pingMs?.let { "$it ms" } ?: "-- ms",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, onClick: (() -> Unit)? = null) {
    val c = Q99Theme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.surfaceAlt)
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.textSecondary
        )
    }
}
