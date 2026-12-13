package com.bernaferrari.sdkmonitor.domain

import com.bernaferrari.sdkmonitor.domain.logic.SyncInterval
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncIntervalTest {
    @Test
    fun parse_suffixUnits() {
        assertEquals("30" to LocalTimeUnit.MINUTES, SyncInterval.parse("30m"))
        assertEquals("2" to LocalTimeUnit.HOURS, SyncInterval.parse("2h"))
        assertEquals("7" to LocalTimeUnit.DAYS, SyncInterval.parse("7d"))
        assertEquals("15" to LocalTimeUnit.MINUTES, SyncInterval.parse("1m"))
        assertEquals("15" to LocalTimeUnit.MINUTES, SyncInterval.parse("14m"))
    }

    @Test
    fun format_roundTrip() {
        assertEquals("30m", SyncInterval.format("30", LocalTimeUnit.MINUTES))
        assertEquals("1h", SyncInterval.format("1", LocalTimeUnit.HOURS))
        assertEquals("7d", SyncInterval.format("7", LocalTimeUnit.DAYS))
    }

    @Test
    fun parse_legacyNumeric() {
        assertEquals("12" to LocalTimeUnit.HOURS, SyncInterval.parse("12"))
        assertEquals("7" to LocalTimeUnit.DAYS, SyncInterval.parse("168"))
        assertEquals("301" to LocalTimeUnit.HOURS, SyncInterval.parse("301"))
        assertEquals(301 * 60L, SyncInterval.periodicMinutes("301"))
    }

    @Test
    fun invalidOrShortIntervalsResolveToValidWorkManagerIntervals() {
        assertEquals(30L, SyncInterval.periodicMinutes("0m"))
        assertEquals(30L, SyncInterval.periodicMinutes("garbage"))
        assertEquals(15L, SyncInterval.periodicMinutes("1m"))
    }

    @Test
    fun customIntervalsEnforceWorkManagerMinuteMinimum() {
        assertEquals(false, SyncInterval.isValidCustom("14", LocalTimeUnit.MINUTES))
        assertEquals(true, SyncInterval.isValidCustom("15", LocalTimeUnit.MINUTES))
        assertEquals(true, SyncInterval.isValidCustom("1", LocalTimeUnit.HOURS))
        assertEquals(false, SyncInterval.isValidCustom("", LocalTimeUnit.HOURS))
        assertEquals(false, SyncInterval.isValidCustom("0", LocalTimeUnit.DAYS))
    }
}
