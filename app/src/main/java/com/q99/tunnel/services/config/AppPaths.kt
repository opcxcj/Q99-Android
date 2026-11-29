package com.q99.tunnel.services.config

import android.content.Context
import java.io.File

class AppPaths(context: Context) {
    private val assetManager = context.assets

    val nativeLibDir: File = File(context.applicationInfo.nativeLibraryDir)
    val filesDir: File = context.filesDir
    val runtimeDir: File = File(filesDir, "runtime").apply { mkdirs() }
    val aetherDir: File = File(filesDir, "aether").apply { mkdirs() }
    val torDataDir: File = File(filesDir, "tor-state").apply { mkdirs() }

    val aetherExe: File = File(nativeLibDir, "libaether.so")
    val psiphonExe: File = File(nativeLibDir, "libpsiphon-tunnel-core.so")
    val torExe: File = File(nativeLibDir, "libtor.so")
    val lyrebirdExe: File = File(nativeLibDir, "liblyrebird.so")

    val geoIpFile: File = File(torDataDir, "geoip")
    val geoIp6File: File = File(torDataDir, "geoip6")
    val ptConfigFile: File = File(torDataDir, "pt_config.json")

    fun ensureTorAssets() {
        copyAssetIfMissing("tor/geoip", geoIpFile)
        copyAssetIfMissing("tor/geoip6", geoIp6File)
        copyAssetIfMissing("tor/pt_config.json", ptConfigFile)
    }

    private fun copyAssetIfMissing(assetPath: String, dest: File) {
        if (dest.exists() && dest.length() > 0) return
        try {
            assetManager.open(assetPath).use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } catch (_: Exception) {
        }
    }
}
