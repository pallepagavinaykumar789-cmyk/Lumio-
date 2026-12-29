package com.lumio.tvremote.ir

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IrCodeParserTest {

    @Test
    fun parseRaw_validEvenPattern_succeeds() {
        val result = IrCodeParser.parseRaw(
            label = "Test Pulse",
            frequencyInput = "38000",
            patternInput = "9000, 4500, 560, 560",
        )
        assertTrue(result is IrCodeParser.ParseResult.Success)
        val signal = (result as IrCodeParser.ParseResult.Success).signal
        assertEquals(38_000, signal.frequencyHz)
        assertEquals(4, signal.patternMicros.size)
        assertEquals(9000, signal.patternMicros[0])
    }

    @Test
    fun parseRaw_oddLengthPattern_rejected() {
        val result = IrCodeParser.parseRaw(
            label = "Odd",
            frequencyInput = "38000",
            patternInput = "9000, 4500, 560",
        )
        assertTrue(result is IrCodeParser.ParseResult.Error)
    }

    @Test
    fun parseRaw_outOfRangeFrequency_rejected() {
        val result = IrCodeParser.parseRaw(
            label = "BadFreq",
            frequencyInput = "5000",
            patternInput = "500, 500",
        )
        assertTrue(result is IrCodeParser.ParseResult.Error)
    }

    @Test
    fun parseRaw_nonPositivePulse_rejected() {
        val result = IrCodeParser.parseRaw(
            label = "ZeroPulse",
            frequencyInput = "38000",
            patternInput = "500, 0",
        )
        assertTrue(result is IrCodeParser.ParseResult.Error)
    }

    @Test
    fun parseProntoHex_validSimpleHeader_succeeds() {
        // 006d ~= 38,028 Hz; 2 once pairs (4 words)
        val pronto = "0000 006D 0002 0000 0157 00AC 0015 0016"
        val result = IrCodeParser.parseProntoHex("Pronto Sample", pronto)
        assertTrue(result is IrCodeParser.ParseResult.Success)
        val signal = (result as IrCodeParser.ParseResult.Success).signal
        assertTrue(signal.frequencyHz in 37_500..38_500)
        assertEquals(4, signal.patternMicros.size)
    }

    @Test
    fun parseProntoHex_nonZeroFormatHeader_rejected() {
        val pronto = "0100 006D 0001 0000 0015 0016"
        val result = IrCodeParser.parseProntoHex("Unsupported", pronto)
        assertTrue(result is IrCodeParser.ParseResult.Error)
    }

    @Test
    fun parseProntoHex_truncatedBurstPairs_rejected() {
        val pronto = "0000 006D 0002 0000 0015 0016"
        val result = IrCodeParser.parseProntoHex("Truncated", pronto)
        assertTrue(result is IrCodeParser.ParseResult.Error)
    }
}
