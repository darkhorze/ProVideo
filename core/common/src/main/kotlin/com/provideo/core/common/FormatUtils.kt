package com.provideo.core.common

import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return if (index <= 1) {
            String.format(Locale.US, "%.0f %s", value, units[index])
        } else {
            String.format(Locale.US, "%.1f %s", value, units[index])
        }
    }

    fun formatSpeed(speed: Float): String {
        val rounded = (speed * 100f).toInt() / 100f
        return if (rounded == rounded.toInt().toFloat()) {
            String.format(Locale.US, "%dx", rounded.toInt())
        } else {
            String.format(Locale.US, "%.2fx", rounded).trimEnd('0').replace(".x", "x")
        }
    }

    fun formatDelayMs(delayMs: Long): String {
        val sign = if (delayMs > 0L) "+" else if (delayMs < 0L) "-" else ""
        val absMs = abs(delayMs)
        return if (absMs >= 1000L) {
            String.format(Locale.US, "%s%.1fs", sign, absMs / 1000.0)
        } else {
            "$sign${absMs}ms"
        }
    }

    fun formatFrequency(hz: Int): String =
        if (hz >= 1000) {
            val khz = hz / 1000.0
            if (khz == khz.toInt().toDouble()) "${khz.toInt()} kHz"
            else String.format(Locale.US, "%.1f kHz", khz)
        } else {
            "$hz Hz"
        }

    fun formatDbFromMillibel(millibels: Int): String {
        val db = millibels / 100.0
        val sign = if (db > 0.0) "+" else ""
        return String.format(Locale.US, "%s%.1f dB", sign, db)
    }

    fun stripExtension(fileName: String): String {
        val idx = fileName.lastIndexOf('.')
        return if (idx > 0) fileName.substring(0, idx) else fileName
    }
}
