package com.bernaferrari.sdkmonitor.ui.main.components

import kotlin.test.Test
import kotlin.test.assertEquals

class FastScrollSectionTest {
    @Test
    fun slotCentersSelectTheirOwnSections() {
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(10f, 30f, 50f, 70f, 90f).map { fastScrollSection(it, 100, 5) })
    }

    @Test
    fun edgesAndEmptyInputAreClamped() {
        assertEquals(0, fastScrollSection(-1f, 100, 5))
        assertEquals(4, fastScrollSection(101f, 100, 5))
        assertEquals(-1, fastScrollSection(10f, 0, 5))
        assertEquals(-1, fastScrollSection(10f, 100, 0))
    }
}
