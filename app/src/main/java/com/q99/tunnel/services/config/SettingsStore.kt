package com.q99.tunnel.services.config

import android.content.Context
import com.q99.tunnel.models.Q99Settings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SettingsStore(context: Context) {
    private val settingsFile = File(context.filesDir, "settings.json")
    private val lock = Any()
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): Q99Settings = synchronized(lock) {
        return try {
            if (!settingsFile.exists()) return@synchronized Q99Settings()
            json.decodeFromString<Q99Settings>(settingsFile.readText())
        } catch (_: Exception) {
            Q99Settings()
        }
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
