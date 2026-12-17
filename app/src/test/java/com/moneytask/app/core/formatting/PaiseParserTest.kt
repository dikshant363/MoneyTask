package com.moneytask.app.core.formatting

import com.moneytask.app.core.formatting.PaiseParser.ParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaiseParserTest {

    @Test
    fun `parses exact rupee and paise decimals without floating point error`() {
        assertEquals(ParseResult.Valid(12550L), PaiseParser.parse("125.50"))
        assertEquals(ParseResult.Valid(1L), PaiseParser.parse("0.01"))
        assertEquals(ParseResult.Valid(1999L), PaiseParser.parse("19.99"))
        assertEquals(ParseResult.Valid(12500000L), PaiseParser.parse("₹1,25,000"))
    }

    @Test
    fun `rejects more than two decimal places`() {
        val result = PaiseParser.parse("10.123")
        assertTrue(result is ParseResult.Invalid)
    }

    @Test
    fun `rejects blank non numeric zero and negative by default`() {
        assertTrue(PaiseParser.parse("") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("abc") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("NaN") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("Infinity") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("-Infinity", allowNegative = true) is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("1e5") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("1E-2") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("0") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("-10.00") is ParseResult.Invalid)
    }

    @Test
    fun `allows zero or negative when explicitly enabled`() {
        assertEquals(ParseResult.Valid(0L), PaiseParser.parse("0.00", allowZero = true))
        assertEquals(ParseResult.Valid(-50000L), PaiseParser.parse("-500", allowNegative = true))
    }

    @Test
    fun `enforces exact Long MAX_VALUE boundary and rejects overflow`() {
        assertEquals(
            ParseResult.Valid(Long.MAX_VALUE),
            PaiseParser.parse("92233720368547758.07"),
        )
        assertEquals(
            ParseResult.Valid(-Long.MAX_VALUE),
            PaiseParser.parse("-92233720368547758.07", allowNegative = true),
        )
        assertTrue(PaiseParser.parse("92233720368547758.08") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("-92233720368547758.08", allowNegative = true) is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("999999999999999999") is ParseResult.Invalid)
    }
}
