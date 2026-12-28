package com.andresp.aiultra.domain

import java.util.Locale

object Format {
    fun bytes(value: Long): String {
        if (value < 1024) return "$value B"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = value / 1024.0
        var i = 0
        while (v >= 1024 && i < units.lastIndex) {
            v /= 1024
            i++
        }
        return String.format(Locale.US, if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
    }

    fun one(value: Float): String = String.format(Locale.US, "%.1f", value)

    fun percent(part: Long, total: Long): Int = if (total <= 0) 0 else (part * 100 / total).toInt()
}
