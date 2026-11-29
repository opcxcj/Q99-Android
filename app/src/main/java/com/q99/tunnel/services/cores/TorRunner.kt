package com.q99.tunnel.services.cores

import com.q99.tunnel.models.CoreMode
import com.q99.tunnel.models.Q99Settings
import com.q99.tunnel.models.TorBridgeType
import com.q99.tunnel.services.config.AppPaths
import com.q99.tunnel.services.security.ProcessSupervisor
import org.json.JSONObject
import java.io.File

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
        upstreamSocksPort: Int?,
        log: (String) -> Unit
    ): StartResult {
        require(paths.torExe.exists()) { "Official Tor core (libtor.so) missing." }

        paths.ensureTorAssets()

        val torPort = Q99Settings.sanitizePort(cfg.torSocksPort, 9050)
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
