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
        assertTrue(PaiseParser.parse("0") is ParseResult.Invalid)
        assertTrue(PaiseParser.parse("-10.00") is ParseResult.Invalid)
    }

    @Test
    fun `allows zero or negative when explicitly enabled`() {
        assertEquals(ParseResult.Valid(0L), PaiseParser.parse("0.00", allowZero = true))
        assertEquals(ParseResult.Valid(-50000L), PaiseParser.parse("-500", allowNegative = true))
    }

    @Test
    fun `rejects Long overflow`() {
        assertTrue(PaiseParser.parse("999999999999999999") is ParseResult.Invalid)
    }
}
