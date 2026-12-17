package com.dake.luckybagradar.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/** 1.2万 / 8.6亿 / 9,860 之类的紧凑数字展示 */
fun formatCount(value: Long): String = when {
    value >= 100_000_000 -> trimZero(String.format(Locale.CHINA, "%.1f", value / 100_000_000.0)) + "亿"
    value >= 10_000 -> trimZero(String.format(Locale.CHINA, "%.1f", value / 10_000.0)) + "万"
    else -> String.format(Locale.CHINA, "%,d", value)
}

private fun trimZero(text: String): String =
    if (text.endsWith(".0")) text.dropLast(2) else text

/** 带千分位的整数：1,286 */
fun formatInt(value: Int): String = String.format(Locale.CHINA, "%,d", value)

/**
 * 倒计时文本：
 * - 剩余不足 1 小时 -> MM:SS
 * - 超过 1 小时 -> HH:MM:SS
 * - 已归零 -> 00:00
 */
fun formatCountdown(remainingMillis: Long): String {
    if (remainingMillis <= 0) return "00:00"
    val totalSeconds = ceil(remainingMillis / 1000.0).toLong()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.CHINA, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.CHINA, "%02d:%02d", minutes, seconds)
    }
}

/** 开奖时间：HH:mm:ss */
fun formatTimeOfDay(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm:ss"))

/** 中奖率百分比文本，如 0.08 / 1.2 / 15 */
fun formatOdds(percent: Double): String = when {
    percent >= 10 -> String.format(Locale.CHINA, "%.0f", percent)
    percent >= 1 -> String.format(Locale.CHINA, "%.1f", percent)
    else -> String.format(Locale.CHINA, "%.2f", percent)
}

/** 昵称脱敏：小鱼干 -> 小*干；Momo -> M**o */
fun maskNickname(nickname: String): String = when (nickname.length) {
    0 -> nickname
    1 -> "$nickname*"
    2 -> "${nickname.first()}*"
    else -> {
        val stars = "*".repeat((nickname.length - 2).coerceIn(1, 3))
        "${nickname.first()}$stars${nickname.last()}"
    }
}
