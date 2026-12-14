package com.q99.tunnel.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.q99.tunnel.BuildConfig
import com.q99.tunnel.models.AetherProtocol
import com.q99.tunnel.models.AppThemePreset
import com.q99.tunnel.models.ConnectionState
import com.q99.tunnel.models.CoreMode
import com.q99.tunnel.models.IpScanMode
import com.q99.tunnel.models.PsiphonMode
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TorBridgeType
import com.q99.tunnel.models.TunnelMode
import com.q99.tunnel.ui.components.Q99Button
import com.q99.tunnel.ui.components.Q99Card
import com.q99.tunnel.ui.components.Q99Dropdown
import com.q99.tunnel.ui.components.Q99Expander
import com.q99.tunnel.ui.components.Q99SwitchRow
import com.q99.tunnel.ui.components.Q99TextField
import com.q99.tunnel.ui.components.SectionHeader
import com.q99.tunnel.ui.theme.Q99Theme
import com.q99.tunnel.ui.theme.TexturedThemeBackground
import com.q99.tunnel.ui.theme.paletteFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

private data class CountryOption(val code: String, val label: String)
private data class InstalledAppEntry(val packageName: String, val label: String)

private val GoolNat64Countries = listOf(
    CountryOption("", "Auto (NL / GB / FI / US)"),
    CountryOption("NL", "NL — Netherlands"),
    CountryOption("GB", "GB — United Kingdom"),
    CountryOption("FI", "FI — Finland"),
    CountryOption("US", "US — United States"),
    CountryOption("off", "Off (Disable NAT64)")
)

private val PsiphonCountries = listOf(
    CountryOption("", "Auto (Best)"),
    CountryOption("DE", "DE — Germany"),
    CountryOption("US", "US — United States"),
    CountryOption("NL", "NL — Netherlands"),
    CountryOption("GB", "GB — United Kingdom"),
    CountryOption("CH", "CH — Switzerland"),
    CountryOption("SE", "SE — Sweden"),
    CountryOption("FI", "FI — Finland"),
    CountryOption("NO", "NO — Norway"),
    CountryOption("FR", "FR — France"),
    CountryOption("CA", "CA — Canada"),
    CountryOption("SG", "SG — Singapore"),
    CountryOption("JP", "JP — Japan"),
    CountryOption("AU", "AU — Australia"),
    CountryOption("AT", "AT — Austria"),
    CountryOption("TR", "TR — Turkey"),
    CountryOption("AE", "AE — UAE")
)

private val TorExitCountries = listOf(
    CountryOption("", "Auto (Any)"),
    CountryOption("DE", "DE — Germany"),
    CountryOption("NL", "NL — Netherlands"),
    CountryOption("CH", "CH — Switzerland"),
    CountryOption("SE", "SE — Sweden"),
    CountryOption("FI", "FI — Finland"),
    CountryOption("NO", "NO — Norway"),
    CountryOption("FR", "FR — France"),
    CountryOption("GB", "GB — United Kingdom"),
    CountryOption("US", "US — United States"),
    CountryOption("CA", "CA — Canada"),
    CountryOption("IS", "IS — Iceland"),
    CountryOption("JP", "JP — Japan"),
    CountryOption("SG", "SG — Singapore")
)

private val ScanModes = listOf("turbo", "balanced", "thorough", "stealth", "ironclad")
private val NoizeProfiles = listOf("auto", "firewall", "gfw", "light", "balanced", "aggressive", "off")
private val EchModes = listOf("off", "auto", "custom")
private val AlpsModes = listOf("", "new", "old")
private val PerfProfiles = listOf("low", "medium", "high")
private val LogLevels = listOf("error", "warn", "info", "debug")

@Composable
fun SettingsScreen(
    settings: Q99Settings,
    state: ConnectionState,
    logs: String,
    scrollState: ScrollState,
    scrollToLogsTrigger: Int,
    onUpdate: ((Q99Settings) -> Q99Settings) -> Unit,
    onClearAetherCache: () -> Int,
    onResetTorCache: () -> Boolean,
    onClearLogs: () -> Unit
) {
    val c = Q99Theme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val unlocked = state == ConnectionState.Disconnected

    var showBypassPicker by remember { mutableStateOf(false) }
    var ignoringBatteryOpt by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoringBatteryOpt = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
        }
    }

    LaunchedEffect(scrollToLogsTrigger) {
        if (scrollToLogsTrigger > 0) {
            delay(80)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    if (showBypassPicker) {
        BypassAppsPickerDialog(
            selectedPackages = settings.getBypassPackageList(),
            onSave = { updatedList ->
                onUpdate { it.copy(bypassPackages = updatedList.joinToString(", ")) }
                showBypassPicker = false
            },
            onDismiss = { showBypassPicker = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Appearance & Textured Themes (always unlocked)
        Column {
            SectionHeader("Theme & Atmosphere")
            Q99Card {
                Text(
                    text = "Select App Theme",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Applies full textured gradient, glass cards & accent across the entire app.",
                    fontSize = 11.sp,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(10.dp))

                val presets = AppThemePreset.entries
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { preset ->
                                ThemePreviewTile(
                                    preset = preset,
                                    selected = settings.themePreset == preset,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onUpdate { cur ->
                                            cur.copy(
                                                themePreset = preset,
                                                lastLightTheme = if (!preset.isDark) preset else cur.lastLightTheme,
                                                lastDarkTheme = if (preset.isDark) preset else cur.lastDarkTheme
                                            )
                                        }
                                    }
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Background & Keep Alive (always unlocked)
        Column {
            SectionHeader("Background & Lock-Screen Persistence")
            Q99Card {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Unrestricted Background Mode",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (ignoringBatteryOpt) {
                                "Allowed — VPN stays active when screen locks or app is closed."
                            } else {
                                "Recommended — prevents Android Doze from disconnecting VPN when locked."
                            },
                            fontSize = 11.sp,
                            color = c.textSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (ignoringBatteryOpt) c.successSoft else c.warningSoft)
                            .border(
                                1.dp,
                                if (ignoringBatteryOpt) c.success else c.warning,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (ignoringBatteryOpt) "Active ✓" else "Restricted",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ignoringBatteryOpt) c.success else c.warning
                        )
                    }
                }

                if (!ignoringBatteryOpt) {
                    Spacer(Modifier.height(10.dp))
                    Q99Button(
                        text = "Allow Unrestricted Background",
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { requestIgnoreBatteryOptimizations(context) }
                    )
                }
            }
        }

        // Lock Banner
        if (!unlocked) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.warningSoft)
                    .border(1.dp, c.warning, RoundedCornerShape(10.dp))
                    .padding(12.dp)
            ) {
                Text(
                    "Tunnel is active — disconnect to change core or security settings.",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.warning
                )
            }
        }

        // Core & Connection Settings (locked when connected/paused)
        Column(
            modifier = Modifier.alpha(if (unlocked) 1f else 0.58f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                SectionHeader("Connection & Tunnel Mode")
                Q99Card {
                    Q99Dropdown(
                        label = "Core Mode",
                        items = CoreMode.entries,
                        selectedItem = settings.mode,
                        itemLabel = { it.label },
                        enabled = unlocked,
                        onSelected = { mode -> onUpdate { it.copy(mode = mode) } }
                    )
                    Spacer(Modifier.height(10.dp))

                    Q99Dropdown(
                        label = "Tunnel Mode",
                        items = TunnelMode.entries,
                        selectedItem = settings.tunnelMode,
                        itemLabel = { it.label },
                        enabled = unlocked,
                        onSelected = { tm -> onUpdate { it.copy(tunnelMode = tm) } }
                    )

                    if (settings.tunnelMode == TunnelMode.ProxyOnly) {
                        Spacer(Modifier.height(10.dp))
                        val sanitizedPort = Q99Settings.sanitizePort(settings.localProxyPort, 9940)
                        val lanIp = remember(settings.proxyAllowLan) {
                            if (settings.proxyAllowLan) getDeviceLanIpv4() else null
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Q99IntField(
                                label = "Local Proxy Port (SOCKS5 & HTTP)",
                                value = sanitizedPort,
                                onValidInt = { n -> onUpdate { it.copy(localProxyPort = n.coerceIn(1024, 65535)) } },
                                enabled = unlocked,
                                modifier = Modifier.weight(1f)
                            )
                            Q99Button(
                                text = "Copy Address",
                                onClick = {
                                    val addr = "127.0.0.1:$sanitizedPort"
                                    clipboard.setText(AnnotatedString(addr))
                                    Toast.makeText(context, "Copied: $addr", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Q99SwitchRow(
                            label = "Allow LAN / Hotspot Share (0.0.0.0)",
                            checked = settings.proxyAllowLan,
                            enabled = unlocked,
                            onCheckedChange = { v -> onUpdate { it.copy(proxyAllowLan = v) } }
                        )
                        Text(
                            text = buildString {
                                append("Use 127.0.0.1:$sanitizedPort (SOCKS5 or HTTP) in another DNS/VPN app.")
                                if (lanIp != null) append(" LAN: $lanIp:$sanitizedPort")
                            },
                            fontSize = 10.5.sp,
                            color = c.textSecondary
                        )
                    }
                }
            }

            Column {
                SectionHeader("Upstream Proxy & Bypass Apps")
                Q99Card {
                    Q99TextField(
                        label = "Upstream Proxy (for Aether, Tor & Psiphon)",
                        value = settings.upstreamProxy,
                        onValueChange = { v -> onUpdate { it.copy(upstreamProxy = v) } },
                        enabled = unlocked
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Example: 127.0.0.1:1213, socks5://127.0.0.1:1213 or http://user:pass@host:port",
                        fontSize = 10.5.sp,
                        color = c.textSecondary
                    )

                    if (settings.tunnelMode == TunnelMode.Vpn) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = c.border, thickness = 1.dp)
                        Spacer(Modifier.height(10.dp))

                        val bypassList = settings.getBypassPackageList()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Bypass VPN Apps (${bypassList.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textPrimary
                                )
                                Text(
                                    text = if (bypassList.isEmpty()) {
                                        "Exclude your external DNS/proxy app from Q99Tun to prevent loops."
                                    } else {
                                        bypassList.joinToString(", ")
                                    },
                                    fontSize = 10.5.sp,
                                    color = c.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Q99Button(
                                text = "Choose Apps",
                                enabled = unlocked,
                                onClick = { showBypassPicker = true }
                            )
                        }

                        val normUpstream = settings.getNormalizedUpstream()
                        if ((normUpstream.contains("127.0.0.1") || normUpstream.contains("localhost", ignoreCase = true)) &&
                            bypassList.isEmpty()
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.warningSoft)
                                    .border(1.dp, c.warning, RoundedCornerShape(8.dp))
                                    .padding(9.dp)
                            ) {
                                Text(
                                    text = "Localhost upstream detected — tap 'Choose Apps' and select the app providing $normUpstream so it bypasses Q99Tun.",
                                    fontSize = 10.5.sp,
                                    color = c.warning
                                )
                            }
                        }
                    }
                }
            }

            Column {
                SectionHeader("Aether Core Settings")
                Q99Card {
                    Q99Dropdown(
                        label = "Transport Protocol",
                        items = AetherProtocol.entries,
                        selectedItem = settings.aetherProto,
                        itemLabel = { it.label },
                        enabled = unlocked,
                        onSelected = { p -> onUpdate { it.copy(aetherProto = p) } }
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Q99Dropdown(
                            label = "Scan Mode (--scan)",
                            items = ScanModes,
                            selectedItem = settings.scanMode.takeIf { it in ScanModes } ?: "balanced",
                            itemLabel = { it },
                            enabled = unlocked,
                            modifier = Modifier.weight(1f),
                            onSelected = { s -> onUpdate { it.copy(scanMode = s) } }
                        )
                        Q99Dropdown(
                            label = "IP Stack",
                            items = IpScanMode.entries,
                            selectedItem = settings.ipMode,
                            itemLabel = { it.label },
                            enabled = unlocked,
                            modifier = Modifier.weight(1f),
                            onSelected = { ip -> onUpdate { it.copy(ipMode = ip) } }
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    Q99Dropdown(
                        label = "Obfuscation Profile (--noize)",
                        items = NoizeProfiles,
                        selectedItem = settings.noizeProfile.takeIf { it in NoizeProfiles } ?: "auto",
                        itemLabel = { it },
                        enabled = unlocked,
                        onSelected = { n -> onUpdate { it.copy(noizeProfile = n) } }
                    )
                    Spacer(Modifier.height(6.dp))

                    Q99SwitchRow(
                        label = "Quick Reconnect (Reuse last gateway)",
                        checked = settings.quickReconnect,
                        enabled = unlocked,
                        onCheckedChange = { q -> onUpdate { it.copy(quickReconnect = q) } }
                    )

                    Spacer(Modifier.height(6.dp))
                    Q99Expander("Fragmentation, QUIC & Probes") {
                        Q99SwitchRow(
                            label = "ClientHello Fragmentation (--fragment)",
                            checked = settings.enableFirewallNoize,
                            enabled = unlocked,
                            onCheckedChange = { v -> onUpdate { it.copy(enableFirewallNoize = v) } }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField(
                                label = "Chunk Size (bytes)",
                                value = settings.fragmentSize,
                                enabled = unlocked,
                                modifier = Modifier.weight(1f),
                                onValueChange = { v -> onUpdate { it.copy(fragmentSize = v) } }
                            )
                            Q99TextField(
                                label = "Delay (ms)",
                                value = settings.fragmentDelay,
                                enabled = unlocked,
                                modifier = Modifier.weight(1f),
                                onValueChange = { v -> onUpdate { it.copy(fragmentDelay = v) } }
                            )
                        }
                        Q99SwitchRow(
                            label = "Disable QUIC v2 Opener (--no-quic-v2)",
                            checked = settings.disableQuicV2,
                            enabled = unlocked,
                            onCheckedChange = { v -> onUpdate { it.copy(disableQuicV2 = v) } }
                        )
                        Q99SwitchRow(
                            label = "Skip Core Data Probe (--no-data-check)",
                            checked = settings.noDataCheck,
                            enabled = unlocked,
                            onCheckedChange = { v -> onUpdate { it.copy(noDataCheck = v) } }
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Q99Expander("Manual Endpoints & Timeouts") {
                        Q99TextField("Primary Peer (--peer)", settings.peerOverride, { v -> onUpdate { it.copy(peerOverride = v) } }, unlocked)
                        Q99TextField("H2 Peer Override (--h2-peer)", settings.h2PeerOverride, { v -> onUpdate { it.copy(h2PeerOverride = v) } }, unlocked)
                        Q99TextField("Gool Inner Peer (--gool-peer)", settings.goolInnerPeer, { v -> onUpdate { it.copy(goolInnerPeer = v) } }, unlocked)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField("WIW Outer", settings.wiwOuterPeer, { v -> onUpdate { it.copy(wiwOuterPeer = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99TextField("WIW Inner", settings.wiwInnerPeer, { v -> onUpdate { it.copy(wiwInnerPeer = v) } }, unlocked, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField("MIM Outer", settings.mimOuterPeer, { v -> onUpdate { it.copy(mimOuterPeer = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99TextField("MIM Inner", settings.mimInnerPeer, { v -> onUpdate { it.copy(mimInnerPeer = v) } }, unlocked, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Q99IntField("Keepalive", settings.wgKeepaliveSecs, { n -> onUpdate { it.copy(wgKeepaliveSecs = n) } }, unlocked, Modifier.weight(1f))
                            Q99IntField("Startup(s)", settings.masqueStartupSecs, { n -> onUpdate { it.copy(masqueStartupSecs = n) } }, unlocked, Modifier.weight(1f))
                            Q99IntField("Valid(s)", settings.validateSecs, { n -> onUpdate { it.copy(validateSecs = n) } }, unlocked, Modifier.weight(1f))
                            Q99IntField("Reconn(s)", settings.reconnectSecs, { n -> onUpdate { it.copy(reconnectSecs = n) } }, unlocked, Modifier.weight(1f))
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Q99Expander("TLS Fingerprint, SNI, ECH & WARP API") {
                        Q99TextField("MASQUE SNI (--masque-sni)", settings.masqueSni, { v -> onUpdate { it.copy(masqueSni = v) } }, unlocked)
                        Q99Dropdown("ECH Mode (--ech)", EchModes, settings.echMode.takeIf { it in EchModes } ?: "off", { it }, { v -> onUpdate { it.copy(echMode = v) } }, unlocked)
                        Q99TextField("ECH Custom Base64", settings.echCustomConfig, { v -> onUpdate { it.copy(echCustomConfig = v) } }, unlocked)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField("ECH DNS", settings.echDns, { v -> onUpdate { it.copy(echDns = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99TextField("ECH Domain", settings.echDomain, { v -> onUpdate { it.copy(echDomain = v) } }, unlocked, modifier = Modifier.weight(1f))
                        }
                        Q99SwitchRow("Verify MASQUE TLS Pins (--tls-verify)", settings.tlsVerify, unlocked) { v -> onUpdate { it.copy(tlsVerify = v) } }
                        Q99TextField("WARP API Address (--api-address)", settings.apiAddress, { v -> onUpdate { it.copy(apiAddress = v) } }, unlocked)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField("API Host", settings.apiHost, { v -> onUpdate { it.copy(apiHost = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99TextField("API SNI", settings.apiSni, { v -> onUpdate { it.copy(apiSni = v) } }, unlocked, modifier = Modifier.weight(1f))
                        }
                        Q99TextField("TLS Groups (--tls-groups)", settings.tlsGroups, { v -> onUpdate { it.copy(tlsGroups = v) } }, unlocked)
                        Q99TextField("TLS Key Shares", settings.tlsKeyShares, { v -> onUpdate { it.copy(tlsKeyShares = v) } }, unlocked)
                        Q99TextField("TLS Ciphers", settings.tlsCiphers, { v -> onUpdate { it.copy(tlsCiphers = v) } }, unlocked)
                        Q99TextField("TLS 1.3 Ciphers", settings.tls13Ciphers, { v -> onUpdate { it.copy(tls13Ciphers = v) } }, unlocked)
                        Q99TextField("TLS Signature Algs", settings.tlsSigAlgs, { v -> onUpdate { it.copy(tlsSigAlgs = v) } }, unlocked)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField("Cert Comp", settings.tlsCertCompression, { v -> onUpdate { it.copy(tlsCertCompression = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99Dropdown("ALPS", AlpsModes, settings.tlsAlps.takeIf { it in AlpsModes } ?: "", { it.ifEmpty { "default" } }, { v -> onUpdate { it.copy(tlsAlps = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99TextField("Padding", settings.tlsServerPadding, { v -> onUpdate { it.copy(tlsServerPadding = v) } }, unlocked, modifier = Modifier.weight(1f))
                        }
                        Q99SwitchRow("Disable GREASE", settings.disableGrease, unlocked) { v -> onUpdate { it.copy(disableGrease = v) } }
                        Q99SwitchRow("GREASE SigAlgs", settings.enableGreaseSigalgs, unlocked) { v -> onUpdate { it.copy(enableGreaseSigalgs = v) } }
                        Q99SwitchRow("ECH GREASE", settings.enableEchGrease, unlocked) { v -> onUpdate { it.copy(enableEchGrease = v) } }
                        Q99SwitchRow("Disable OCSP Stapling", settings.disableOcspStapling, unlocked) { v -> onUpdate { it.copy(disableOcspStapling = v) } }
                        Q99SwitchRow("Disable SCT", settings.disableSct, unlocked) { v -> onUpdate { it.copy(disableSct = v) } }
                        Q99SwitchRow("Disable Session Ticket", settings.disableSessionTicket, unlocked) { v -> onUpdate { it.copy(disableSessionTicket = v) } }
                        Q99SwitchRow("Disable Ext Permutation", settings.disableExtensionPermutation, unlocked) { v -> onUpdate { it.copy(disableExtensionPermutation = v) } }
                    }

                    Spacer(Modifier.height(8.dp))
                    Q99Expander("Exit Location & Routing Rules") {
                        Q99TextField("Exit Location (--exit-loc)", settings.exitLocation, { v -> onUpdate { it.copy(exitLocation = v) } }, unlocked)
                        Q99TextField("Tunnel DNS (--dns, e.g. 1.1.1.1)", settings.tunnelDns, { v -> onUpdate { it.copy(tunnelDns = v) } }, unlocked)
                        Q99TextField("Route Direct (--route-direct)", settings.routeDirect, { v -> onUpdate { it.copy(routeDirect = v) } }, unlocked)
                        Q99TextField("Route Block (--route-block)", settings.routeBlock, { v -> onUpdate { it.copy(routeBlock = v) } }, unlocked)
                    }

                    Spacer(Modifier.height(8.dp))
                    Q99Expander("Zero Trust, Performance & Logging") {
                        Q99TextField("Cloudflare Team Name (--team)", settings.teamName, { v -> onUpdate { it.copy(teamName = v) } }, unlocked)
                        Q99TextField(
                            label = "Access JWT Token (--access-token)",
                            value = settings.accessToken,
                            onValueChange = { v -> onUpdate { it.copy(accessToken = v) } },
                            enabled = unlocked,
                            isSecret = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99TextField("Client ID", settings.accessClientId, { v -> onUpdate { it.copy(accessClientId = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99TextField(
                                label = "Client Secret",
                                value = settings.accessClientSecret,
                                onValueChange = { v -> onUpdate { it.copy(accessClientSecret = v) } },
                                enabled = unlocked,
                                isSecret = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Q99SwitchRow("Use Team DoH Gateway (--gateway)", settings.useTeamGateway, unlocked) { v -> onUpdate { it.copy(useTeamGateway = v) } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99Dropdown("Perf Profile", PerfProfiles, settings.perfProfile.takeIf { it in PerfProfiles } ?: "medium", { it }, { v -> onUpdate { it.copy(perfProfile = v) } }, unlocked, modifier = Modifier.weight(1f))
                            Q99Dropdown("Log Level", LogLevels, settings.aetherLogLevel.takeIf { it in LogLevels } ?: "info", { it }, { v -> onUpdate { it.copy(aetherLogLevel = v) } }, unlocked, modifier = Modifier.weight(1f))
                        }
                        Q99SwitchRow("Auto Re-provision Identity on Refusal", settings.autoReprovision, unlocked) { v -> onUpdate { it.copy(autoReprovision = v) } }
                    }

                    Spacer(Modifier.height(8.dp))
                    Q99Expander("Internal Core SOCKS5 Ports (Advanced)") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Q99IntField("Aether", settings.aetherSocksPort, { n -> onUpdate { it.copy(aetherSocksPort = n.coerceIn(1024, 65535)) } }, unlocked, Modifier.weight(1f))
                            Q99IntField("Psiphon", settings.psiphonSocksPort, { n -> onUpdate { it.copy(psiphonSocksPort = n.coerceIn(1024, 65535)) } }, unlocked, Modifier.weight(1f))
                            Q99IntField("Tor", settings.torSocksPort, { n -> onUpdate { it.copy(torSocksPort = n.coerceIn(1024, 65535)) } }, unlocked, Modifier.weight(1f))
                        }
                    }
                }
            }

            Column {
                SectionHeader("Exit Locations, Psiphon & Tor")
                Q99Card {
                    val usesAether = settings.mode != CoreMode.TorOnly && settings.mode != CoreMode.TorThenPsiphon
                    val isGool = settings.aetherProto == AetherProtocol.Gool || settings.aetherProto == AetherProtocol.GoolH2
                    if (usesAether && isGool) {
                        val selectedNat64 = GoolNat64Countries.find { it.code.equals(settings.goolNat64, ignoreCase = true) }
                            ?: GoolNat64Countries.first()
                        Q99Dropdown(
                            label = "Gool (WARP on WARP) Exit Country (--nat64)",
                            items = GoolNat64Countries,
                            selectedItem = selectedNat64,
                            itemLabel = { it.label },
                            enabled = unlocked,
                            onSelected = { opt -> onUpdate { it.copy(goolNat64 = opt.code) } }
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    val selectedPsCountry = PsiphonCountries.find { it.code.equals(settings.psiphonRegion, ignoreCase = true) }
                        ?: PsiphonCountries.first()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Q99Dropdown(
                            label = "Psiphon Country",
                            items = PsiphonCountries,
                            selectedItem = selectedPsCountry,
                            itemLabel = { it.label },
                            enabled = unlocked,
                            modifier = Modifier.weight(1.4f),
                            onSelected = { cOpt -> onUpdate { it.copy(psiphonRegion = cOpt.code) } }
                        )
                        Q99Dropdown(
                            label = "Psiphon Mode",
                            items = PsiphonMode.entries,
                            selectedItem = settings.psiphonTransportMode,
                            itemLabel = { it.label },
                            enabled = unlocked,
                            modifier = Modifier.weight(1f),
                            onSelected = { m -> onUpdate { it.copy(psiphonTransportMode = m) } }
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    val selectedTorCountry = TorExitCountries.find { it.code.equals(settings.torExitCountry, ignoreCase = true) }
                        ?: TorExitCountries.first()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Q99Dropdown(
                            label = "Tor Exit Country",
                            items = TorExitCountries,
                            selectedItem = selectedTorCountry,
                            itemLabel = { it.label },
                            enabled = unlocked,
                            modifier = Modifier.weight(1f),
                            onSelected = { cOpt -> onUpdate { it.copy(torExitCountry = cOpt.code) } }
                        )
                        Q99Dropdown(
                            label = "Tor Bridges",
                            items = TorBridgeType.entries,
                            selectedItem = settings.torBridgeMode,
                            itemLabel = { it.label },
                            enabled = unlocked,
                            modifier = Modifier.weight(1f),
                            onSelected = { b -> onUpdate { it.copy(torBridgeMode = b) } }
                        )
                    }

                    if (settings.torBridgeMode == TorBridgeType.Custom) {
                        Spacer(Modifier.height(10.dp))
                        Q99TextField(
                            label = "Custom Tor Bridges (one per line)",
                            value = settings.torCustomBridges,
                            enabled = unlocked,
                            singleLine = false,
                            onValueChange = { v -> onUpdate { it.copy(torCustomBridges = v) } }
                        )
                    }
                }
            }

            Column {
                SectionHeader("Security & Leak Protection")
                Q99Card {
                    if (settings.tunnelMode == TunnelMode.ProxyOnly) {
                        Text(
                            text = "Note: These rules apply to System VPN (TUN) mode.",
                            fontSize = 10.5.sp,
                            color = c.textSecondary,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Q99SwitchRow(
                        label = "VPN DNS Leak Guard (Force Remote DNS)",
                        checked = settings.enableDnsLeakGuard,
                        enabled = unlocked,
                        onCheckedChange = { v -> onUpdate { it.copy(enableDnsLeakGuard = v) } }
                    )
                    Q99SwitchRow(
                        label = "Block IPv6 Traffic (Prevent IPv6 Leaks)",
                        checked = settings.blockIpv6Traffic,
                        enabled = unlocked,
                        onCheckedChange = { v -> onUpdate { it.copy(blockIpv6Traffic = v) } }
                    )
                    Q99SwitchRow(
                        label = "Pre-Connect Kill-Switch (Block Leaks While Connecting)",
                        checked = settings.preConnectKillSwitch,
                        enabled = unlocked,
                        onCheckedChange = { v -> onUpdate { it.copy(preConnectKillSwitch = v) } }
                    )
                    Q99SwitchRow(
                        label = "Bypass LAN / Local Network (192.168.x.x, 10.x.x.x)",
                        checked = settings.bypassLan,
                        enabled = unlocked,
                        onCheckedChange = { v -> onUpdate { it.copy(bypassLan = v) } }
                    )
                }
            }
        }

        // About Section
        Column {
            SectionHeader("About")
            Q99Card {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Q99 Android",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} · GPL-3.0",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Open-source Android VPN & Proxy client for Aether, Tor, and Psiphon with TUN routing and DNS/IPv6 leak protection.",
                    fontSize = 11.5.sp,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Q99Button(
                    text = "GitHub: github.com/opcxcj/Q99-Android",
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        try {
                            uriHandler.openUri("https://github.com/opcxcj/Q99-Android")
                        } catch (_: Exception) {
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = c.border, thickness = 1.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Core Versions & Powered By",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                AboutCoreRow(
                    name = "Aether (MASQUE / WG / Gool)",
                    version = BuildConfig.AETHER_VERSION,
                    repo = "github.com/CluvexStudio/Aether"
                ) {
                    try { uriHandler.openUri("https://github.com/CluvexStudio/Aether") } catch (_: Exception) {}
                }
                AboutCoreRow(
                    name = "Tor Core",
                    version = BuildConfig.TOR_VERSION,
                    repo = "torproject.org · guardianproject.info"
                ) {
                    try { uriHandler.openUri("https://www.torproject.org") } catch (_: Exception) {}
                }
                AboutCoreRow(
                    name = "Tor PT & GeoIP (Lyrebird)",
                    version = BuildConfig.TOR_BUNDLE_VERSION,
                    repo = "archive.torproject.org"
                ) {
                    try { uriHandler.openUri("https://www.torproject.org") } catch (_: Exception) {}
                }
                AboutCoreRow(
                    name = "Psiphon Tunnel Core",
                    version = "via ${BuildConfig.AETHER_VERSION}",
                    repo = "github.com/Psiphon-Labs/psiphon-tunnel-core"
                ) {
                    try { uriHandler.openUri("https://github.com/Psiphon-Labs/psiphon-tunnel-core") } catch (_: Exception) {}
                }
                AboutCoreRow(
                    name = "hev-socks5-tunnel",
                    version = BuildConfig.HEV_VERSION,
                    repo = "github.com/heiher/hev-socks5-tunnel"
                ) {
                    try { uriHandler.openUri("https://github.com/heiher/hev-socks5-tunnel") } catch (_: Exception) {}
                }
            }
        }

        // Diagnostics & Logs
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            SectionHeader("Diagnostics & Logs")
            Q99Card {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Q99Button(
                        text = "Clear Aether Cache",
                        enabled = unlocked,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val count = onClearAetherCache()
                            Toast.makeText(context, "Cleared $count cached gateway file(s).", Toast.LENGTH_SHORT).show()
                        }
                    )
                    Q99Button(
                        text = "Reset Tor Cache",
                        enabled = unlocked,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onResetTorCache()
                            Toast.makeText(context, "Tor state cache cleared.", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Q99Button(
                        text = "Clear Logs",
                        enabled = logs.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onClearLogs()
                            Toast.makeText(context, "Logs cleared.", Toast.LENGTH_SHORT).show()
                        }
                    )
                    Q99Button(
                        text = "Copy Logs",
                        primary = true,
                        enabled = logs.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            clipboard.setText(AnnotatedString(logs))
                            Toast.makeText(context, "Logs copied.", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceAlt)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = logs.ifEmpty { "No logs yet." },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = c.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun BypassAppsPickerDialog(
    selectedPackages: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Q99Theme.colors
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledAppEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(selectedPackages.toSet()) }
    var manualPkg by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            loadLaunchableApps(context)
        }
        loading = false
    }

    val filtered = remember(apps, search, selected) {
        val q = search.trim().lowercase()
        apps.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            .sortedWith(compareByDescending<InstalledAppEntry> { it.packageName in selected }.thenBy { it.label.lowercase() })
    }

    Dialog(onDismissRequest = onDismiss) {
        Q99Card(padding = 14.dp) {
            Text(
                text = "Bypass VPN Apps",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Selected apps connect directly (required for external DNS/proxy apps used as Upstream).",
                fontSize = 10.5.sp,
                color = c.textSecondary
            )
            Spacer(Modifier.height(10.dp))

            Q99TextField(
                label = "Search installed apps",
                value = search,
                onValueChange = { search = it }
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Q99TextField(
                    label = "Add package manually",
                    value = manualPkg,
                    onValueChange = { manualPkg = it },
                    modifier = Modifier.weight(1f)
                )
                Q99Button(
                    text = "Add",
                    enabled = manualPkg.trim().contains('.'),
                    onClick = {
                        val pkg = manualPkg.trim()
                        if (pkg.isNotEmpty()) {
                            selected = selected + pkg
                            manualPkg = ""
                        }
                    }
                )
            }
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 300.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surfaceAlt)
                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
            ) {
                if (loading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Loading apps...", fontSize = 12.sp, color = c.textSecondary)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(filtered, key = { it.packageName }) { app ->
                            val isChecked = app.packageName in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected = if (isChecked) selected - app.packageName else selected + app.packageName
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selected = if (checked) selected + app.packageName else selected - app.packageName
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accent)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        fontSize = 10.sp,
                                        color = c.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(color = c.border.copy(alpha = 0.45f), thickness = 0.5.dp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Q99Button(
                    text = "Clear (${selected.size})",
                    onClick = { selected = emptySet() },
                    modifier = Modifier.weight(1f)
                )
                Q99Button(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                Q99Button(
                    text = "Save",
                    primary = true,
                    onClick = { onSave(selected.toList().sorted()) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun loadLaunchableApps(context: Context): List<InstalledAppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = pm.queryIntentActivities(intent, 0)
    return resolved
        .mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            InstalledAppEntry(pkg, label)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

private fun getDeviceLanIpv4(): String? {
    return try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { addr -> addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress }
            ?.hostAddress
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun ThemePreviewTile(
    preset: AppThemePreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val activeColors = Q99Theme.colors
    val previewColors = remember(preset) { paletteFor(preset) }

    Box(
        modifier = modifier
            .height(66.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) activeColors.accent else activeColors.border,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
    ) {
        TexturedThemeBackground(
            modifier = Modifier.fillMaxSize(),
            colors = previewColors,
            animateTextureSwitch = false
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(previewColors.surface)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (preset.isDark) "Dark" else "Light",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = previewColors.textSecondary
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(previewColors.surface)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = preset.title,
                    fontSize = 9.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) previewColors.accent else previewColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    return try {
        val pm = context.getSystemService(PowerManager::class.java)
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    } catch (_: Exception) {
        false
    }
}

private fun requestIgnoreBatteryOptimizations(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            Toast.makeText(context, "Open system Battery settings to allow unrestricted usage.", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun Q99IntField(
    label: String,
    value: Int,
    onValidInt: (Int) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    var text by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value) {
        if (text.isNotEmpty() && text.toIntOrNull() != value) {
            text = value.toString()
        }
    }
    Q99TextField(
        label = label,
        value = text,
        enabled = enabled,
        modifier = modifier,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }
            text = digits
            digits.toIntOrNull()?.takeIf { it > 0 }?.let(onValidInt)
        }
    )
}

@Composable
private fun AboutCoreRow(
    name: String,
    version: String,
    repo: String,
    onClick: () -> Unit
) {
    val c = Q99Theme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.textPrimary
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.surfaceAlt)
                        .border(1.dp, c.border, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = version,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = c.textSecondary
                    )
                }
            }
            Text(
                text = repo,
                fontSize = 10.sp,
                color = c.accent
            )
        }
        Text(
            text = "↗",
            fontSize = 12.sp,
            color = c.textSecondary
        )
    }
}
