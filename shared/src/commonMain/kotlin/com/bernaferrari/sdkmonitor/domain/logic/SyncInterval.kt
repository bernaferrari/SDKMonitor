package com.bernaferrari.sdkmonitor.domain.logic

import com.bernaferrari.sdkmonitor.domain.LocalTimeUnit

object SyncInterval {
    const val DEFAULT = "30m"
    const val MIN_PERIODIC_MINUTES = 15L

    fun parse(interval: String): Pair<String, LocalTimeUnit> {
        val unit =
            when (interval.lastOrNull()) {
                'm' -> LocalTimeUnit.MINUTES
                'h' -> LocalTimeUnit.HOURS
                'd' -> LocalTimeUnit.DAYS
                else -> null
            }
        val value =
            (if (unit == null) interval else interval.dropLast(1))
                .toIntOrNull()
                ?.takeIf { it > 0 } ?: return "30" to LocalTimeUnit.MINUTES
        if (unit == LocalTimeUnit.MINUTES) return value.toLong().coerceAtLeast(MIN_PERIODIC_MINUTES).toString() to unit
        if (unit != null) return value.toString() to unit
        // Legacy numeric intervals were stored in hours.
        return if (value > 24 && value % 24 == 0) {
            (value / 24).toString() to LocalTimeUnit.DAYS
        } else {
            value.toString() to LocalTimeUnit.HOURS
        }
    }

    fun format(
        interval: String,
        unit: LocalTimeUnit,
    ): String =
        interval +
            when (unit) {
                LocalTimeUnit.MINUTES -> "m"
                LocalTimeUnit.HOURS -> "h"
                LocalTimeUnit.DAYS -> "d"
            }

    fun isValidCustom(
        value: String,
        unit: LocalTimeUnit,
    ): Boolean = value.toIntOrNull()?.let { it > 0 && (unit != LocalTimeUnit.MINUTES || it >= MIN_PERIODIC_MINUTES) } == true

    fun periodicMinutes(interval: String): Long {
        val (value, unit) = parse(interval)
        return (
            value.toLong() *
                when (unit) {
                    LocalTimeUnit.MINUTES -> 1
                    LocalTimeUnit.HOURS -> 60
                    LocalTimeUnit.DAYS -> 1440
                }
        ).coerceAtLeast(MIN_PERIODIC_MINUTES)
    }
}
