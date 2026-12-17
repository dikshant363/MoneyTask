package com.moneytask.app.core.formatting

import org.junit.Assert.assertEquals
import org.junit.Test

class InrFormatterTest {

    @Test
    fun `formats zero and small rupee amounts`() {
        assertEquals("₹0", InrFormatter.format(0L))
        assertEquals("₹0.00", InrFormatter.format(0L, showZeroDecimals = true))
        assertEquals("₹500", InrFormatter.format(50_000L))
        assertEquals("₹0.05", InrFormatter.format(5L))
    }

    @Test
    fun `formats Indian thousand lakh and crore groupings`() {
        assertEquals("₹12,500", InrFormatter.format(1_250_000L))
        assertEquals("₹1,25,000", InrFormatter.format(12_500_000L))
        assertEquals("₹10,00,000", InrFormatter.format(100_000_000L))
        assertEquals("₹1,23,45,678.90", InrFormatter.format(1_234_567_890L))
    }

    @Test
    fun `formats negative values cleanly`() {
        assertEquals("-₹1,25,000.50", InrFormatter.format(-12_500_050L))
    }

    @Test
    fun `formats extreme Long values safely and rejects Long MIN_VALUE`() {
        assertEquals("₹92,23,37,20,36,85,47,758.07", InrFormatter.format(Long.MAX_VALUE))
        assertEquals("-₹92,23,37,20,36,85,47,758.07", InrFormatter.format(-Long.MAX_VALUE))
        var threw = false
        try {
            InrFormatter.format(Long.MIN_VALUE)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        org.junit.Assert.assertTrue("Expected Long.MIN_VALUE to fail fast safely", threw)
    }
}
