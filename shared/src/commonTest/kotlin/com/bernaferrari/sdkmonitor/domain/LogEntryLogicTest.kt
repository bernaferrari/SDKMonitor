package com.bernaferrari.sdkmonitor.domain

import com.bernaferrari.sdkmonitor.domain.logic.LogEntryLogic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogEntryLogicTest {
    private val apps =
        listOf(
            TrackedApp("com.a", "Alpha", 0, isFromPlayStore = true),
            TrackedApp("com.sys", "System", 0, isFromPlayStore = false),
        )

    @Test
    fun buildChangeLogs_emitsOnlySdkTransitionsNewestFirst() {
        val versions =
            listOf(
                TrackedVersion(1, 1, "com.a", "A", 1000L, 34),
                TrackedVersion(2, 2, "com.a", "B", 2000L, 34),
                TrackedVersion(3, 3, "com.a", "B", 3000L, 35),
                TrackedVersion(4, 4, "com.a", "B", 3000L, 34),
            )
        val logs = LogEntryLogic.buildChangeLogs(versions, apps, AppFilter.ALL_APPS)
        assertEquals(listOf(4L, 3L), logs.map { it.id })
        assertEquals(listOf(35 to 34, 34 to 35), logs.map { it.oldSdk to it.newSdk })
        assertEquals(listOf("B", "B"), logs.map { it.oldVersion })
    }

    @Test
    fun buildChangeLogs_respectsUserFilter() {
        val versions =
            listOf(
                TrackedVersion(1, 1, "com.sys", "1.0", 1000L, 30),
                TrackedVersion(2, 2, "com.sys", "2.0", 2000L, 31),
            )
        val logs = LogEntryLogic.buildChangeLogs(versions, apps, AppFilter.USER_APPS)
        assertTrue(logs.isEmpty())
        val systemLogs = LogEntryLogic.buildChangeLogs(versions, apps, AppFilter.SYSTEM_APPS)
        assertEquals(1, systemLogs.size)
    }

    @Test
    fun buildChangeLogs_sortedNewestFirst() {
        val versions =
            listOf(
                TrackedVersion(1, 1, "com.a", "1.0", 1000L, 33),
                TrackedVersion(2, 2, "com.a", "1.1", 2000L, 34),
                TrackedVersion(3, 3, "com.a", "1.2", 3000L, 35),
            )
        val logs = LogEntryLogic.buildChangeLogs(versions, apps, AppFilter.ALL_APPS)
        assertEquals(2, logs.size)
        assertTrue(logs[0].timestamp >= logs[1].timestamp)
    }
}
