package com.q99.tunnel.services.cores

import com.q99.tunnel.models.AetherProtocol
import com.q99.tunnel.models.CoreMode
import com.q99.tunnel.models.IpScanMode
import com.q99.tunnel.models.PsiphonMode
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.services.config.AppPaths
import com.q99.tunnel.services.security.ProcessSupervisor
import org.json.JSONObject
import java.io.File

object AetherRunner {
    data class StartResult(val process: Process, val targetSocksPort: Int)

    fun start(
        supervisor: ProcessSupervisor,
        paths: AppPaths,
        cfg: Q99Settings,
        aetherPort: Int,
        psiphonPort: Int,
        log: (String) -> Unit,
        upstreamOverride: String? = null,
        psiphonModeOverride: PsiphonMode? = null
    ): StartResult {
        val configFile = File(paths.aetherDir, "aether.toml")
        val args = mutableListOf("--config", configFile.absolutePath)

        val env = mutableMapOf(
            "HOME" to paths.aetherDir.absolutePath,
            "TMPDIR" to paths.runtimeDir.absolutePath,
            "XDG_CONFIG_HOME" to paths.aetherDir.absolutePath,
            "XDG_DATA_HOME" to paths.aetherDir.absolutePath,
            "AETHER_PERF_PROFILE" to cfg.perfProfile.ifBlank { "medium" },
            "AETHER_LOG_LEVEL" to cfg.aetherLogLevel.ifBlank { "info" },
            "AETHER_REPROVISION" to if (cfg.autoReprovision) "1" else "0"
        )
        if (paths.psiphonExe.exists()) {
            env["AETHER_PSIPHON_BIN"] = paths.psiphonExe.absolutePath
        }

        val isWarpActive = cfg.mode != CoreMode.TorThenPsiphon
        if (isWarpActive) {
            args.add(if (cfg.quickReconnect) "--quick-reconnect" else "--no-quick-reconnect")
            args.add("--scan")
            args.add(cfg.scanMode.ifBlank { "balanced" })

            args.add(
                when (cfg.ipMode) {
                    IpScanMode.IPv6 -> "-6"
                    IpScanMode.Dual -> "--dual"
                    IpScanMode.IPv4 -> "-4"
                }
            )

            if (!cfg.noizeProfile.equals("auto", ignoreCase = true) && cfg.noizeProfile.isNotBlank()) {
                args.add("--noize")
                args.add(cfg.noizeProfile)
            }

            when (cfg.aetherProto) {
                AetherProtocol.MasqueH3 -> args.add("--masque")
                AetherProtocol.MasqueH2 -> {
                    args.add("--masque")
                    args.add("--h2")
                }
                AetherProtocol.WireGuard -> args.add("--wg")
                AetherProtocol.Gool -> {
                    args.add("--gool")
                    if (cfg.goolNat64.isNotBlank()) {
                        args.add("--nat64")
                        args.add(cfg.goolNat64.trim())
                    }
                }
                AetherProtocol.GoolH2 -> {
                    args.add("--gool")
                    args.add("--h2")
                    if (cfg.goolNat64.isNotBlank()) {
                        args.add("--nat64")
                        args.add(cfg.goolNat64.trim())
                    }
                }
                AetherProtocol.GoolClassic -> args.add("--gool-classic")
                AetherProtocol.NestedMasque -> args.add("--mim")
                AetherProtocol.NestedMasqueH2 -> {
                    args.add("--mim")
                    args.add("--h2")
                }
            }

            if (cfg.enableFirewallNoize) {
                args.add("--fragment")
                addOpt(args, "--fragment-size", cfg.fragmentSize)
                addOpt(args, "--fragment-delay", cfg.fragmentDelay)
            }
            if (cfg.disableQuicV2) args.add("--no-quic-v2")
            if (cfg.noDataCheck) args.add("--no-data-check")
            if (cfg.tlsVerify) args.add("--tls-verify")

            addOpt(args, "--peer", cfg.peerOverride)
            addOpt(args, "--h2-peer", cfg.h2PeerOverride)
            addOpt(args, "--gool-peer", cfg.goolInnerPeer)
            addOpt(args, "--wiw-outer", cfg.wiwOuterPeer)
            addOpt(args, "--wiw-inner", cfg.wiwInnerPeer)
            addOpt(args, "--mim-outer", cfg.mimOuterPeer)
            addOpt(args, "--mim-inner", cfg.mimInnerPeer)

            if (cfg.wgKeepaliveSecs > 0) {
                args.add("--keepalive")
                args.add(cfg.wgKeepaliveSecs.toString())
            }
            if (cfg.masqueStartupSecs > 0) {
                args.add("--startup-secs")
                args.add(cfg.masqueStartupSecs.toString())
            }
            if (cfg.validateSecs > 0) {
                args.add("--validate-secs")
                args.add(cfg.validateSecs.toString())
            }
            if (cfg.reconnectSecs > 0) {
                args.add("--reconnect-secs")
                args.add(cfg.reconnectSecs.toString())
            }

            addOpt(args, "--masque-sni", cfg.masqueSni)
            when (cfg.echMode) {
                "auto" -> {
                    args.add("--ech")
                    args.add("auto")
                }
                "custom" -> if (cfg.echCustomConfig.isNotBlank()) {
                    args.add("--ech")
                    args.add(cfg.echCustomConfig.trim())
                }
            }
            addOpt(args, "--ech-dns", cfg.echDns)
            addOpt(args, "--ech-domain", cfg.echDomain)

            addOpt(args, "--api-address", cfg.apiAddress)
            addOpt(args, "--api-host", cfg.apiHost)
            addOpt(args, "--api-sni", cfg.apiSni)

            addOpt(args, "--tls-groups", cfg.tlsGroups)
            addOpt(args, "--tls-key-shares", cfg.tlsKeyShares)
            addOpt(args, "--tls-ciphers", cfg.tlsCiphers)
            addOpt(args, "--tls13-ciphers", cfg.tls13Ciphers)
            addOpt(args, "--tls-sigalgs", cfg.tlsSigAlgs)
            addOpt(args, "--tls-cert-compression", cfg.tlsCertCompression)
            addOpt(args, "--tls-alps", cfg.tlsAlps)
            addOpt(args, "--tls-server-padding", cfg.tlsServerPadding)

            if (cfg.disableGrease) args.add("--disable-grease")
            if (cfg.enableGreaseSigalgs) args.add("--enable-grease-sigalgs")
            if (cfg.enableEchGrease) args.add("--enable-ech-grease")
            if (cfg.disableOcspStapling) args.add("--disable-ocsp-stapling")
            if (cfg.disableSct) args.add("--disable-sct")
            if (cfg.disableSessionTicket) args.add("--disable-session-ticket")
            if (cfg.disableExtensionPermutation) args.add("--disable-extension-permutation")

            addOpt(args, "--exit-loc", cfg.exitLocation)
            addOpt(args, "--dns", cfg.tunnelDns)

            if (cfg.teamName.isNotBlank()) {
                args.add("--team")
                args.add(cfg.teamName.trim())
                addOpt(args, "--access-token", cfg.accessToken)
                addOpt(args, "--access-id", cfg.accessClientId)
                addOpt(args, "--access-secret", cfg.accessClientSecret)
                if (cfg.useTeamGateway) args.add("--gateway")
            }
        }

        val effectiveUpstream = upstreamOverride?.takeIf { it.isNotBlank() } ?: cfg.getNormalizedUpstream()
        addOpt(args, "--upstream", effectiveUpstream)
        addOpt(args, "--route-direct", cfg.routeDirect)
        addOpt(args, "--route-block", cfg.routeBlock)

        val finalSocksPort: Int
        if (cfg.mode == CoreMode.ChainedAetherFirst || cfg.mode == CoreMode.TorThenPsiphon) {
            addOpt(args, "--psiphon-region", cfg.psiphonRegion)
            val effectivePsiphonMode = psiphonModeOverride ?: cfg.psiphonTransportMode
            if (effectivePsiphonMode == PsiphonMode.Cdn) {
                args.add("--psiphon-mode")
                args.add("cdn")
            } else if (effectivePsiphonMode == PsiphonMode.Direct) {
                args.add("--psiphon-mode")
                args.add("direct")
            }

            if (cfg.mode == CoreMode.TorThenPsiphon) {
                if (effectiveUpstream.isNotBlank()) {
                    val psConfig = File(paths.runtimeDir, "psiphon-upstream.json")
                    val json = JSONObject().put("UpstreamProxyURL", effectiveUpstream.trim()).toString()
                    psConfig.writeText(json)
                    args.add("--psiphon-config")
                    args.add(psConfig.absolutePath)
                }
                args.add("--psiphon-only")
                args.add("--bind")
                args.add("127.0.0.1:$psiphonPort")
            } else {
                args.add("--psiphon")
                args.add("--bind")
                args.add("127.0.0.1:$aetherPort")
                args.add("--psiphon-bind")
                args.add("127.0.0.1:$psiphonPort")
            }
            finalSocksPort = psiphonPort
        } else {
            args.add("--bind")
            args.add("127.0.0.1:$aetherPort")
            finalSocksPort = aetherPort
        }

        log(
            if (cfg.mode == CoreMode.TorThenPsiphon) {
                "Starting Psiphon core (upstream: Tor)..."
            } else {
                "Starting Aether v2.5+ core..."
            }
        )

        val proc = supervisor.startManaged(
            exeFile = paths.aetherExe,
            args = args,
            workingDir = paths.aetherDir,
            onOutput = { msg -> log("[aether] $msg") },
            envVars = env
        )
        return StartResult(proc, finalSocksPort)
    }

    private fun addOpt(args: MutableList<String>, flag: String, value: String?) {
        if (!value.isNullOrBlank()) {
            args.add(flag)
            args.add(value.trim())
        }
    }
}
