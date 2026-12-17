package com.snv.ottplayer.presentation.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

private val IST_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

fun formatTimeIST(ms: Long): String {
    if (ms <= 0L) return "--:--"
    val fmt = SimpleDateFormat("h:mm a", Locale.ENGLISH).apply { timeZone = IST_TZ }
    return fmt.format(Date(ms)).uppercase(Locale.ENGLISH)
}

fun formatClockIST(ms: Long): String {
    val fmt = SimpleDateFormat("hh:mm a", Locale.ENGLISH).apply { timeZone = IST_TZ }
    return fmt.format(Date(ms)).uppercase(Locale.ENGLISH)
}

fun formatDateIST(ms: Long): String {
    val fmt = SimpleDateFormat("EEE, d MMM", Locale.ENGLISH).apply { timeZone = IST_TZ }
    return fmt.format(Date(ms))
}

fun formatHourMarkIST(ms: Long): String {
    val fmt = SimpleDateFormat("h:mm a", Locale.ENGLISH).apply { timeZone = IST_TZ }
    return fmt.format(Date(ms)).replace(":00", "").uppercase(Locale.ENGLISH)
}

fun getProgressFraction(startMs: Long, stopMs: Long, nowMs: Long): Float {
    if (startMs <= 0L || stopMs <= startMs) return 0f
    if (nowMs <= startMs) return 0f
    if (nowMs >= stopMs) return 1f
    return ((nowMs - startMs).toFloat() / (stopMs - startMs).toFloat()).coerceIn(0f, 1f)
}

fun formatDurationShort(ms: Long): String {
    val totalMin = max(1, (ms / 60_000f).roundToInt())
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

fun formatRemainingShort(stopMs: Long, nowMs: Long): String {
    val diff = stopMs - nowMs
    if (diff <= 0L) return "Ending now"
    return "${formatDurationShort(diff)} left"
}

fun formatStartsInShort(startMs: Long, nowMs: Long): String {
    val diff = startMs - nowMs
    if (diff <= 60_000L) return "Starting now"
    return "Starts in ${formatDurationShort(diff)}"
}

fun formatChannelNumberBadge(number: Int?, fallbackIndex: Int = 0): String {
    val resolved = (number?.takeIf { it > 0 } ?: (fallbackIndex + 1)).coerceAtLeast(1)
    return if (resolved < 10) "CH 0$resolved" else "CH $resolved"
}
