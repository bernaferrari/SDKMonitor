package com.bernaferrari.sdkmonitor.domain.logic

internal fun formatBuildVersion(
    name: String,
    code: Long,
): String = if (name.isBlank()) code.toString() else "$name ($code)"

/**
 * Human-readable byte size for details UI (multiplatform-safe).
 */
fun formatFileSize(sizeInBytes: Long): String {
    val kb = 1024L
    val mb = kb * 1024
    val gb = mb * 1024

    return when {
        sizeInBytes < kb -> {
            "$sizeInBytes B"
        }

        sizeInBytes < mb -> {
            val value = sizeInBytes.toDouble() / kb
            "${round1(value)} KB"
        }

        sizeInBytes < gb -> {
            val value = sizeInBytes.toDouble() / mb
            "${round1(value)} MB"
        }

        else -> {
            val value = sizeInBytes.toDouble() / gb
            "${round1(value)} GB"
        }
    }
}

/**
 * Shared relative-time presentation for every target. The mock only supplies timestamps; this
 * function decides how both Android and web describe them.
 */
fun formatRelativeTimestamp(
    timestamp: Long,
    now: Long,
): String {
    if (timestamp == 0L) return "Never"
    val elapsed = (now - timestamp).coerceAtLeast(0L)
    return when {
        elapsed < MINUTE_MILLIS -> {
            "Just now"
        }

        elapsed < HOUR_MILLIS -> {
            "${elapsed / MINUTE_MILLIS} min ago"
        }

        elapsed < DAY_MILLIS -> {
            "${elapsed / HOUR_MILLIS} hr ago"
        }

        elapsed < WEEK_MILLIS -> {
            val days = elapsed / DAY_MILLIS
            if (days == 1L) "1 day ago" else "$days days ago"
        }

        elapsed < MONTH_MILLIS -> {
            val weeks = elapsed / WEEK_MILLIS
            if (weeks == 1L) "1 week ago" else "$weeks weeks ago"
        }

        else -> {
            val months = elapsed / MONTH_MILLIS
            if (months == 1L) "1 month ago" else "$months months ago"
        }
    }
}

private const val MINUTE_MILLIS = 60_000L
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val DAY_MILLIS = 24 * HOUR_MILLIS
private const val WEEK_MILLIS = 7 * DAY_MILLIS
private const val MONTH_MILLIS = 30 * DAY_MILLIS

private fun round1(value: Double): String {
    val scaled = kotlin.math.round(value * 10.0) / 10.0
    val asLong = scaled.toLong()
    return if (scaled == asLong.toDouble()) asLong.toString() else scaled.toString()
}
