package com.q99.tunnel.models

import java.util.Locale

enum class ConnectionState {
    Disconnected,
    Connecting,
    Connected,
    Paused,
    Reconnecting
}

data class ConnectionProgress(
    val percent: Int = 0,
    val stage: String = "Ready"
)

data class TrafficStats(
    val downloadBytesPerSec: Double = 0.0,
    val uploadBytesPerSec: Double = 0.0,
    val totalReceivedBytes: Long = 0L,
    val totalSentBytes: Long = 0L,
    val pingMs: Int? = null
) {
    companion object {
        fun formatSpeed(bytesPerSec: Double): String = "${formatBytes(bytesPerSec.toLong())}/s"

        fun formatBytes(bytes: Long): String {
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            var value = bytes.coerceAtLeast(0L).toDouble()
            var idx = 0
            while (value >= 1024.0 && idx < units.lastIndex) {
                value /= 1024.0
                idx++
            }
            return if (idx == 0) {
                String.format(Locale.US, "%.0f %s", value, units[idx])
            } else {
                String.format(Locale.US, "%.1f %s", value, units[idx])
            }
        }
    }
}
