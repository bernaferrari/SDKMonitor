package com.bernaferrari.sdkmonitor.domain.logic

import kotlin.test.Test
import kotlin.test.assertEquals

class StringNormalizeTest {
    @Test
    fun combiningMarksAloneDoNotMatch() {
        assertEquals(emptyList(), StringNormalize.matchRanges("Café", "\u0301"))
    }

    @Test
    fun highlightsTheOriginalTextAfterCaseFoldingAndDecomposition() {
        val title = "📱 I\u0307stanbul • Cafe\u0301 • İZ"
        assertEquals(listOf("I\u0307stanbul"), StringNormalize.matchRanges(title, "istanbul").map(title::substring))
        assertEquals(listOf("Cafe\u0301"), StringNormalize.matchRanges(title, " cafe ").map(title::substring))
        assertEquals(listOf("İZ"), StringNormalize.matchRanges(title, "iz").map(title::substring))
        assertEquals(listOf("📱"), StringNormalize.matchRanges(title, "📱").map(title::substring))
    }
}
