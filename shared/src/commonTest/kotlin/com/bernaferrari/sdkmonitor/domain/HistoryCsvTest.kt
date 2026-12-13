package com.bernaferrari.sdkmonitor.domain

import com.bernaferrari.sdkmonitor.domain.logic.HistoryCsv
import com.bernaferrari.sdkmonitor.domain.logic.HistoryCsvException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HistoryCsvTest {
    @Test fun legacyGoldenParses() {
        val text = "\uFEFF# comment\r\n${HistoryCsv.HEADER}\r\nandroid,-7,12,\"A, \"\"B\"\"\r\nC\",100,35\r\ncom.example,3,4,\"\",50,34\r\n"
        val rows = HistoryCsv.parse(text)
        assertEquals(2, rows.size)
        assertEquals("android", rows[0].packageName)
        assertEquals(-7, rows[0].versionId)
        assertEquals("A, \"B\"\r\nC", rows[0].versionName)
        assertEquals("", rows[1].versionName)
    }

    @Test fun writeRoundTripAndRejectsInvalid() {
        val rows = listOf(TrackedVersion(0, 2, "com.example", "a,b", 10, 35), TrackedVersion(0, 1, "android", "", 10, 34))
        val out = StringBuilder()
        HistoryCsv.write(rows, "now", out)
        val parsed = HistoryCsv.parse(out.toString())
        assertEquals(
            rows.map {
                listOf(it.packageName, it.versionCode, it.versionName, it.lastUpdateTime, it.targetSdk)
            },
            parsed.map { listOf(it.packageName, it.versionCode, it.versionName, it.lastUpdateTime, it.targetSdk) },
        )
        assertEquals(2, parsed[0].versionId)
        assertEquals(1, parsed[1].versionId)
        assertTrue(HistoryCsv.parse(HistoryCsv.HEADER + "\n").isEmpty())
        assertEquals(
            -7L,
            HistoryCsv.parse("# comment, with commas\n" + HistoryCsv.HEADER + "\nandroid,1,-7,\"\",0,0\n").single().versionCode,
        )
        listOf(
            "bad,header\n",
            "\"" + HistoryCsv.HEADER + "\"\n",
            HistoryCsv.HEADER + "\n\randroid,1,2,\"\",1,35\n",
            "",
            HistoryCsv.HEADER + "\ncom.example,1,x,\"\",1,35\n",
            HistoryCsv.HEADER + "\ncom.example,999999999999999999999,2,\"\",1,35\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,abc\"def,1,35\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,\"open,1,35\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,\"x\"z,1,35\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,\"\",-1,35\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,\"\",1,-1\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,\"\",1,999999999999\n",
            HistoryCsv.HEADER + "\ncom example,1,2,\"\",1,35\n",
            HistoryCsv.HEADER + "\n,1,2,\"\",1,35\n",
            HistoryCsv.HEADER + "\n" + "a".repeat(256) + ",1,2,\"\",1,35\n",
            HistoryCsv.HEADER + "\ncom.example,1,2,\"\",1\n",
        ).forEach { assertFailsWith<HistoryCsvException.Invalid> { HistoryCsv.parse(it) } }
        assertFailsWith<HistoryCsvException.Invalid> { HistoryCsv.parse(HistoryCsv.HEADER + "\ncom.example,1,2,\"\",1,35,extra\n") }
        assertFailsWith<HistoryCsvException.TooLarge> { HistoryCsv.parse(HistoryCsv.HEADER + "\n" + "a".repeat(8 * 1024 * 1024)) }
        assertEquals(HistoryCsv.MAX_RECORDS, HistoryCsv.parse(csvRows(HistoryCsv.MAX_RECORDS)).size)
        assertFailsWith<HistoryCsvException.TooLarge> { HistoryCsv.parse(csvRows(HistoryCsv.MAX_RECORDS + 1)) }
    }

    private fun csvRows(count: Int): String {
        val out = StringBuilder(HistoryCsv.HEADER).append('\n')
        repeat(count) { out.append("android,1,2,\"\",1,35\n") }
        return out.toString()
    }
}
