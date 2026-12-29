package com.lumio.tvremote.ir

import kotlin.math.roundToInt

/**
 * Strict parser and validator for documented IR codes (Raw microsecond arrays and Pronto Hex).
 *
 * Safety rules:
 * - Never invents or guesses Lumio Vision 9 IR codes.
 * - Rejects odd-length, empty, non-positive, or excessively long pulse arrays.
 * - Rejects out-of-range carrier frequencies.
 */
object IrCodeParser {

    const val MIN_SENSIBLE_CARRIER_HZ = 15_000
    const val MAX_SENSIBLE_CARRIER_HZ = 100_000
    const val MAX_PULSE_COUNT = 512
    const val MAX_SINGLE_PULSE_MICROS = 200_000
    private const val PRONTO_TIMEBASE_CONSTANT = 0.241246

    sealed class ParseResult {
        data class Success(val signal: IrSignal) : ParseResult()
        data class Error(val message: String) : ParseResult()
    }

    /**
     * Parses a Raw IR definition: carrier frequency in Hz and comma/space-separated
     * microsecond pulse durations (mark, space, mark, space...).
     */
    fun parseRaw(
        label: String,
        frequencyInput: String,
        patternInput: String,
        sourceNote: String = "User-supplied Raw",
    ): ParseResult {
        val freq = frequencyInput.trim().toIntOrNull()
            ?: return ParseResult.Error("Carrier frequency must be a whole number in Hz (e.g., 38000).")

        if (freq !in MIN_SENSIBLE_CARRIER_HZ..MAX_SENSIBLE_CARRIER_HZ) {
            return ParseResult.Error(
                "Carrier frequency $freq Hz is outside the safe IR band " +
                    "($MIN_SENSIBLE_CARRIER_HZ–$MAX_SENSIBLE_CARRIER_HZ Hz).",
            )
        }

        val tokens = patternInput
            .trim()
            .split(Regex("[,\\s;]+"))
            .filter { it.isNotEmpty() }

        if (tokens.isEmpty()) {
            return ParseResult.Error("Pulse pattern is empty. Enter alternating mark/space µs durations.")
        }

        val pulses = IntArray(tokens.size)
        for (i in tokens.indices) {
            val value = tokens[i].toIntOrNull()
                ?: return ParseResult.Error("Invalid pulse duration '${tokens[i]}' at index $i.")
            if (value <= 0) {
                return ParseResult.Error("Pulse duration at index $i must be > 0 µs (got $value).")
            }
            if (value > MAX_SINGLE_PULSE_MICROS) {
                return ParseResult.Error(
                    "Pulse duration $value µs at index $i exceeds max safe duration ($MAX_SINGLE_PULSE_MICROS µs).",
                )
            }
            pulses[i] = value
        }

        return validatePattern(
            label = label.ifBlank { "Custom Raw Signal" },
            format = IrCodeFormat.RAW,
            frequencyHz = freq,
            pattern = pulses,
            sourceNote = sourceNote,
        )
    }

    /**
     * Parses a raw learned Pronto Hex string (type 0000).
     * Reference format:
     *   0000 <freqCodeHex> <oncePairsHex> <repeatPairsHex> <burst pairs...>
     */
    fun parseProntoHex(
        label: String,
        prontoInput: String,
        sourceNote: String = "User-supplied Pronto Hex",
    ): ParseResult {
        val tokens = prontoInput
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        if (tokens.size < 6) {
            return ParseResult.Error("Pronto Hex is too short. Expected at least 6 hex words.")
        }

        val words = IntArray(tokens.size)
        for (i in tokens.indices) {
            val parsed = tokens[i].toIntOrNull(16)
                ?: return ParseResult.Error("Invalid hex word '${tokens[i]}' at position $i.")
            if (parsed < 0) {
                return ParseResult.Error("Negative hex word at position $i is invalid.")
            }
            words[i] = parsed
        }

        val formatCode = words[0]
        if (formatCode != 0x0000) {
            return ParseResult.Error(
                "Only raw learned Pronto Hex (header 0000) is supported; got ${formatCode.toString(16).padStart(4, '0')}.",
            )
        }

        val freqDivisor = words[1]
        if (freqDivisor <= 0) {
            return ParseResult.Error("Pronto Hex frequency word must be > 0.")
        }

        val frequencyHz = (1_000_000.0 / (freqDivisor * PRONTO_TIMEBASE_CONSTANT)).roundToInt()
        if (frequencyHz !in MIN_SENSIBLE_CARRIER_HZ..MAX_SENSIBLE_CARRIER_HZ) {
            return ParseResult.Error(
                "Decoded Pronto carrier frequency ($frequencyHz Hz) is outside safe IR band " +
                    "($MIN_SENSIBLE_CARRIER_HZ–$MAX_SENSIBLE_CARRIER_HZ Hz).",
            )
        }

        val oncePairCount = words[2]
        val repeatPairCount = words[3]
        val expectedDataWords = (oncePairCount + repeatPairCount) * 2
        if (expectedDataWords <= 0) {
            return ParseResult.Error("Pronto Hex contains zero burst pairs.")
        }
        val actualDataWords = words.size - 4
        if (actualDataWords < expectedDataWords) {
            return ParseResult.Error(
                "Pronto Hex truncated: header declares $expectedDataWords pulse words, found $actualDataWords.",
            )
        }

        val carrierPeriodMicros = 1_000_000.0 / frequencyHz
        val pulses = IntArray(expectedDataWords)
        for (i in 0 until expectedDataWords) {
            val cycles = words[4 + i]
            if (cycles <= 0) {
                return ParseResult.Error("Pronto burst cycle count at index $i must be > 0.")
            }
            val micros = (cycles * carrierPeriodMicros).roundToInt()
            if (micros <= 0 || micros > MAX_SINGLE_PULSE_MICROS) {
                return ParseResult.Error(
                    "Decoded pulse duration ($micros µs) at index $i is out of safe bounds.",
                )
            }
            pulses[i] = micros
        }

        return validatePattern(
            label = label.ifBlank { "Custom Pronto Signal" },
            format = IrCodeFormat.PRONTO_HEX,
            frequencyHz = frequencyHz,
            pattern = pulses,
            sourceNote = sourceNote,
        )
    }

    private fun validatePattern(
        label: String,
        format: IrCodeFormat,
        frequencyHz: Int,
        pattern: IntArray,
        sourceNote: String,
    ): ParseResult {
        if (pattern.size < 2) {
            return ParseResult.Error("Pulse pattern must contain at least 2 durations (1 mark + 1 space).")
        }
        if (pattern.size % 2 != 0) {
            return ParseResult.Error(
                "Pulse pattern length must be even (alternating mark/space pairs); got ${pattern.size}.",
            )
        }
        if (pattern.size > MAX_PULSE_COUNT) {
            return ParseResult.Error(
                "Pulse pattern too long (${pattern.size} entries; max $MAX_PULSE_COUNT).",
            )
        }
        return ParseResult.Success(
            IrSignal(
                label = label,
                format = format,
                frequencyHz = frequencyHz,
                patternMicros = pattern,
                sourceNote = sourceNote,
            ),
        )
    }
}
