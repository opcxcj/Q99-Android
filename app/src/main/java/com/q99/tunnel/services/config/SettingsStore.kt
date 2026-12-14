package com.q99.tunnel.services.config

import android.content.Context
import com.q99.tunnel.models.AppThemePreset
import com.q99.tunnel.models.Q99Settings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SettingsStore(context: Context) {
    private val settingsFile = File(context.filesDir, "settings.json")
    private val lock = Any()
    private val validGoolNat64 = setOf("", "NL", "GB", "FI", "US", "off")
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): Q99Settings = synchronized(lock) {
        return try {
            if (!settingsFile.exists()) return@synchronized Q99Settings()
            val loaded = json.decodeFromString<Q99Settings>(settingsFile.readText())
            sanitize(loaded)
        } catch (_: Exception) {
            Q99Settings()
        }
    }

    private fun sanitize(cfg: Q99Settings): Q99Settings {
        val rawNat = cfg.goolNat64.trim()
        val normalizedNat = when {
            rawNat.equals("off", ignoreCase = true) -> "off"
            rawNat.uppercase() in validGoolNat64 -> rawNat.uppercase()
            else -> ""
        }

        val lightTheme = if (!cfg.lastLightTheme.isDark) cfg.lastLightTheme else AppThemePreset.MossLight
        val darkTheme = if (cfg.lastDarkTheme.isDark) cfg.lastDarkTheme else AppThemePreset.AuroraField

        return cfg.copy(
            goolNat64 = normalizedNat,
            localProxyPort = Q99Settings.sanitizePort(cfg.localProxyPort, 9940),
            lastLightTheme = lightTheme,
            lastDarkTheme = darkTheme
        )
    }

    fun save(settings: Q99Settings) {
        synchronized(lock) {
            val tmp = File(settingsFile.parentFile, "settings.json.tmp")
            tmp.writeText(json.encodeToString(settings))
            if (!tmp.renameTo(settingsFile)) {
                tmp.copyTo(settingsFile, overwrite = true)
                tmp.delete()
            }
        }
    }
}
