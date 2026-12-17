package com.jiafenle.bta.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Fmt {
    fun bytes(size: Long): String {
        if (size <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = size.toDouble()
        var idx = 0
        while (value >= 1024 && idx < units.lastIndex) {
            value /= 1024
            idx++
        }
        return if (idx == 0) "${value.toLong()} ${units[idx]}"
        else String.format(Locale.US, "%.1f %s", value, units[idx])
    }

    fun duration(ms: Long): String {
        if (ms <= 0) return "--:--"
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun speed(bytesPerSec: Long): String = "${bytes(bytesPerSec)}/s"

    fun date(ms: Long): String {
        if (ms <= 0) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return fmt.format(Date(ms))
    }

    fun eta(remainingMs: Long): String {
        if (remainingMs <= 0) return ""
        val sec = remainingMs / 1000
        return when {
            sec >= 3600 -> "${sec / 3600} 小时 ${(sec % 3600) / 60} 分"
            sec >= 60 -> "${sec / 60} 分 ${sec % 60} 秒"
            else -> "${sec} 秒"
        }
    }

    fun ago(ms: Long): String {
        if (ms <= 0) return ""
        val diff = System.currentTimeMillis() - ms
        if (diff < 0) return date(ms)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        return when {
            minutes < 1 -> "刚刚"
            minutes < 60 -> "${minutes} 分钟前"
            minutes < 60 * 24 -> "${minutes / 60} 小时前"
            minutes < 60 * 24 * 30 -> "${minutes / (60 * 24)} 天前"
            else -> date(ms)
        }
    }
}
