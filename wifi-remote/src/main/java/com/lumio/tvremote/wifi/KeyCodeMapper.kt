package com.lumio.tvremote.wifi

/**
 * Maps ASCII characters to Android KeyEvent codes for safe character-by-character
 * key-injection fallback when a TV screen does not expose an active IME batch-edit field.
 *
 * Returns null for characters that cannot be represented as plain unshifted key codes
 * (for example, Telugu / Unicode scripts — those require TV IME batch-edit support).
 */
object KeyCodeMapper {

    fun charToKeyCode(ch: Char): Int? = when (ch.lowercaseChar()) {
        in 'a'..'z' -> 29 + (ch.lowercaseChar() - 'a') // KEYCODE_A = 29 .. KEYCODE_Z = 54
        in '0'..'9' -> 7 + (ch - '0')                  // KEYCODE_0 = 7  .. KEYCODE_9 = 16
        ' ' -> 62                                       // KEYCODE_SPACE
        ',' -> 55                                       // KEYCODE_COMMA
        '.' -> 56                                       // KEYCODE_PERIOD
        '-' -> 69                                       // KEYCODE_MINUS
        '=' -> 70                                       // KEYCODE_EQUALS
        '[' -> 71                                       // KEYCODE_LEFT_BRACKET
        ']' -> 72                                       // KEYCODE_RIGHT_BRACKET
        '\\' -> 73                                      // KEYCODE_BACKSLASH
        ';' -> 74                                       // KEYCODE_SEMICOLON
        '\'' -> 75                                      // KEYCODE_APOSTROPHE
        '/' -> 76                                       // KEYCODE_SLASH
        '@' -> 77                                       // KEYCODE_AT
        '+' -> 81                                       // KEYCODE_PLUS
        '\n' -> 66                                      // KEYCODE_ENTER
        else -> null
    }

    data class KeyFallbackPlan(
        val keyCodes: List<Int>,
        val unsupportedChars: List<Char>,
    )

    fun plan(text: String): KeyFallbackPlan {
        val codes = mutableListOf<Int>()
        val unsupported = mutableListOf<Char>()
        for (ch in text) {
            val code = charToKeyCode(ch)
            if (code != null) {
                codes.add(code)
            } else {
                unsupported.add(ch)
            }
        }
        return KeyFallbackPlan(codes, unsupported.distinct())
    }
}
