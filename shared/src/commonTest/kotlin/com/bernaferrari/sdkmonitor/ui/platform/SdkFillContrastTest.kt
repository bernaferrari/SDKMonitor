package com.bernaferrari.sdkmonitor.ui.platform

import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

class SdkFillContrastTest {
    @Test
    fun sdkSolidFillsUseReadableInk() {
        listOf(33, 34, 35, 36, 37).forEach { level ->
            val background = level.apiToComposeColor()
            val foreground = background.onSdkFill()
            val lighter = maxOf(background.luminance(), foreground.luminance())
            val darker = minOf(background.luminance(), foreground.luminance())
            val ratio = (lighter + 0.05f) / (darker + 0.05f)
            assertTrue(ratio >= 4.5f, "SDK $level contrast ratio $ratio")
        }
    }
}
