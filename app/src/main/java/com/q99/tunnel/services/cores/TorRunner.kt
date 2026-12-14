package com.q99.tunnel.services.cores

import com.q99.tunnel.models.CoreMode
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TorBridgeType
import com.q99.tunnel.services.config.AppPaths
import com.q99.tunnel.services.security.ProcessSupervisor
import org.json.JSONObject
import java.io.File
import java.net.URI

object TorRunner {
    data class StartResult(val process: Process, val torSocksPort: Int)

    private val fallbackSnowflakeBridges = listOf(
        "snowflake 192.0.2.3:80 2B280B23E1107BB62ABFC40DDCC8824814F80A72 fingerprint=2B280B23E1107BB62ABFC40DDCC8824814F80A72 url=https://1098762253.rsc.cdn77.org/ fronts=www.cdn77.com,www.phpmyadmin.net ice=stun:stun.antisip.com:3478,stun:stun.epygi.com:3478,stun:stun.uls.co.za:3478,stun:stun.voipgate.com:3478,stun:stun.mixvoip.com:3478,stun:stun.nextcloud.com:3478 utls-imitate=hellorandomizedalpn",
        "snowflake 192.0.2.4:80 8838024498816A039FCBBAB14E6F40A0843051FA fingerprint=8838024498816A039FCBBAB14E6F40A0843051FA url=https://1098762253.rsc.cdn77.org/ fronts=www.cdn77.com,www.phpmyadmin.net ice=stun:stun.antisip.com:3478,stun:stun.epygi.com:3478,stun:stun.uls.co.za:3478,stun:stun.voipgate.com:3478,stun:stun.mixvoip.com:3478,stun:stun.nextcloud.com:3478 utls-imitate=hellorandomizedalpn"
    )

    fun start(
        supervisor: ProcessSupervisor,
        paths: AppPaths,
        cfg: Q99Settings,
        torPort: Int,
        upstreamSocksPort: Int?,
        log: (String) -> Unit
    ): StartResult {
        require(paths.torExe.exists()) { "Official Tor core (libtor.so) missing." }

        paths.ensureTorAssets()
        val torrcFile = File(paths.runtimeDir, "torrc")

        val sb = StringBuilder()
        sb.appendLine("SocksPort 127.0.0.1:$torPort")
        sb.appendLine("DataDirectory ${paths.torDataDir.absolutePath}")
        sb.appendLine("Log notice stdout")
        sb.appendLine("AvoidDiskWrites 1")
        sb.appendLine("DormantClientTimeout 10 minutes")
        sb.appendLine("DormantOnFirstStartup 0")

        if (paths.geoIpFile.exists()) {
            sb.appendLine("GeoIPFile ${paths.geoIpFile.absolutePath}")
        }
        if (paths.geoIp6File.exists()) {
            sb.appendLine("GeoIPv6File ${paths.geoIp6File.absolutePath}")
        }

        if (upstreamSocksPort != null) {
            sb.appendLine("Socks5Proxy 127.0.0.1:$upstreamSocksPort")
        } else {
            appendExternalUpstream(sb, cfg.getNormalizedUpstream(), log)
        }

        if (cfg.mode != CoreMode.TorThenPsiphon && cfg.torExitCountry.isNotBlank()) {
            val cc = cfg.torExitCountry.trim().filter { it.isLetter() }.take(2).lowercase()
            if (cc.length == 2) {
                sb.appendLine("ExitNodes {$cc}")
                sb.appendLine("StrictNodes 1")
            }
        }

        appendBridgeConfig(sb, paths, cfg, log)
        torrcFile.writeText(sb.toString())

        log("Starting official Tor core...")
        val proc = supervisor.startManaged(
            exeFile = paths.torExe,
            args = listOf("-f", torrcFile.absolutePath),
            workingDir = paths.torDataDir,
            onOutput = log,
            envVars = mapOf(
                "HOME" to paths.torDataDir.absolutePath,
                "TMPDIR" to paths.runtimeDir.absolutePath
            )
        )
        return StartResult(proc, torPort)
    }

    private fun appendExternalUpstream(sb: StringBuilder, upstream: String, log: (String) -> Unit) {
        if (upstream.isBlank()) return
        try {
            val uri = URI(upstream)
            val host = uri.host ?: return
            val port = uri.port
            if (port !in 1..65535) return
            val formattedHost = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
            val scheme = uri.scheme?.lowercase() ?: "socks5"
            val userInfo = uri.userInfo

            if (scheme == "http" || scheme == "https") {
                sb.appendLine("HTTPSProxy $formattedHost:$port")
                if (!userInfo.isNullOrBlank()) {
                    sb.appendLine("HTTPSProxyAuthenticator $userInfo")
                }
                log("Tor configured with HTTP upstream ($formattedHost:$port).")
            } else {
                sb.appendLine("Socks5Proxy $formattedHost:$port")
                if (!userInfo.isNullOrBlank()) {
                    val idx = userInfo.indexOf(':')
                    val user = if (idx >= 0) userInfo.substring(0, idx) else userInfo
                    val pass = if (idx >= 0) userInfo.substring(idx + 1) else ""
                    if (user.isNotEmpty()) sb.appendLine("Socks5ProxyUsername $user")
                    if (pass.isNotEmpty()) sb.appendLine("Socks5ProxyPassword $pass")
                }
                log("Tor configured with SOCKS5 upstream ($formattedHost:$port).")
            }
        } catch (ex: Exception) {
            log("Warning: invalid upstream proxy '$upstream' (${ex.message}).")
        }
    }

    fun clearStateDirectory(paths: AppPaths): Boolean {
        val dir = paths.torDataDir
        if (!dir.exists()) return false
        var clearedAny = false
        dir.listFiles()?.forEach { entry ->
            try {
                if (entry.deleteRecursively()) clearedAny = true
            } catch (_: Exception) {
            }
        }
        return clearedAny
    }

    private fun appendBridgeConfig(
        sb: StringBuilder,
        paths: AppPaths,
        cfg: Q99Settings,
        log: (String) -> Unit
    ) {
        if (cfg.torBridgeMode == TorBridgeType.Direct) return

        val bridgeLines = when (cfg.torBridgeMode) {
            TorBridgeType.BuiltInSnowflake -> {
                readBuiltInBridges(paths, "snowflake").ifEmpty { fallbackSnowflakeBridges }
            }
            TorBridgeType.BuiltInObfs4 -> {
                readBuiltInBridges(paths, "obfs4").also {
                    if (it.isEmpty()) {
                        throw IllegalStateException("No built-in obfs4 bridges found in pt_config.json.")
                    }
                }
            }
            TorBridgeType.Custom -> {
                val lines = cfg.torCustomBridges
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { raw ->
                        if (raw.startsWith("Bridge ", ignoreCase = true)) raw.substring(7).trim() else raw
                    }
                    .filter { it.isNotBlank() }
                if (lines.isEmpty()) {
                    throw IllegalStateException("Custom Tor bridge mode selected, but no bridge lines were provided.")
                }
                lines
            }
            TorBridgeType.Direct -> emptyList()
        }

        require(paths.lyrebirdExe.exists()) {
            "Pluggable transport binary (liblyrebird.so) is missing."
        }

        val ptPath = paths.lyrebirdExe.absolutePath
        sb.appendLine("UseBridges 1")
        sb.appendLine("ClientTransportPlugin meek_lite,obfs2,obfs3,obfs4,scramblesuit,webtunnel exec $ptPath")
        sb.appendLine("ClientTransportPlugin snowflake exec $ptPath")
        bridgeLines.forEach { bridge ->
            sb.appendLine("Bridge $bridge")
        }
        log("Tor configured with ${bridgeLines.size} bridge(s) (${cfg.torBridgeMode.label}).")
    }

    private fun readBuiltInBridges(paths: AppPaths, transportName: String): List<String> {
        if (!paths.ptConfigFile.exists()) return emptyList()
        return try {
            val root = JSONObject(paths.ptConfigFile.readText())
            val bridgesObj = root.optJSONObject("bridges") ?: return emptyList()
            val arr = bridgesObj.optJSONArray(transportName) ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val raw = arr.optString(i, "").trim()
                    if (raw.isNotEmpty()) {
                        val cleaned = if (raw.startsWith("Bridge ", ignoreCase = true)) {
                            raw.substring(7).trim()
                        } else raw
                        if (cleaned.isNotEmpty()) add(cleaned)
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
