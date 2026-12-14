package com.q99.tunnel.models

import kotlinx.serialization.Serializable

@Serializable
enum class TunnelMode(val label: String) {
    Vpn("System VPN (TUN)"),
    ProxyOnly("Proxy Only (SOCKS5 / HTTP)")
}

@Serializable
enum class CoreMode(val label: String) {
    AetherOnly("Aether Only"),
    ChainedAetherFirst("Chained (Aether → Psiphon)"),
    TorOnly("Tor (Official Core)"),
    WarpThenTor("Aether → Tor (WARP + Tor)"),
    TorThenPsiphon("Tor → Psiphon (Exit: Psiphon)")
}

@Serializable
enum class AetherProtocol(val label: String) {
    MasqueH3("MASQUE (HTTP/3)"),
    MasqueH2("MASQUE (HTTP/2)"),
    WireGuard("WireGuard"),
    Gool("Gool — WARP on WARP (H3)"),
    GoolH2("Gool — WARP on WARP (H2)"),
    GoolClassic("Gool Classic — WARP in WARP (WG in WG)"),
    NestedMasque("Nested MASQUE (MIM H3)"),
    NestedMasqueH2("Nested MASQUE (MIM H2)")
}

@Serializable
enum class IpScanMode(val label: String) {
    IPv4("IPv4 Only (-4)"),
    IPv6("IPv6 Only (-6)"),
    Dual("Dual Stack (--dual)")
}

@Serializable
enum class TorBridgeType(val label: String) {
    Direct("Direct (No Bridge)"),
    BuiltInSnowflake("Built-in Snowflake"),
    BuiltInObfs4("Built-in Obfs4"),
    Custom("Custom Bridges")
}

@Serializable
enum class PsiphonMode(val label: String) {
    Auto("auto"),
    Cdn("cdn"),
    Direct("direct")
}

enum class ThemeTexture {
    None,
    LedMatrix,
    FlutedGlass,
    HexDots,
    Engraving,
    TriangleDots
}

@Serializable
enum class AppThemePreset(
    val title: String,
    val isDark: Boolean,
    val texture: ThemeTexture
) {
    ClassicLight("Classic Light", false, ThemeTexture.None),
    ClassicDark("Classic Dark", true, ThemeTexture.None),
    AuroraField("Aurora Field", true, ThemeTexture.LedMatrix),
    KelpForest("Kelp Forest", true, ThemeTexture.FlutedGlass),
    SageHorizon("Sage Horizon", true, ThemeTexture.HexDots),
    MossLight("Moss Light", false, ThemeTexture.Engraving),
    YuzuGrove("Yuzu Grove", false, ThemeTexture.TriangleDots),
    MidnightOcean("Midnight", true, ThemeTexture.Engraving),
    CrimsonDusk("Crimson Dusk", true, ThemeTexture.FlutedGlass)
}

@Serializable
data class Q99Settings(
    val themePreset: AppThemePreset = AppThemePreset.ClassicLight,
    val lastLightTheme: AppThemePreset = AppThemePreset.MossLight,
    val lastDarkTheme: AppThemePreset = AppThemePreset.AuroraField,

    // Tunnel Mode (VPN vs Proxy-Only) & Proxy Server Settings
    val tunnelMode: TunnelMode = TunnelMode.Vpn,
    val localProxyPort: Int = 9940,
    val proxyAllowLan: Boolean = false,
    val bypassPackages: String = "",

    // Core Mode & Internal Ports
    val mode: CoreMode = CoreMode.AetherOnly,
    val aetherProto: AetherProtocol = AetherProtocol.MasqueH3,
    val aetherSocksPort: Int = 1819,
    val psiphonSocksPort: Int = 10808,
    val torSocksPort: Int = 9050,

    // Aether Scan & Connection
    val scanMode: String = "balanced",
    val ipMode: IpScanMode = IpScanMode.IPv4,
    val noizeProfile: String = "auto",
    val goolNat64: String = "", // "" (auto) | NL | GB | FI | US | off
    val quickReconnect: Boolean = true,

    // Fragmentation & QUIC / Probes
    val enableFirewallNoize: Boolean = false,
    val fragmentSize: String = "8-16",
    val fragmentDelay: String = "2-10",
    val disableQuicV2: Boolean = false,
    val noDataCheck: Boolean = false,

    // Endpoint Overrides & Timeouts
    val peerOverride: String = "",
    val h2PeerOverride: String = "",
    val goolInnerPeer: String = "",
    val wiwOuterPeer: String = "",
    val wiwInnerPeer: String = "",
    val mimOuterPeer: String = "",
    val mimInnerPeer: String = "",
    val wgKeepaliveSecs: Int = 10,
    val masqueStartupSecs: Int = 30,
    val validateSecs: Int = 10,
    val reconnectSecs: Int = 2,

    // TLS, SNI, ECH & WARP API
    val masqueSni: String = "",
    val echMode: String = "off",
    val echCustomConfig: String = "",
    val echDns: String = "",
    val echDomain: String = "",
    val tlsVerify: Boolean = false,
    val apiAddress: String = "",
    val apiHost: String = "",
    val apiSni: String = "",
    val tlsGroups: String = "",
    val tlsKeyShares: String = "",
    val tlsCiphers: String = "",
    val tls13Ciphers: String = "",
    val tlsSigAlgs: String = "",
    val tlsCertCompression: String = "",
    val tlsAlps: String = "",
    val tlsServerPadding: String = "",
    val disableGrease: Boolean = false,
    val enableGreaseSigalgs: Boolean = false,
    val enableEchGrease: Boolean = false,
    val disableOcspStapling: Boolean = false,
    val disableSct: Boolean = false,
    val disableSessionTicket: Boolean = false,
    val disableExtensionPermutation: Boolean = false,

    // Routing, Exit & Upstream
    val exitLocation: String = "",
    val tunnelDns: String = "",
    val upstreamProxy: String = "",
    val routeDirect: String = "",
    val routeBlock: String = "",

    // Zero Trust & Performance
    val teamName: String = "",
    val accessToken: String = "",
    val accessClientId: String = "",
    val accessClientSecret: String = "",
    val useTeamGateway: Boolean = false,
    val perfProfile: String = "medium",
    val aetherLogLevel: String = "info",
    val autoReprovision: Boolean = true,

    // Psiphon & Official Tor Core
    val psiphonRegion: String = "",
    val psiphonTransportMode: PsiphonMode = PsiphonMode.Auto,
    val torExitCountry: String = "",
    val torBridgeMode: TorBridgeType = TorBridgeType.Direct,
    val torCustomBridges: String = "",

    // Security / Leak Guard
    val enableDnsLeakGuard: Boolean = true,
    val blockIpv6Traffic: Boolean = true,
    val preConnectKillSwitch: Boolean = true,
    val bypassLan: Boolean = false
) {
    fun getNormalizedUpstream(): String {
        val raw = upstreamProxy.trim()
        if (raw.isEmpty()) return ""
        return if (raw.contains("://")) raw else "socks5://$raw"
    }

    fun getProxyBindAddress(): String = if (proxyAllowLan) "0.0.0.0" else "127.0.0.1"

    fun getBypassPackageList(): List<String> =
        bypassPackages
            .split(',', '\n', '\r', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains('.') }
            .distinct()

    fun getActiveProfileTitle(): String {
        val base = when (mode) {
            CoreMode.AetherOnly -> getAetherProtoLabel()
            CoreMode.ChainedAetherFirst -> if (psiphonRegion.isBlank()) {
                "Chained (Aether → Psiphon)"
            } else {
                "Aether → Psiphon (${psiphonRegion.trim().uppercase()})"
            }
            CoreMode.TorOnly -> if (torExitCountry.isBlank()) {
                "Tor (Official Core)"
            } else {
                "Tor (${torExitCountry.trim().uppercase()})"
            }
            CoreMode.WarpThenTor -> if (torExitCountry.isBlank()) {
                "Aether → Tor"
            } else {
                "Aether → Tor (${torExitCountry.trim().uppercase()})"
            }
            CoreMode.TorThenPsiphon -> if (psiphonRegion.isBlank()) {
                "Tor → Psiphon"
            } else {
                "Tor → Psiphon (${psiphonRegion.trim().uppercase()})"
            }
        }
        return if (tunnelMode == TunnelMode.ProxyOnly) "$base · Proxy" else base
    }

    private fun getAetherProtoLabel(): String = when (aetherProto) {
        AetherProtocol.MasqueH3 -> "Aether (MASQUE H3)"
        AetherProtocol.MasqueH2 -> "Aether (MASQUE H2)"
        AetherProtocol.WireGuard -> "Aether (WireGuard)"
        AetherProtocol.Gool -> formatGoolLabel("H3")
        AetherProtocol.GoolH2 -> formatGoolLabel("H2")
        AetherProtocol.GoolClassic -> "Aether (Gool Classic)"
        AetherProtocol.NestedMasque -> "Aether (MIM H3)"
        AetherProtocol.NestedMasqueH2 -> "Aether (MIM H2)"
    }

    private fun formatGoolLabel(transport: String): String {
        val nat = goolNat64.trim()
        return when {
            nat.isBlank() -> "Aether (Gool $transport · WARP on WARP)"
            nat.equals("off", ignoreCase = true) -> "Aether (Gool $transport · NAT64 Off)"
            else -> "Aether (Gool $transport · ${nat.uppercase()})"
        }
    }

    companion object {
        fun sanitizePort(port: Int, fallback: Int): Int =
            if (port in 1024..65535) port else fallback
    }
}
