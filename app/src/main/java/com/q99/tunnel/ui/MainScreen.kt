package com.q99.tunnel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.q99.tunnel.BuildConfig
import com.q99.tunnel.models.AppThemePreset
import com.q99.tunnel.ui.components.Q99LogoMark
import com.q99.tunnel.ui.screens.HomeScreen
import com.q99.tunnel.ui.screens.SettingsScreen
import com.q99.tunnel.ui.theme.Q99Theme
import com.q99.tunnel.ui.theme.TexturedThemeBackground

@Composable
fun MainScreen(vm: TunnelViewModel) {
    val c = Q99Theme.colors
    val settings by vm.settings.collectAsState()
    val state by vm.connectionState.collectAsState()
    val progress by vm.progress.collectAsState()
    val stats by vm.stats.collectAsState()
    val exitIp by vm.exitAddress.collectAsState()
    val errorMsg by vm.errorMessage.collectAsState()
    val logs by vm.logs.collectAsState()
    val connectedSince by vm.connectedSinceMs.collectAsState()
    val pausedElapsed by vm.pausedElapsedMs.collectAsState()
    val activeTun by vm.activeTunName.collectAsState()

    var isHomeTab by remember { mutableStateOf(true) }
    var scrollToLogsTrigger by remember { mutableIntStateOf(0) }
    val settingsScroll = rememberScrollState()

    TexturedThemeBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header: Q Logo + Version + Quick Dark/Light Theme Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accent, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Q99LogoMark(modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Q99",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(c.surfaceAlt)
                        .border(1.dp, c.border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary
                    )
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceAlt)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .clickable {
                            vm.updateSettings { cur ->
                                if (cur.themePreset.isDark) {
                                    val nextLight = cur.lastLightTheme.takeIf { !it.isDark }
                                        ?: AppThemePreset.ClassicLight
                                    cur.copy(themePreset = nextLight, lastDarkTheme = cur.themePreset)
                                } else {
                                    val nextDark = cur.lastDarkTheme.takeIf { it.isDark }
                                        ?: AppThemePreset.ClassicDark
                                    cur.copy(themePreset = nextDark, lastLightTheme = cur.themePreset)
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (c.isDark) "☀" else "☾",
                        fontSize = 12.sp,
                        color = c.textPrimary
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (c.isDark) "Light" else "Dark",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.textPrimary
                    )
                }
            }

            // Segmented Top Navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(3.dp)
            ) {
                SegmentTab(
                    title = "Tunnel",
                    selected = isHomeTab,
                    modifier = Modifier.weight(1f),
                    onClick = { isHomeTab = true }
                )
                SegmentTab(
                    title = "Settings",
                    selected = !isHomeTab,
                    modifier = Modifier.weight(1f),
                    onClick = { isHomeTab = false }
                )
            }

            // Body
            Box(modifier = Modifier.weight(1f)) {
                if (isHomeTab) {
                    HomeScreen(
                        settings = settings,
                        state = state,
                        progress = progress,
                        stats = stats,
                        exitAddress = exitIp,
                        errorMessage = errorMsg,
                        connectedSinceMs = connectedSince,
                        pausedElapsedMs = pausedElapsed,
                        activeTunName = activeTun,
                        onToggleConnect = { vm.toggleConnection() },
                        onPause = { vm.pauseConnection() },
                        onResume = { vm.resumeConnection() },
                        onDisconnect = { vm.disconnect() },
                        onOpenLogs = {
                            isHomeTab = false
                            scrollToLogsTrigger++
                        },
                        onDismissError = { vm.dismissError() }
                    )
                } else {
                    SettingsScreen(
                        settings = settings,
                        state = state,
                        logs = logs,
                        scrollState = settingsScroll,
                        scrollToLogsTrigger = scrollToLogsTrigger,
                        onUpdate = { vm.updateSettings(it) },
                        onClearAetherCache = { vm.clearAetherCache() },
                        onResetTorCache = { vm.resetTorCache() },
                        onClearLogs = { vm.clearLogs() }
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentTab(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = Q99Theme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) c.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) c.accent else c.textSecondary
        )
    }
}
